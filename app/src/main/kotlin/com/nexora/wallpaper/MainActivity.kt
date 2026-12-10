package com.nexora.wallpaper

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

/** Bootstrap screen; the full editor UI is a later milestone. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val welcome = TextView(this).apply {
            text = "NEXORA\n\nYour screen. Your universe. Your rules.\n\nRender engine 0.2.0 — preview"
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(welcome)
    }
}
