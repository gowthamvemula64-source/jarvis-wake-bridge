package com.jarvis.wakebridge

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val message = TextView(this).apply {
            text = "JARVIS Wake Bridge\n\nProject initialized successfully."
            textSize = 22f
            setPadding(32, 48, 32, 48)
        }

        setContentView(message)
    }
}
