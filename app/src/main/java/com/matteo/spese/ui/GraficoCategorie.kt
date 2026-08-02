package com.matteo.spese.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.formattaEuro
import kotlin.math.cos
import kotlin.math.sin

private const val GIRO = 360f
/** Da dove parte la prima fetta: -90 gradi = ore 12. */
private const val PARTENZA = -90f
/** Spazio fra una fetta e l'altra, in gradi. */
private const val STACCO = 3f

private val DIAMETRO_ANELLO = 200.dp
private val SPESSORE_ANELLO = 22.dp
private val RAGGIO_ICONE = 144.dp
private val LATO_TOTALE = 320.dp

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
 * L'anello delle uscite del mese, con le icone delle categorie tutt'intorno.
 *
 * Due disposizioni diverse, di proposito:
 *
 * - le FETTE sono proporzionali a quanto hai speso, e ci sono solo per le
 *   categorie in cui hai speso davvero questo mese;
 * - le ICONE sono equidistanti e ci sono tutte, comprese quelle a zero.
 *
 * Il motivo e' che l'icona non e' un'etichetta della fetta: e' un pulsante per
 * registrare una spesa. Se comparisse solo per le categorie gia' usate, a inizio
 * mese la schermata sarebbe vuota e non potresti registrare niente. A legare le
 * due cose ci pensa il colore, che e' lo stesso.
 */
@Composable
fun GraficoCategorie(
    categorie: List<Categoria>,
    uscite: List<TotaleCategoria>,
    totaleUsciteCentesimi: Long,
    saldoCentesimi: Long,
    onCategoria: (Categoria) -> Unit,
    modifier: Modifier = Modifier
) {
    val sfondoScuro = sfondoScuro()

    // I colori vanno risolti QUI e non dentro Canvas: il blocco di disegno non
    // e' un contesto @Composable, quindi non puo' leggere il tema.
    val fette = fetteDi(uscite, totaleUsciteCentesimi, sfondoScuro)
    val coloreAnelloVuoto = MaterialTheme.colorScheme.surfaceVariant

    Box(modifier.size(LATO_TOTALE), contentAlignment = Alignment.Center) {

        Canvas(Modifier.size(DIAMETRO_ANELLO)) {
            val spessore = SPESSORE_ANELLO.toPx()
            // L'arco viene disegnato sul bordo del rettangolo che gli passi, e
            // lo stroke deborda di meta' spessore per lato: senza questo rientro
            // l'anello uscirebbe dal Canvas e verrebbe tagliato.
            val rientro = spessore / 2
            val riquadro = Size(size.width - spessore, size.height - spessore)
            val angolo = Offset(rientro, rientro)

            if (fette.isEmpty()) {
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

        // Le icone: equidistanti sul cerchio, partendo dalle ore 12.
        categorie.forEachIndexed { posizione, categoria ->
            val gradi = PARTENZA + posizione * GIRO / categorie.size
            IconaCategoria(
                categoria = categoria,
                colore = categoria.coloreSu(sfondoScuro),
                onClick = { onCategoria(categoria) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(x = RAGGIO_ICONE * cosDi(gradi), y = RAGGIO_ICONE * sinDi(gradi))
            )
        }
    }
}

@Composable
private fun IconaCategoria(
    categoria: Categoria,
    colore: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val descrizione = stringResource(R.string.registra_in_categoria, categoria.nome)

    Box(
        modifier
            .size(48.dp)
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
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Una fetta gia' pronta da disegnare: colore, angolo di partenza e ampiezza. */
private data class Fetta(
    val colore: Color,
    val inizio: Float,
    val ampiezza: Float
)

private fun fetteDi(
    uscite: List<TotaleCategoria>,
    totaleCentesimi: Long,
    sfondoScuro: Boolean
): List<Fetta> {
    if (uscite.isEmpty() || totaleCentesimi <= 0) return emptyList()

    var inizio = PARTENZA
    return uscite.map { voce ->
        val ampiezza = GIRO * voce.totaleCentesimi.toFloat() / totaleCentesimi.toFloat()
        val fetta = Fetta(
            colore = voce.categoria.coloreSu(sfondoScuro),
            // Lo stacco si toglie dall'ampiezza ma non dall'avanzamento,
            // altrimenti le fette non chiuderebbero il giro.
            inizio = inizio + STACCO / 2,
            // Con una sola categoria l'anello e' pieno: uno stacco creerebbe
            // una fessura senza motivo. coerceAtLeast tiene visibili le fette
            // piccolissime invece di farle sparire.
            ampiezza = if (uscite.size == 1) GIRO else (ampiezza - STACCO).coerceAtLeast(1f)
        )
        inizio += ampiezza
        fetta
    }
}

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
