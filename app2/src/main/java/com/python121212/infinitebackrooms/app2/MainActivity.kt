package com.python121212.infinitebackrooms.app2

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View

/** app2 (game body) - currently a blank white screen only. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(View(this).apply {
            setBackgroundColor(Color.WHITE)
        })
    }
}
