package com.matteo.spese.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.matteo.spese.data.Categoria

/**
 * Il colore scelto dall'utente per la categoria, cosi' com'e' nel database.
 *
 * La conversione vive qui e non nell'entita' perche' il layer data non deve
 * dipendere dalla UI: nel database c'e' solo un Int in formato ARGB, che si puo'
 * leggere da un test JVM o esportare in un file senza tirarsi dietro Compose.
 */
val Categoria.colore: Color
    get() = Color(coloreArgb)

/**
 * Il colore della categoria reso leggibile sullo sfondo corrente.
 *
 * Serve perche' i colori delle categorie sono DATI DELL'UTENTE, non parte del
 * tema: non posso sostituirli con MaterialTheme.colorScheme come farei con un
 * colore qualsiasi, sarebbe come cambiargli le scelte. Ma un viola scuro scelto
 * guardando uno sfondo chiaro, su sfondo nero diventa quasi invisibile.
 *
 * Il compromesso e' schiarirlo quel tanto che basta: resta riconoscibilmente il
 * suo colore, ma si vede. Sul tema chiaro non viene toccato.
 */
fun Categoria.coloreSu(sfondoScuro: Boolean): Color =
    if (sfondoScuro) lerp(colore, Color.White, 0.4f) else colore

/**
 * Se il tema attualmente in uso e' scuro.
 *
 * Deliberatamente NON usa isSystemInDarkTheme(): quella dice come sta il
 * sistema, non come sta l'app. Appena l'utente potra' forzare chiaro o scuro
 * dalle impostazioni le due cose divergeranno. Guardare la luminanza della
 * superficie vera significa seguire sempre il tema effettivamente applicato.
 */
@Composable
fun sfondoScuro(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f
