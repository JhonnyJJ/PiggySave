package com.matteo.spese.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.vaBenePer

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
 * Sta qui, e non copiata nel selettore, perche' la ricetta deve restare una
 * sola: due copie divergono al primo ripensamento.
 *
 * COME schiarisce, e perche' non e' piu' una sbiancata. La prima versione era
 * `lerp(this, Color.White, 0.4f)`, cioe' quattro parti di bianco mescolate
 * dentro: schiarisce, ma il bianco che entra si porta via anche l'intensita'.
 * Il verde 2E7D32 usciva 82B184 e il verde acqua 00695C usciva 66A59D — due
 * pastelli slavati che sull'anello, una fetta accanto all'altra, si leggevano
 * come lo stesso grigioverde. Il marrone 4E342E finiva a 958582, che e' grigio
 * e basta. Sul nero pieno del tema scuro (vedi `aSfondoNero`) il difetto e'
 * peggiore, perche' un colore smorto non ha con cosa contrastare.
 *
 * Adesso il colore viene scomposto, gli si tiene la TONALITA' — l'unica cosa
 * che distingue davvero una fetta dall'altra — e lo si rimonta chiaro. Lo
 * stesso verde diventa 8AEB8F e il verde acqua 52EBD8: non serve confrontarli
 * per capire che non sono lo stesso colore.
 */
fun Color.adattaA(sfondoScuro: Boolean): Color {
    if (!sfondoScuro) return this

    val (tonalita, intensita) = tonalitaEIntensitaDi(toArgb())
    return Color.hsv(tonalita, intensita * INTENSITA_SU_SCURO, LUMINOSITA_SU_SCURO)
}

/**
 * Quanto restano intensi i colori delle categorie sul tema scuro.
 *
 * Non 1: a piena intensita' e a questa luminosita' i colori diventano fluo, e
 * un anello di fluorescenti sul nero stanca a guardarlo. Tolto un terzo,
 * restano colori accesi senza sembrare luci.
 */
private const val INTENSITA_SU_SCURO = 0.65f

/**
 * Quanto sono chiari i colori delle categorie sul tema scuro.
 *
 * E' FISSO e non proporzionale a quanto era chiaro il colore di partenza, per
 * lo stesso motivo di LUMINOSITA_LIBERA qui sotto: cosi' NESSUN colore puo'
 * finire troppo scuro per vedersi sul nero, qualunque cosa l'utente abbia
 * scelto, e la garanzia viene dalla forma invece che dall'attenzione.
 *
 * Il prezzo e' che due colori diversi solo per quanto sono scuri, sul tema
 * scuro si somiglierebbero. Non succede: nella tavolozza differiscono tutti
 * per tonalita', e il colore fatto a mano ha gia' la luminosita' bloccata.
 *
 * Un effetto voluto: il marrone, che e' un arancione scuro, sul tema scuro
 * diventa una specie di pesca. Non c'e' modo di avere un marrone chiaro — se
 * lo schiarisci smette di essere marrone — e fra un colore riconoscibile che
 * non si distingue e uno diverso che si distingue, qui serve il secondo.
 */
private const val LUMINOSITA_SU_SCURO = 0.92f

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
 * Quanto e' chiaro un colore fatto a mano.
 *
 * E' FISSO e non lo si sceglie, ed e' la scelta che tiene in piedi tutto il
 * resto. Con la luminosita' libera si possono fare un giallo quasi bianco
 * (invisibile sul tema chiaro) e un blu quasi nero (invisibile su quello
 * scuro), e nessun avviso lo impedirebbe. Cosi' invece qualunque colore uno
 * scelga resta leggibile su entrambi i temi.
 *
 * 0.78 e' il valore medio dei diciotto della tavolozza: un colore fatto a mano
 * sta accanto a quelli senza sembrare di un'altra famiglia.
 */
private const val LUMINOSITA_LIBERA = 0.78f

/** Il colore corrispondente a una tonalita' e a un'intensita'. */
fun coloreLibero(tonalita: Float, intensita: Float): Int =
    Color.hsv(tonalita.coerceIn(0f, 360f), intensita.coerceIn(0f, 1f), LUMINOSITA_LIBERA)
        .toArgb()

/**
 * Tonalita' e intensita' di un colore gia' salvato, per riaprire i cursori dove
 * l'utente li aveva lasciati.
 *
 * La luminosita' che si legge viene buttata via: i cursori la rimetteranno a
 * LUMINOSITA_LIBERA. E' il motivo per cui riaprire un colore della tavolozza coi
 * cursori puo' schiarirlo un pochino — e' il prezzo di avere due sole manopole.
 */
fun tonalitaEIntensitaDi(argb: Int): Pair<Float, Float> {
    val rosso = ((argb shr 16) and 0xFF) / 255f
    val verde = ((argb shr 8) and 0xFF) / 255f
    val blu = (argb and 0xFF) / 255f

    val massimo = maxOf(rosso, verde, blu)
    val minimo = minOf(rosso, verde, blu)
    val ampiezza = massimo - minimo

    // Il conto e' scritto a mano invece di usare android.graphics.Color:
    // quella e' una funzione del framework e in un test JVM non esiste, quindi
    // lancia. E' aritmetica pura, non ha ragione di dipendere da Android.
    val gradi = when {
        ampiezza == 0f -> 0f                                   // grigio: tonalita' senza senso
        massimo == rosso -> 60f * (((verde - blu) / ampiezza) % 6f)
        massimo == verde -> 60f * (((blu - rosso) / ampiezza) + 2f)
        else -> 60f * (((rosso - verde) / ampiezza) + 4f)
    }

    return (if (gradi < 0f) gradi + 360f else gradi) to
        (if (massimo == 0f) 0f else ampiezza / massimo)
}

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

/**
 * Le categorie fra cui scegliere nel form di modifica: quelle in uso, piu'
 * quella che l'operazione ha gia', se nel frattempo e' stata archiviata.
 *
 * E' il gemello di `contiPerIlForm`. Senza, aprendo una spesa vecchia per
 * correggere la nota, il form non troverebbe la sua categoria fra le scelte,
 * ne' prenderebbe un'altra (la prima della lista) e salvando la spesa
 * cambierebbe categoria senza che nessuno l'abbia chiesto.
 *
 * Solo se la categoria va bene per quel verso: altrimenti, cambiando da
 * addebito ad accredito, comparirebbe fra le scelte una categoria che a
 * quel lato non e' mai servita.
 */
internal fun categoriePerIlForm(
    inUso: List<Categoria>,
    attuale: Categoria?,
    tipo: Tipo
): List<Categoria> =
    if (attuale == null || !attuale.archiviata || !attuale.verso.vaBenePer(tipo) ||
        inUso.any { it.id == attuale.id }
    ) {
        inUso
    } else {
        inUso + attuale
    }
