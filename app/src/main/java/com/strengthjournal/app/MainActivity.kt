package com.strengthjournal.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.strengthjournal.app.ui.StrengthJournalApp
import com.strengthjournal.app.ui.theme.StrengthJournalTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StrengthJournalTheme {
                StrengthJournalApp()
            }
        }
    }
}
