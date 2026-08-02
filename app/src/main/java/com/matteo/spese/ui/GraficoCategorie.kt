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
/** Spazio fra una fetta e l'altra, in gradi. */
private const val STACCO = 3f
/** Ampiezza minima di una fetta, perche' una spesa piccola si veda comunque. */
private const val FETTA_MINIMA = 2f

private val DIAMETRO_ANELLO = 200.dp
private val SPESSORE_ANELLO = 22.dp
private val RAGGIO_ICONE = 144.dp
private val LATO_ICONA = 48.dp
private val LATO_TOTALE = 320.dp
private val SPESSORE_LINEA = 2.dp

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
 * L'anello delle uscite del mese, con le icone delle categorie tutt'intorno e
 * una linea che collega ogni icona alla propria fetta.
 *
 * Le fette sono proporzionali al totale e riempiono tutto il cerchio; le icone
 * invece stanno in posizioni fisse ed equidistanti. Le due cose non combaciano,
 * ed e' proprio la linea a tenerle insieme: senza, per capire quale fetta sia
 * quale bisognerebbe ogni volta rifare l'abbinamento con i colori.
 *
 * Grazie alla linea, un'icona che finisce davanti alla fetta di un'altra
 * categoria non e' un problema: l'abbinamento e' scritto, non dedotto.
 *
 * Le fette seguono l'ordine delle categorie, non quello degli importi: cosi'
 * ogni fetta nasce gia' vicina alla propria icona e le linee restano corte
 * senza mai incrociarsi. Ordinarle per importo le farebbe saltare da una parte
 * all'altra del cerchio a ogni spesa.
 *
 * Le categorie in cui non hai speso non hanno fetta e non hanno linea: la loro
 * icona resta al suo posto, pronta da toccare per registrare.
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
    val fette = fetteDi(categorie, uscite, totaleUsciteCentesimi, scuro)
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

                // Le linee sopra l'anello, cosi' toccano il bordo della fetta
                // invece di sparirci sotto.
                fette.forEach { fetta ->
                    disegnaCollegamento(
                        centro = centro,
                        fetta = fetta,
                        raggioIcona = RAGGIO_ICONE.toPx(),
                        raggioAnello = raggioEsterno,
                        margineIcona = LATO_ICONA.toPx() / 2 + 3.dp.toPx(),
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

        // Le icone: sempre equidistanti, sempre nello stesso posto.
        categorie.forEachIndexed { posizione, categoria ->
            val gradi = angoloIcona(posizione, categorie.size)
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

/**
 * La linea dall'icona al centro della propria fetta.
 *
 * Parte dal bordo dell'icona e non dal suo centro, altrimenti spunterebbe da
 * sotto la bollicina colorata invece che da fuori.
 */
private fun DrawScope.disegnaCollegamento(
    centro: Offset,
    fetta: Fetta,
    raggioIcona: Float,
    raggioAnello: Float,
    margineIcona: Float,
    spessore: Float
) {
    val daIcona = centro + polare(raggioIcona, fetta.angoloIcona)
    val allAnello = centro + polare(raggioAnello, fetta.centro)

    val tratta = allAnello - daIcona
    val lunghezza = tratta.getDistance()
    // Icona e fetta praticamente sovrapposte: una linea sarebbe un puntino
    // storto, meglio non disegnarla affatto.
    if (lunghezza <= margineIcona) return

    drawLine(
        color = fetta.colore.copy(alpha = 0.55f),
        start = daIcona + tratta / lunghezza * margineIcona,
        end = allAnello,
        strokeWidth = spessore,
        cap = StrokeCap.Round
    )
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
            .size(LATO_ICONA)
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
 * Una fetta pronta da disegnare, con anche l'angolo dell'icona da cui parte
 * la linea di collegamento.
 */
private data class Fetta(
    val colore: Color,
    val inizio: Float,
    val ampiezza: Float,
    /** Meta' della fetta: dove arriva la linea. */
    val centro: Float,
    /** Dove sta l'icona di questa categoria: da dove parte la linea. */
    val angoloIcona: Float
)

/** Dove sta l'icona della categoria in posizione data. Non dipende dalle spese. */
private fun angoloIcona(posizione: Int, quante: Int): Float =
    PARTENZA + posizione * GIRO / quante

private fun fetteDi(
    categorie: List<Categoria>,
    uscite: List<TotaleCategoria>,
    totaleCentesimi: Long,
    sfondoScuro: Boolean
): List<Fetta> {
    if (categorie.isEmpty() || totaleCentesimi <= 0L) return emptyList()

    val spesaPerCategoria = uscite.associate { it.categoria.id to it.totaleCentesimi }

    var inizio = PARTENZA
    val fette = mutableListOf<Fetta>()

    // Si scorrono le CATEGORIE in ordine, non le uscite ordinate per importo:
    // e' cio' che tiene ogni fetta vicina alla propria icona.
    categorie.forEachIndexed { posizione, categoria ->
        val spesa = spesaPerCategoria[categoria.id] ?: return@forEachIndexed

        val ampiezza = GIRO * spesa.toFloat() / totaleCentesimi.toFloat()
        fette += Fetta(
            colore = categoria.coloreSu(sfondoScuro),
            // Lo stacco si toglie dall'ampiezza disegnata ma non
            // dall'avanzamento, altrimenti le fette non chiuderebbero il giro.
            inizio = inizio + STACCO / 2,
            ampiezza = (ampiezza - STACCO).coerceAtLeast(FETTA_MINIMA),
            centro = inizio + ampiezza / 2,
            angoloIcona = angoloIcona(posizione, categorie.size)
        )
        inizio += ampiezza
    }

    return fette
}

private fun polare(raggio: Float, gradi: Float): Offset =
    Offset(raggio * cosDi(gradi), raggio * sinDi(gradi))

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
