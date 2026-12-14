package app.unrot.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.unrot.ui.widget.WidgetUpdater

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { UnrotTheme { HomeScreen() } }
    }

    override fun onStop() {
        super.onStop()
        // Limits may have changed in here: show them on the home-screen widget right away.
        WidgetUpdater.request(this, now = true)
    }
}
