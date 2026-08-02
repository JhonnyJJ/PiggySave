package com.matteo.spese.ui

import androidx.compose.ui.graphics.Color
import com.matteo.spese.data.Categoria

/**
 * Il colore della categoria, letto dal database e trasformato in un Color di
 * Compose.
 *
 * La conversione vive qui e non nell'entita' perche' il layer data non deve
 * dipendere dalla UI: nel database c'e' solo un Int in formato ARGB, che si puo'
 * leggere da un test JVM o esportare in un file senza tirarsi dietro Compose.
 */
val Categoria.colore: Color
    get() = Color(coloreArgb)
