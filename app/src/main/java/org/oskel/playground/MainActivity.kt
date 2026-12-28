package org.oskel.playground

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import org.oskel.playground.ui.OskelTheme
import org.oskel.playground.ui.PlaygroundScreen

/**
 * The app's only activity. It owns nothing but the Compose tree: the engine
 * lives in the view model, which survives the configuration changes the
 * manifest keeps in place, so a rotation never restarts the session.
 */
class MainActivity : ComponentActivity() {

    private val playground: PlaygroundViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OskelTheme {
                PlaygroundScreen(playground)
            }
        }
    }
}
