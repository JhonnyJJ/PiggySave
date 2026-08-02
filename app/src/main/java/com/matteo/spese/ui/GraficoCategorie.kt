package com.matteo.spese.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
/** Da dove parte il primo settore: -90 gradi = ore 12. */
private const val PARTENZA = -90f
/** Spazio fra un settore e l'altro, in gradi. */
private const val STACCO = 4f
/** Ampiezza minima della parte piena, perche' una spesa piccola si veda comunque. */
private const val PIENO_MINIMO = 3f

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
 * riquadro e finirebbe a cavallo dei settori.
 */
private val LARGHEZZA_CENTRO = DIAMETRO_ANELLO - SPESSORE_ANELLO * 2 - 16.dp

/**
 * L'anello delle uscite del mese, con le icone delle categorie tutt'intorno.
 *
 * Ogni categoria possiede un settore dell'anello sempre suo, largo uguale a
 * tutti gli altri e centrato davanti alla propria icona. Del settore si colora
 * la parte proporzionale a quanto e' stato speso; il resto resta in tinta
 * tenue, la stessa della bollicina dell'icona.
 *
 * Il vantaggio di questa forma rispetto a una torta classica e' che la
 * posizione di una categoria non si sposta mai: il rosso della Salute sta
 * sempre davanti al cuore, anche il mese in cui non ci hai speso niente. In una
 * torta proporzionale le fette si riordinano a ogni spesa e per capire quale sia
 * quale devi ogni volta rifare l'abbinamento con i colori.
 *
 * La parte piena e' rapportata alla categoria che ha speso di piu', non al
 * totale: cosi' la piu' costosa riempie tutto il suo settore e le altre si
 * leggono in rapporto a lei. Rapportarla al totale, con sei categorie piu' o
 * meno pari, lascerebbe ogni settore pieno per un sesto e l'anello sembrerebbe
 * perennemente vuoto.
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
    val scuro = sfondoScuro()

    // I colori vanno risolti QUI e non dentro Canvas: il blocco di disegno non
    // e' un contesto @Composable, quindi non puo' leggere il tema.
    val settori = settoriDi(categorie, uscite, scuro)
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

            if (settori.isEmpty()) {
                drawArc(
                    color = coloreAnelloVuoto,
                    startAngle = 0f,
                    sweepAngle = GIRO,
                    useCenter = false,
                    topLeft = angolo,
                    size = riquadro,
                    style = Stroke(width = spessore)
                )
                return@Canvas
            }

            // Prima tutte le tracce, poi tutti i pieni: cosi' un pieno con le
            // punte arrotondate non finisce mai sotto la traccia del vicino.
            settori.forEach { settore ->
                drawArc(
                    color = settore.colore.copy(alpha = 0.18f),
                    startAngle = settore.inizio,
                    sweepAngle = settore.ampiezza,
                    useCenter = false,
                    topLeft = angolo,
                    size = riquadro,
                    style = Stroke(width = spessore, cap = StrokeCap.Round)
                )
            }
            settori.forEach { settore ->
                if (settore.ampiezzaPiena > 0f) {
                    drawArc(
                        color = settore.colore,
                        startAngle = settore.inizioPieno,
                        sweepAngle = settore.ampiezzaPiena,
                        useCenter = false,
                        topLeft = angolo,
                        size = riquadro,
                        style = Stroke(width = spessore, cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Il saldo sta nel buco dell'anello: e' il numero piu' importante
        // dell'app, e nel mezzo di un cerchio l'occhio ci finisce da solo.
        //
        // Qui dentro ci sta solo il saldo. Il totale speso nel mese sarebbe una
        // riga di troppo: il buco e' largo poco piu' di 150dp e il testo
        // finirebbe a cavallo dei settori. Sta nella legenda qui sotto.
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

        // Le icone, ognuna al centro del proprio settore.
        categorie.forEachIndexed { posizione, categoria ->
            val gradi = centroDelSettore(posizione, categorie.size)
            IconaCategoria(
                categoria = categoria,
                colore = categoria.coloreSu(scuro),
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

/**
 * Un settore gia' pronto da disegnare: la traccia sempre presente e la parte
 * piena proporzionale alla spesa, entrambe centrate sulla stessa direzione.
 */
private data class Settore(
    val colore: Color,
    val inizio: Float,
    val ampiezza: Float,
    val inizioPieno: Float,
    val ampiezzaPiena: Float
)

/** Dove guarda la categoria in posizione data: e' anche dove sta la sua icona. */
private fun centroDelSettore(posizione: Int, quante: Int): Float =
    PARTENZA + posizione * GIRO / quante

private fun settoriDi(
    categorie: List<Categoria>,
    uscite: List<TotaleCategoria>,
    sfondoScuro: Boolean
): List<Settore> {
    if (categorie.isEmpty()) return emptyList()

    val spesaPerCategoria = uscite.associate { it.categoria.id to it.totaleCentesimi }
    val massimo = spesaPerCategoria.values.maxOrNull() ?: 0L

    val ampiezzaSettore = GIRO / categorie.size - STACCO

    return categorie.mapIndexed { posizione, categoria ->
        val centro = centroDelSettore(posizione, categorie.size)
        val spesa = spesaPerCategoria[categoria.id] ?: 0L

        val ampiezzaPiena = when {
            spesa <= 0L || massimo <= 0L -> 0f
            else -> (ampiezzaSettore * spesa.toFloat() / massimo.toFloat())
                // Una spesa da un euro contro un massimo da mille darebbe un
                // arco di frazioni di grado, cioe' niente. Meglio un segno
                // piccolo ma visibile che l'apparenza di non aver speso nulla.
                .coerceIn(PIENO_MINIMO, ampiezzaSettore)
        }

        Settore(
            colore = categoria.coloreSu(sfondoScuro),
            inizio = centro - ampiezzaSettore / 2,
            ampiezza = ampiezzaSettore,
            // Il pieno cresce dal centro verso i due lati, cosi' resta sempre
            // davanti all'icona invece di allontanarsene crescendo.
            inizioPieno = centro - ampiezzaPiena / 2,
            ampiezzaPiena = ampiezzaPiena
        )
    }
}

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
