package com.example.prod

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.prod.Models.User
import com.example.prod.Repos.AuthRepository
import com.example.prod.Utils.NetworkHandler
import com.example.prod.Utils.NetworkHelper
import com.example.prod.Utils.PrefsHelper
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pub.devrel.easypermissions.AfterPermissionGranted
import pub.devrel.easypermissions.EasyPermissions

class LoginActivity : AppCompatActivity(), EasyPermissions.PermissionCallbacks {

    private lateinit var usernameInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var loginButton: Button
    private lateinit var togglePassword: ImageView
    private lateinit var iv_logo: ImageView
    private lateinit var loadingIndicator: ProgressBar

    private val authRepo by lazy { AuthRepository(this) }
    private var passwordVisible = false

    companion object {
        private const val RC_INTERNET = 101
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login_screen)

        usernameInput = findViewById(R.id.username_input)
        passwordInput = findViewById(R.id.password_input)
        loginButton = findViewById(R.id.login_button)
        iv_logo = findViewById(R.id.iv_logo)
        togglePassword = findViewById(R.id.toggle_password)
        loadingIndicator = ProgressBar(this).apply { visibility = android.view.View.GONE }


        NetworkHandler.init(applicationContext)




        val prefs = getSharedPreferences("SECURE_CALLING", MODE_PRIVATE)
        val username = prefs.getString("username", null)
        if (username!=null){
            checkUser(username)
        }
//        showStatus(username.toString(),false)


        requestInternetPermission()

        // Toggle password visibility
        togglePassword.setOnClickListener {
            passwordVisible = !passwordVisible
            passwordInput.inputType =
                if (passwordVisible)
                    android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                else
                    android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD

            togglePassword.setImageResource(
                if (passwordVisible) R.drawable.ic_eye else R.drawable.ic_eye_off
            )
            passwordInput.setSelection(passwordInput.text.length)
        }




        // Enable button if inputs not empty
        loginButton.isEnabled = false
        val watcher = object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) {
                loginButton.isEnabled =
                    usernameInput.text.toString().trim().isNotEmpty() &&
                            passwordInput.text.toString().trim().isNotEmpty()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        }


        usernameInput.addTextChangedListener(watcher)
        passwordInput.addTextChangedListener(watcher)

        iv_logo.setOnClickListener {
            showServerConfigDialog();
        }

        // Handle login
        loginButton.setOnClickListener {
            if (!NetworkHelper.isConnected(this)) {
                showStatus("No internet connection",true)
                return@setOnClickListener
            }
            if(usernameInput.text.contains(' ')){
                showStatus("Spaces not allowed in username",true)
                return@setOnClickListener
            }

            val username = usernameInput.text.toString().trim()
            val password = passwordInput.text.toString().trim()
            if (username.isEmpty() || password.isEmpty()) return@setOnClickListener

            loginButton.isEnabled = false
            loginButton.text = "Connecting..."

            lifecycleScope.launch {
                try {
                    val response = authRepo.login(username, password)


                    when (response.code) {
                        200 -> onLoginSuccess(response.message ?: "Login successful")
                        404 -> showRegisterDialog(username, password)
                        401 -> showStatus("Invalid credentials")
                        400 -> showStatus("Bad request: ${response.message}")
                        else -> {
                            if (!response.success) {
                                showStatus(response.message ?: "Login failed (${response.code})",true)
                            } else {
                                onLoginSuccess(response.message ?: "Login successful")
                            }
                        }
                    }

                } catch (e: Exception) {
                    showStatus("Network error: ${e.message}")
                } finally {
                    loginButton.isEnabled = true
                    loginButton.text = "Enter SecureChat"
                }
            }

        }
    }

    @AfterPermissionGranted(RC_INTERNET)
    private fun requestInternetPermission() {
        val perms = arrayOf(android.Manifest.permission.INTERNET)
        if (!EasyPermissions.hasPermissions(this, *perms)) {
            EasyPermissions.requestPermissions(
                this,
                "SecureChat requires Internet access to connect to the server.",
                RC_INTERNET,
                *perms
            )
        }
    }
    fun checkUser(username: String) {
        loadingIndicator.visibility = View.VISIBLE



        lifecycleScope.launch {
            try {
                val response = authRepo.profile(username)

                if (response.user != null) {

                    showStatus("Found user: ${username}",false)
                    usernameInput.setText(username ?: "")
                    PrefsHelper().saveUser(baseContext, User(response.user.uid,username))
//                    passwordInput.setText(username ?: "")
//
//                    loginButton.callOnClick()
                } else {

                    showStatus("User not found",true)

                }
            } catch (e: Exception) {
                showStatus("Network error: ${e.message}",true)
            } finally {
                loadingIndicator.visibility = View.GONE
            }
        }
    }

    private fun showRegisterDialog(username: String, password: String) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_create_account, null)
        val messageText = dialogView.findViewById<TextView>(R.id.message_text)
        val yesButton = dialogView.findViewById<MaterialButton>(R.id.yes_button)
        val noButton = dialogView.findViewById<MaterialButton>(R.id.no_button)

        messageText.text = "No account found for \"$username\". Do you want to create one?"

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .setBackground(ContextCompat.getDrawable(this, android.R.color.transparent))
            .create()

        yesButton.setOnClickListener {
            yesButton.isEnabled = false
            yesButton.text = "Creating..."
            lifecycleScope.launch {
                try {
                    val response = authRepo.register(username, password)
                    if (response.success) {
                        onLoginSuccess("Account created. Logged in as $username")
                    } else {
                        showStatus(response.message ?: "Registration failed",true)
                    }
                } catch (e: Exception) {
                    showStatus("Network error: ${e.message}",true)
                } finally {
                    dialog.dismiss()
                }
            }
        }

        noButton.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }

    private fun onLoginSuccess(message: String) {
        showStatus( message,false)

//        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        // Save username after login
        val username = usernameInput.text.toString().trim()
        val prefs = getSharedPreferences("SECURE_CALLING", MODE_PRIVATE)
        prefs.edit().putString("username", username).apply()
        ApplicationController.login(username)

// Move to ChatListActivity
        val intent = Intent(this, ChatListActivity::class.java)
        // Equivalent to setTimeout(() => { ... }, 2000)
        lifecycleScope.launch {
            delay(2000) // 2 seconds
            startActivity(intent)
            finish()

        }

    }


    @SuppressLint("RestrictedApi")
    private fun showStatus(msg: String, isError: Boolean = true) {
        val snackbar = Snackbar.make(findViewById(android.R.id.content), "", Snackbar.LENGTH_LONG)

        // 1. Get the Snackbar's layout and remove default styling
        val layout = snackbar.view as Snackbar.SnackbarLayout
        val textView = layout.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        textView.visibility = View.INVISIBLE // We will use our custom view instead

        // 2. Inflate a custom layout or style the existing one
        val context = snackbar.context
        layout.setBackgroundColor(Color.TRANSPARENT) // Make default bg transparent
        layout.setPadding(0, 0, 0, 0)

        // 3. Create a Custom View for the Snackbar
        val customView = layoutInflater.inflate(R.layout.layout_custom_snackbar, null)
        val cardBg = customView.findViewById<com.google.android.material.card.MaterialCardView>(R.id.snack_card)
        val iconView = customView.findViewById<ImageView>(R.id.snack_icon)
        val messageView = customView.findViewById<TextView>(R.id.snack_message)

        // 4. Set Content and Colors
        messageView.text = msg
        if (isError) {
            cardBg.setCardBackgroundColor(ContextCompat.getColor(this, R.color.red))
            iconView.setImageResource(R.drawable.danger) // Ensure this exists
        } else {
            cardBg.setCardBackgroundColor(ContextCompat.getColor(this, R.color.green))
            iconView.setImageResource(R.drawable.check) // Ensure this exists
        }

        layout.addView(customView, 0)
        snackbar.show()
    }

    // EasyPermissions Callbacks
    override fun onPermissionsGranted(requestCode: Int, perms: List<String>) {}
    override fun onPermissionsDenied(requestCode: Int, perms: List<String>) {
        showStatus("Internet permission denied. Cannot continue.",true)
    }






    private fun showServerConfigDialog() {
        val sharedPrefs = getSharedPreferences("app_settings", Context.MODE_PRIVATE)

        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_server_config, null)
        val serverInput = dialogView.findViewById<TextInputEditText>(R.id.server_input)
        val saveButton = dialogView.findViewById<MaterialButton>(R.id.save_button)
        val cancelButton = dialogView.findViewById<MaterialButton>(R.id.cancel_button)

        // Pre-fill with existing address
        val currentServer = sharedPrefs.getString("server_address", "http://192.168.0.175:3000")
        serverInput.setText(currentServer)

        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogView)
            .setBackground(ContextCompat.getDrawable(this, android.R.color.transparent))
            .create()

        saveButton.setOnClickListener {
            val newAddress = serverInput.text.toString().trim()

            if (newAddress.isNotEmpty()) {
                // Save to SharedPreferences
                sharedPrefs.edit().putString("server_address", newAddress).apply()
                showStatus( "Server updated!",false)
//                Toast.makeText(this, "Server updated!", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            } else {
                serverInput.error = "Address cannot be empty"
            }
        }

        cancelButton.setOnClickListener { dialog.dismiss() }

        dialog.show()
    }
}
