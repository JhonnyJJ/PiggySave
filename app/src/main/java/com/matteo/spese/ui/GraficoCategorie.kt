package com.matteo.spese.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
/** Ampiezza minima di una fetta, perche' una spesa piccola si veda comunque. */
private const val FETTA_MINIMA = 2f

/**
 * Le misure del grafico, tutte espresse come frazione del suo lato.
 *
 * Prima erano dp fissi (riquadro 344.dp), e non andava bene per due motivi. Su
 * uno schermo da 360dp quel riquadro piu' i margini sborda; e sugli schermi
 * normali era gia' l'87% della larghezza, quindi il cerchio non poteva crescere
 * di un millimetro. Con le frazioni il disegno si adatta invece di rompersi, e
 * ingrandirlo e' questione di passargli un lato piu' grande.
 *
 * Il vincolo che tiene insieme i numeri: le icone devono stare dentro il
 * riquadro, cioe' RAGGIO_ICONE + LATO_ICONA/2 non puo' superare 0.5. Lo verifica
 * un test, perche' sforarlo taglia le icone e non lo si nota fino a che una
 * categoria non finisce proprio in cima.
 */
private const val F_DIAMETRO_ANELLO = 0.62f
private const val F_SPESSORE_ANELLO = 0.058f
private const val F_RAGGIO_ICONE = 0.425f
private const val F_LATO_ICONA = 0.145f
/** Margine fra il testo e l'anello: un testo che lo tocca si legge male. */
private const val F_MARGINE_CENTRO = 0.05f

/** Oltre questo il grafico non cresce: su un tablet diventerebbe un manifesto. */
private val LATO_MASSIMO = 420.dp

private val SPESSORE_LINEA = 2.dp
/** Quanto la linea si stacca dall'icona prima di partire. */
private val STACCO_DA_ICONA = 3.dp

/** Il lato oltre il quale le icone uscirebbero dal riquadro. Vedi il test. */
internal const val F_INGOMBRO_ICONE = F_RAGGIO_ICONE + F_LATO_ICONA / 2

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
    totaleAccreditiCentesimi: Long,
    onCategoria: (Categoria) -> Unit,
    modifier: Modifier = Modifier
) {
    val scuro = sfondoScuro()

    // I colori vanno risolti QUI e non dentro Canvas: il blocco di disegno non
    // e' un contesto @Composable, quindi non puo' leggere il tema.
    val fette = fetteDi(uscite, totaleUsciteCentesimi, scuro)
    val coloreAnelloVuoto = MaterialTheme.colorScheme.surfaceVariant

    BoxWithConstraints(modifier) {
        // Il grafico prende tutta la larghezza che gli danno, entro un massimo.
        // Le misure vere nascono tutte da qui.
        val lato = minOf(maxWidth, LATO_MASSIMO)
        val diametroAnello = lato * F_DIAMETRO_ANELLO
        val spessoreAnello = lato * F_SPESSORE_ANELLO
        val raggioIcone = lato * F_RAGGIO_ICONE
        val latoIcona = lato * F_LATO_ICONA
        val larghezzaCentro =
            lato * (F_DIAMETRO_ANELLO - F_SPESSORE_ANELLO * 2 - F_MARGINE_CENTRO)

        Box(Modifier.size(lato), contentAlignment = Alignment.Center) {

        // Un solo Canvas grande quanto tutto il riquadro, non quanto l'anello:
        // le linee devono arrivare fino alle icone, che stanno piu' in fuori.
        Canvas(Modifier.fillMaxSize()) {
            val centro = Offset(size.width / 2, size.height / 2)
            val spessore = spessoreAnello.toPx()
            val raggioEsterno = diametroAnello.toPx() / 2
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
                        daRaggio = raggioIcone.toPx() -
                            latoIcona.toPx() / 2 - STACCO_DA_ICONA.toPx(),
                        aRaggio = raggioEsterno,
                        spessore = SPESSORE_LINEA.toPx()
                    )
                }
            }
        }

        // Nel buco dell'anello i due totali del mese: quanto e' uscito e quanto
        // e' entrato. Il saldo, che stava qui, e' andato sulla linguetta del
        // pannello, perche' non e' un numero del mese: viene da sempre, e
        // metterlo in mezzo a due totali mensili lo faceva leggere come se lo
        // fosse anche lui.
        //
        // Niente etichette "Addebiti"/"Accrediti": il segno e il colore dicono
        // gia' quale e' quale, e quattro righe di testo non ci starebbero senza
        // ingrandire l'anello oltre la larghezza dello schermo.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(larghezzaCentro)
        ) {
            Text(
                stringResource(
                    R.string.importo_addebito,
                    totaleUsciteCentesimi.formattaEuro()
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                stringResource(
                    R.string.importo_accredito,
                    totaleAccreditiCentesimi.formattaEuro()
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Ogni icona al centro della propria fetta.
        fette.forEach { fetta ->
            IconaCategoria(
                categoria = fetta.categoria,
                colore = fetta.colore,
                onClick = { onCategoria(fetta.categoria) },
                lato = latoIcona,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(
                        x = raggioIcone * cosDi(fetta.centro),
                        y = raggioIcone * sinDi(fetta.centro)
                    )
            )
        }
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
    lato: Dp = 48.dp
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
