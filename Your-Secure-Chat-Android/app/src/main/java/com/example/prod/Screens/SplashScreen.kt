package com.example.prod

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AnimationUtils
import androidx.appcompat.app.AppCompatActivity


class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash_screen)

        // Apply bounce animations to dots
        val dot1 = findViewById<View>(R.id.dot1)
        val dot2 = findViewById<View>(R.id.dot2)
        val dot3 = findViewById<View>(R.id.dot3)

        val bounce1 = AnimationUtils.loadAnimation(this, R.anim.bounce_dot1)
        val bounce2 = AnimationUtils.loadAnimation(this, R.anim.bounce_dot2)
        val bounce3 = AnimationUtils.loadAnimation(this, R.anim.bounce_dot3)

        dot1.startAnimation(bounce1)
        dot2.startAnimation(bounce2)
        dot3.startAnimation(bounce3)



        //do auth work here---
        Handler(Looper.getMainLooper()).postDelayed({
            // Start next activity
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish() // close splash so user can’t go back
        }, 3000)


    }
}