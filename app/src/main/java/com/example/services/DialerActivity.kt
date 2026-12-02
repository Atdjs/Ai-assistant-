package com.example.services

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.example.MainActivity

class DialerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_DIAL_NUMBER = "extra_dial_number"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent?.data?.schemeSpecificPart.orEmpty()
        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (number.isNotBlank()) {
                putExtra(EXTRA_DIAL_NUMBER, number)
            }
        }
        startActivity(mainIntent)
        finish()
    }
}
