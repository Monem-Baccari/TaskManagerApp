package com.example.taskmanagerapp

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class SplashActivity : AppCompatActivity() {

    private lateinit var firebaseService: FirebaseService
    private var keepSplash = true

    override fun onCreate(savedInstanceState: Bundle?) {
        // Installer le splash screen AVANT super.onCreate pour prendre le contrôle du splash Android 12+
        val splashScreen = installSplashScreen()
        
        // Garder le splash Android 12+ affiché jusqu'à ce que notre écran soit prêt
        splashScreen.setKeepOnScreenCondition { keepSplash }

        super.onCreate(savedInstanceState)
        
        supportActionBar?.hide()
        setContentView(R.layout.activity_splash)

        firebaseService = FirebaseService()

        // Laisser disparaître le splash Android 12+ immédiatement (notre layout est maintenant visible)
        keepSplash = false

        // Rester 2 secondes sur notre bel écran personnalisé, puis naviguer
        Handler(Looper.getMainLooper()).postDelayed({
            if (firebaseService.isUserSignedIn()) {
                val intent = Intent(this, MainActivity::class.java)
                startActivity(intent)
            } else {
                val intent = Intent(this, LoginActivity::class.java)
                startActivity(intent)
            }
            finish()
        }, 2000)
    }
}
