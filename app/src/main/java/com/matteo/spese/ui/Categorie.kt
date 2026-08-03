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
fun Categoria.coloreSu(sfondoScuro: Boolean): Color = colore.adattaA(sfondoScuro)

/**
 * Lo stesso adattamento, per un colore che non appartiene ancora a nessuno.
 *
 * Serve al selettore della tavolozza: li' il colore e' solo una casella fra
 * cui scegliere. Se l'anteprima non lo adattasse, sul tema scuro l'utente
 * sceglierebbe un colore e sulla schermata principale ne vedrebbe un altro.
 *
 * Sta qui, e non copiata nel selettore, perche' il fattore 0.4f deve restare
 * uno solo: due copie divergono al primo ripensamento.
 */
fun Color.adattaA(sfondoScuro: Boolean): Color =
    if (sfondoScuro) lerp(this, Color.White, 0.4f) else this

/**
 * I colori fra cui l'utente sceglie quando crea o modifica una categoria.
 *
 * Sono colori scritti a mano, e sono l'eccezione dichiarata alla regola "niente
 * colori fuori dal tema": non arredano l'app, sono il *catalogo* da cui nascono
 * dati dell'utente. Una tavolozza chiusa invece di una ruota libera perche' sul
 * grafico le fette si toccano: due categorie con due verdi quasi uguali
 * renderebbero l'anello illeggibile, e nessun avviso lo impedirebbe.
 *
 * Tutti presi dalla stessa famiglia di tonalita' (Material 800), cosi' hanno lo
 * stesso peso visivo e nessuno sembra sbiadito accanto agli altri. Restano
 * volutamente scuri: e' `coloreSu()` a schiarirli sul tema scuro, e partire da
 * un colore gia' chiaro darebbe un pastello illeggibile sul tema chiaro.
 *
 * I SEI COLORI DELLE CATEGORIE INIZIALI SONO QUI DENTRO, con gli stessi valori
 * esatti che stanno in `AppDatabase.CATEGORIE_INIZIALI`. Se cambiassero anche
 * di un bit, aprendo "Casa" nessuna casella risulterebbe selezionata e l'utente
 * vedrebbe una scelta che non ha mai fatto. Sono contrassegnati qui sotto.
 */
val TAVOLOZZA: List<Int> = listOf(
    0xFFC62828.toInt(),   // rosso        <- Salute
    0xFFAD1457.toInt(),   // rosa
    0xFF6A1B9A.toInt(),   // viola        <- Svago
    0xFF4527A0.toInt(),   // viola scuro
    0xFF283593.toInt(),   // indaco
    0xFF1565C0.toInt(),   // blu          <- Casa
    0xFF0277BD.toInt(),   // azzurro
    0xFF00838F.toInt(),   // ciano
    0xFF00695C.toInt(),   // verde acqua
    0xFF2E7D32.toInt(),   // verde        <- Spesa
    0xFF558B2F.toInt(),   // verde chiaro
    0xFF9E9D24.toInt(),   // lime
    0xFFF9A825.toInt(),   // giallo
    0xFFFF8F00.toInt(),   // ambra
    0xFFEF6C00.toInt(),   // arancione    <- Trasporti
    0xFFD84315.toInt(),   // arancio scuro
    0xFF4E342E.toInt(),   // marrone
    0xFF546E7A.toInt()    // grigio blu   <- Altro
)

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
