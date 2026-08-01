package com.matteo.spese

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.matteo.spese.ui.SpeseScreen
import com.matteo.spese.ui.theme.SpeseTheme

/**
 * L'unica Activity dell'app. In Compose non serve una Activity per schermata:
 * le schermate sono funzioni @Composable e la navigazione avviene dentro Compose.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Fa disegnare l'app anche sotto la status bar e la barra di navigazione,
        // come si aspettano le app moderne. Scaffold gestisce poi i margini.
        enableEdgeToEdge()

        setContent {
            SpeseTheme {
                SpeseScreen()
            }
        }
    }
}
