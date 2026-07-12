package com.example.redalert

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager

/** Single-screen game host. Keeps the screen on and hands the whole window to GameView. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(GameView(this))
    }
}
