package com.example.prod.Repos

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.prod.Models.AuthResponse
import com.example.prod.Models.*
import com.example.prod.Network.HttpClient
import com.example.prod.security.TextualEncryptionManager
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class AuthRepository(private val context: Context) {
    private val gson = Gson()
    private val baseUrl:
            String
//    by lazy {
//        context.getString(com.example.prod.R.string.BASE_SERVER_URL)
//             }
        get() {
            val sharedPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            // Provide the full default URL here
            val ip = sharedPrefs.getString("server_address", "http://192.168.0.175:3000")!!

            return  ip
        }


    suspend fun login(username: String, password: String): AuthResponse =
        withContext(Dispatchers.IO) {
            val body = gson.toJson(AuthRequest(username, password))
                .toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$baseUrl/auth/login")
                .post(body)
                .build()
            HttpClient.client.newCall(request).execute().use { response ->
                val json = response.body?.string() ?: "{}"

                // Try parsing JSON if available
                val parsed = try {
                    gson.fromJson(json, AuthResponse::class.java)
                } catch (e: Exception) {
                    AuthResponse(success = false, message = "Parse error: ${e.message}")
                }

                // Always attach HTTP status code
                return@withContext parsed.copy(code = response.code)
            }
        }


    suspend fun register(username: String, password: String ): AuthResponse =
        withContext(Dispatchers.IO) {
            val body = gson.toJson(AuthRequest(username, password))
                .toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$baseUrl/auth/register")
                .post(body)
                .build()

            HttpClient.client.newCall(request).execute().use { response ->
                val json = response.body?.string() ?: "{}"
                gson.fromJson(json, AuthResponse::class.java)
            }
        }

    suspend fun profile(username: String): AuthResponse =
        withContext(Dispatchers.IO) {
            val jsonBody = gson.toJson(mapOf("username" to username))
            val requestBody = jsonBody.toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url("$baseUrl/auth/profile")
                .post(requestBody)
                .build()

            HttpClient.client.newCall(request).execute().use { response ->
                val json = response.body?.string() ?: "{}"
                gson.fromJson(json, AuthResponse::class.java)
            }
        }


    suspend fun uploadEncryptedFileLocally(uri: Uri, encrypt: Boolean, key: String): String? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val bytes = inputStream?.readBytes() ?: return@withContext null
            inputStream.close()

            val requestBody: RequestBody
            if (encrypt) {
                // Convert media to Base64 and Encrypt the string
                val base64Media = android.util.Base64.encodeToString(bytes, android.util.Base64.DEFAULT)
                val encryptedData = TextualEncryptionManager.encrypt(base64Media, key)

                // We upload this as a text/plain file
                requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", "encrypted_media.enc",
                        encryptedData.toRequestBody("text/plain".toMediaType()))
                    .build()
            } else {
                // Standard unencrypted upload
                val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", "media_file",
                        bytes.toRequestBody(mimeType.toMediaType()))
                    .build()
            }

            val request = Request.Builder()
                .url("$baseUrl/auth/upload")
                .post(requestBody)
                .build()

            HttpClient.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val json = response.body?.string() ?: ""
                val jsonObject = org.json.JSONObject(json)
                val relativePath = jsonObject.getString("url")
                return@withContext "$baseUrl$relativePath"
            }
        } catch (e: Exception) {
            null
        }
    }

}