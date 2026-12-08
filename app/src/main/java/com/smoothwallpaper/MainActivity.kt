package com.smoothwallpaper

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val message = TextView(this).apply {
            text = "Smooth Wallpaper\n\nComing soon..."
            textSize = 24f
            gravity = android.view.Gravity.CENTER
        }

        setContentView(message)
    }
}
