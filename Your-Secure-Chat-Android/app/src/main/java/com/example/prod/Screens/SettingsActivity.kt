package com.example.prod

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    private lateinit var sharedPrefs: SharedPreferences
    private lateinit var etDefaultKey: EditText
    private lateinit var rgIpMasking: RadioGroup
    private lateinit var backButton: ImageButton
    private lateinit var btnUpdate: Button
    private lateinit var toggleVisibilityButton: ImageButton
    var showKey = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        // Initialize UI components
        sharedPrefs = getSharedPreferences("SecurityPrefs", Context.MODE_PRIVATE)
        etDefaultKey = findViewById(R.id.et_default_key)
        rgIpMasking = findViewById(R.id.rg_ip_masking)
        backButton = findViewById(R.id.back_button)
        btnUpdate = findViewById(R.id.btn_save_settings)
        toggleVisibilityButton = findViewById<ImageButton>(R.id.toggle_visibility_button)

        // 1. Load existing values
        loadSavedPreferences()


        toggleVisibilityButton.setOnClickListener {
            showKey = !showKey
            etDefaultKey.inputType = if (showKey) {
                android.text.InputType.TYPE_CLASS_TEXT
            } else {
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            toggleVisibilityButton.setImageResource(
                if (showKey) R.drawable.ic_eye_off else R.drawable.ic_eye
            )
            etDefaultKey.setSelection(etDefaultKey.text.length)
        }
        // 2. Back button click
        backButton.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // 3. Update/Save button click
        btnUpdate.setOnClickListener {
            savePreferences()
        }
    }

    private fun loadSavedPreferences() {
        val savedKey = sharedPrefs.getString("default_encryption_key", "")
        val isIpMaskingEnabled = sharedPrefs.getBoolean("ip_masking", false)

        etDefaultKey.setText(savedKey)

        if (isIpMaskingEnabled) {
            findViewById<RadioButton>(R.id.rb_masking_on).isChecked = true
        } else {
            findViewById<RadioButton>(R.id.rb_masking_off).isChecked = true
        }
    }

    private fun savePreferences() {
        val keyToSave = etDefaultKey.text.toString().trim()
        val maskingSelected = findViewById<RadioButton>(R.id.rb_masking_on).isChecked

        sharedPrefs.edit().apply {
            putString("default_encryption_key", keyToSave)
            putBoolean("ip_masking", maskingSelected)
            apply() // Save asynchronously
        }

        Toast.makeText(this, "Security parameters updated successfully", Toast.LENGTH_SHORT).show()

        // Optional: Close activity after save to return to main screen
        finish()
    }
}