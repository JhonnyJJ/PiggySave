package com.matteo.spese.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.formattaEuro
import kotlin.math.cos
import kotlin.math.sin

private const val GIRO = 360f
/** Da dove parte la prima fetta: -90 gradi = ore 12. */
private const val PARTENZA = -90f
/** Ampiezza minima di una fetta, perche' una spesa piccola si veda comunque. */
private const val FETTA_MINIMA = 2f

private val DIAMETRO_ANELLO = 188.dp
private val SPESSORE_ANELLO = 18.dp
private val RAGGIO_ICONE = 146.dp
private val LATO_ICONA = 48.dp
private val LATO_TOTALE = 344.dp
private val SPESSORE_LINEA = 2.dp
/** Quanto la linea si stacca dall'icona prima di partire. */
private val STACCO_DA_ICONA = 3.dp

/**
 * Quanto spazio ha il testo dentro il buco dell'anello.
 *
 * Non e' un numero scelto a occhio: il buco misura il diametro meno due volte
 * lo spessore, e da li' si toglie un margine perche' un testo che tocca l'anello
 * si legge male. Senza questo vincolo il testo userebbe tutta la larghezza del
 * riquadro e finirebbe a cavallo delle fette.
 */
private val LARGHEZZA_CENTRO = DIAMETRO_ANELLO - SPESSORE_ANELLO * 2 - 16.dp

/**
 * L'anello delle uscite del mese, con l'icona di ogni categoria davanti alla
 * propria fetta.
 *
 * Ogni fetta e' larga esattamente quanto la sua quota sul totale speso, e le
 * fette si toccano: l'anello e' interamente colorato, senza tracce ne' stacchi.
 * L'icona sta al centro della propria fetta, quindi segue sempre la sua sezione,
 * e la linea che le unisce e' un semplice segmento radiale. E' anche il motivo
 * per cui nessuna linea puo' attraversare il grafico: una linea radiale non ha
 * modo di tagliare l'anello.
 *
 * Sul cerchio compaiono SOLO le categorie in cui e' uscito qualcosa. E' la
 * conseguenza inevitabile del volerlo tutto colorato: se ogni grado di
 * perimetro appartiene a una spesa, chi non ha speso non ha dove stare.
 * Colorare comunque un suo spicchio direbbe una cosa falsa, e lasciarlo in
 * tinta neutra riporterebbe il grigio. Le categorie inutilizzate stanno quindi
 * nella riga sotto il grafico (vedi CategorieSenzaSpese), a un tocco di
 * distanza come prima.
 *
 * L'anello neutro compare in un solo caso: quando non hai ancora speso niente
 * in tutto il mese. Li' non c'e' nessun colore da mostrare.
 */
@Composable
fun GraficoCategorie(
    uscite: List<TotaleCategoria>,
    totaleUsciteCentesimi: Long,
    saldoCentesimi: Long,
    onCategoria: (Categoria) -> Unit,
    modifier: Modifier = Modifier
) {
    val scuro = sfondoScuro()

    // I colori vanno risolti QUI e non dentro Canvas: il blocco di disegno non
    // e' un contesto @Composable, quindi non puo' leggere il tema.
    val fette = fetteDi(uscite, totaleUsciteCentesimi, scuro)
    val coloreAnelloVuoto = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier.size(LATO_TOTALE), contentAlignment = Alignment.Center) {

        // Un solo Canvas grande quanto tutto il riquadro, non quanto l'anello:
        // le linee devono arrivare fino alle icone, che stanno piu' in fuori.
        Canvas(Modifier.fillMaxSize()) {
            val centro = Offset(size.width / 2, size.height / 2)
            val spessore = SPESSORE_ANELLO.toPx()
            val raggioEsterno = DIAMETRO_ANELLO.toPx() / 2
            // L'arco viene disegnato sul bordo del rettangolo che gli passi, e
            // lo stroke deborda di meta' spessore per lato: il rettangolo va
            // quindi rimpicciolito di meta' spessore, altrimenti l'anello
            // risulterebbe piu' largo del diametro chiesto.
            val raggioMediano = raggioEsterno - spessore / 2
            val riquadro = Size(raggioMediano * 2, raggioMediano * 2)
            val angolo = Offset(centro.x - raggioMediano, centro.y - raggioMediano)

            if (fette.isEmpty()) {
                // Mese senza uscite: non c'e' nessun colore da mostrare.
                drawArc(
                    color = coloreAnelloVuoto,
                    startAngle = 0f,
                    sweepAngle = GIRO,
                    useCenter = false,
                    topLeft = angolo,
                    size = riquadro,
                    style = Stroke(width = spessore)
                )
            } else {
                fette.forEach { fetta ->
                    drawArc(
                        color = fetta.colore,
                        startAngle = fetta.inizio,
                        sweepAngle = fetta.ampiezza,
                        useCenter = false,
                        topLeft = angolo,
                        size = riquadro,
                        style = Stroke(width = spessore)
                    )
                }

                // La linea corre lungo il raggio, dall'icona alla propria fetta.
                fette.forEach { fetta ->
                    disegnaCollegamento(
                        centro = centro,
                        gradi = fetta.centro,
                        colore = fetta.colore,
                        daRaggio = RAGGIO_ICONE.toPx() -
                            LATO_ICONA.toPx() / 2 - STACCO_DA_ICONA.toPx(),
                        aRaggio = raggioEsterno,
                        spessore = SPESSORE_LINEA.toPx()
                    )
                }
            }
        }

        // Il saldo sta nel buco dell'anello: e' il numero piu' importante
        // dell'app, e nel mezzo di un cerchio l'occhio ci finisce da solo.
        //
        // Qui dentro ci sta solo il saldo. Il totale speso nel mese sarebbe una
        // riga di troppo: il buco e' largo poco piu' di 150dp e il testo
        // finirebbe a cavallo delle fette. Sta nella legenda qui sotto.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(LARGHEZZA_CENTRO)
        ) {
            Text(
                stringResource(R.string.saldo_attuale),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                saldoCentesimi.formattaEuro(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Ogni icona al centro della propria fetta.
        fette.forEach { fetta ->
            IconaCategoria(
                categoria = fetta.categoria,
                colore = fetta.colore,
                onClick = { onCategoria(fetta.categoria) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(
                        x = RAGGIO_ICONE * cosDi(fetta.centro),
                        y = RAGGIO_ICONE * sinDi(fetta.centro)
                    )
            )
        }
    }
}

/**
 * Il segmento radiale dall'icona alla propria fetta.
 *
 * Radiale, quindi corre lungo un raggio del cerchio e non puo' in nessun caso
 * attraversare l'anello.
 */
private fun DrawScope.disegnaCollegamento(
    centro: Offset,
    gradi: Float,
    colore: Color,
    daRaggio: Float,
    aRaggio: Float,
    spessore: Float
) {
    if (daRaggio <= aRaggio) return

    drawLine(
        color = colore.copy(alpha = 0.55f),
        start = centro + polare(daRaggio, gradi),
        end = centro + polare(aRaggio, gradi),
        strokeWidth = spessore,
        cap = StrokeCap.Round
    )
}

@Composable
internal fun IconaCategoria(
    categoria: Categoria,
    colore: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lato: androidx.compose.ui.unit.Dp = LATO_ICONA
) {
    val descrizione = stringResource(R.string.registra_in_categoria, categoria.nome)

    Box(
        modifier
            .size(lato)
            .clip(CircleShape)
            .background(colore.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            // Il nome della categoria non e' scritto da nessuna parte: senza
            // questa descrizione un lettore di schermo annuncerebbe "pulsante"
            // e basta, e l'app sarebbe inservibile per chi non vede.
            .semantics { contentDescription = descrizione },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            iconaDi(categoria.icona),
            contentDescription = null,
            tint = colore,
            modifier = Modifier.size(lato / 2)
        )
    }
}

/** Una fetta pronta da disegnare, con la categoria a cui appartiene. */
private data class Fetta(
    val categoria: Categoria,
    val colore: Color,
    val inizio: Float,
    val ampiezza: Float,
    /** Meta' della fetta: e' li' che sta l'icona. */
    val centro: Float
)

private fun fetteDi(
    uscite: List<TotaleCategoria>,
    totaleCentesimi: Long,
    sfondoScuro: Boolean
): List<Fetta> {
    if (uscite.isEmpty() || totaleCentesimi <= 0L) return emptyList()

    var inizio = PARTENZA
    return uscite.map { voce ->
        val ampiezza = GIRO * voce.totaleCentesimi.toFloat() / totaleCentesimi.toFloat()
        val fetta = Fetta(
            categoria = voce.categoria,
            colore = voce.categoria.coloreSu(sfondoScuro),
            inizio = inizio,
            // Nessuno stacco fra le fette: uno spazio lascerebbe intravedere lo
            // sfondo e riporterebbe il grigio sul cerchio. A distinguerle basta
            // che i colori siano diversi.
            ampiezza = ampiezza.coerceAtLeast(FETTA_MINIMA),
            centro = inizio + ampiezza / 2
        )
        inizio += ampiezza
        fetta
    }
}

private fun polare(raggio: Float, gradi: Float): Offset =
    Offset(raggio * cosDi(gradi), raggio * sinDi(gradi))

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
