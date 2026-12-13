package com.strengthjournal.app

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.strengthjournal.app.ui.StrengthJournalApp
import com.strengthjournal.app.ui.theme.StrengthJournalTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        var isInitialContentReady = savedInstanceState != null
        val contentView = findViewById<View>(android.R.id.content)
        var preDrawListener: ViewTreeObserver.OnPreDrawListener? = null

        val releaseSplash: () -> Unit = {
            if (!isInitialContentReady) {
                isInitialContentReady = true
                preDrawListener?.let { listener ->
                    if (contentView.viewTreeObserver.isAlive) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(listener)
                    }
                }
                preDrawListener = null
                contentView.invalidate()
            }
        }

        if (!isInitialContentReady) {
            val listener = object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    return if (isInitialContentReady) {
                        if (contentView.viewTreeObserver.isAlive) {
                            contentView.viewTreeObserver.removeOnPreDrawListener(this)
                        }
                        true
                    } else {
                        false
                    }
                }
            }
            preDrawListener = listener
            contentView.viewTreeObserver.addOnPreDrawListener(listener)

            // Safety cap so the system splash screen can never stall on unexpected storage delays.
            lifecycleScope.launch {
                delay(SPLASH_HOLD_TIMEOUT_MS)
                releaseSplash()
            }
        }

        setContent {
            StrengthJournalTheme {
                StrengthJournalApp(onInitialContentReady = releaseSplash)
            }
        }
    }

    companion object {
        private const val SPLASH_HOLD_TIMEOUT_MS = 1_500L
    }
}
