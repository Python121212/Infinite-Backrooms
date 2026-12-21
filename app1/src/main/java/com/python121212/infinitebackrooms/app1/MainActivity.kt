package com.python121212.infinitebackrooms.app1

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View

/** app1 (map-making app) - currently a blank white screen only. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(View(this).apply {
            setBackgroundColor(Color.WHITE)
        })
    }
}
