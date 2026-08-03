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
/** Da dove parte il primo spicchio: -90 gradi = ore 12. */
private const val PARTENZA = -90f
/** Spazio fra una fetta e l'altra, in gradi. */
private const val STACCO = 3f
/** Ampiezza minima di una fetta, perche' una spesa piccola si veda comunque. */
private const val FETTA_MINIMA = 2f

/**
 * Quanto perimetro spetta a una categoria in cui non hai speso nulla, espresso
 * come frazione della spesa media.
 *
 * Serve solo a darle un posto dove stare con la sua icona. Piu' e' piccolo,
 * piu' l'anello risulta pieno; troppo piccolo e le icone delle categorie
 * inutilizzate finiscono appiccicate fra loro.
 */
private const val QUOTA_SENZA_SPESE = 1f / 3f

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
 * Ogni categoria occupa uno spicchio di perimetro largo quanto la sua spesa, e
 * la sua icona sta esattamente al centro di quello spicchio: l'icona segue
 * sempre la propria sezione, e la linea che le unisce e' un semplice segmento
 * radiale. E' anche il motivo per cui nessuna linea puo' attraversare il
 * grafico: una linea radiale non ha modo di tagliare l'anello.
 *
 * Le categorie in cui non hai speso non hanno una fetta colorata ma tengono
 * comunque il loro spicchio, ridotto: senza, non avrebbero un posto sul cerchio
 * e non potresti toccarle per registrare una spesa. Li' l'anello mostra la
 * traccia neutra, quindi il cerchio resta chiuso e si legge a colpo d'occhio
 * dove non e' uscito niente.
 *
 * Il prezzo di questa scelta e' che le fette non misurano la percentuale sul
 * totale in senso stretto, perche' quei pochi gradi vanno alle categorie a
 * zero. I rapporti fra le categorie che hanno speso restano pero' esatti, ed e'
 * quello che si guarda davvero; i numeri precisi sono comunque nella legenda
 * qui sotto.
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
    val posti = postiDi(categorie, uscite, totaleUsciteCentesimi, scuro)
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

            val conFetta = posti.filter { it.haFetta }

            // La traccia: un cerchio intero in tinta neutra, sotto tutto il
            // resto. E' cio' che tiene l'anello chiuso anche quando le fette
            // non coprono l'intero giro, cioe' quando qualche categoria non ha
            // speso nulla.
            //
            // Non e' una "sezione fantasma": non e' divisa per categoria e non
            // suggerisce proporzioni inesistenti. E' semplicemente l'anello
            // vuoto, e dove si vede vuol dire che li' non hai speso.
            drawArc(
                color = coloreAnelloVuoto,
                startAngle = 0f,
                sweepAngle = GIRO,
                useCenter = false,
                topLeft = angolo,
                size = riquadro,
                style = Stroke(width = spessore)
            )

            if (conFetta.isNotEmpty()) {
                conFetta.forEach { posto ->
                    drawArc(
                        color = posto.colore,
                        startAngle = posto.inizioFetta,
                        sweepAngle = posto.ampiezzaFetta,
                        useCenter = false,
                        topLeft = angolo,
                        size = riquadro,
                        style = Stroke(width = spessore)
                    )
                }

                // La linea corre lungo il raggio, dall'icona alla propria fetta.
                conFetta.forEach { posto ->
                    disegnaCollegamento(
                        centro = centro,
                        gradi = posto.angoloIcona,
                        colore = posto.colore,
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

        // Ogni icona al centro del proprio spicchio, cioe' davanti alla propria
        // fetta.
        posti.forEach { posto ->
            IconaCategoria(
                categoria = posto.categoria,
                colore = posto.colore,
                onClick = { onCategoria(posto.categoria) },
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(
                        x = RAGGIO_ICONE * cosDi(posto.angoloIcona),
                        y = RAGGIO_ICONE * sinDi(posto.angoloIcona)
                    )
            )
        }
    }
}

/**
 * Il segmento radiale dall'icona alla propria fetta.
 *
 * Radiale, quindi corre lungo un raggio del cerchio e non puo' in nessun caso
 * attraversare l'anello. Prima la linea univa due punti a raggi e angoli
 * diversi, e quella corda tagliava dentro il grafico ogni volta che i due
 * angoli si allontanavano, cosa che dipendeva dagli importi.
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
 * Il posto di una categoria sul cerchio: dove sta la sua icona e, se ha speso,
 * dove va disegnata la sua fetta. Le due cose condividono lo stesso spicchio,
 * ed e' per questo che l'icona finisce sempre davanti alla propria sezione.
 */
private data class Posto(
    val categoria: Categoria,
    val colore: Color,
    val angoloIcona: Float,
    val haFetta: Boolean,
    val inizioFetta: Float,
    val ampiezzaFetta: Float
)

private fun postiDi(
    categorie: List<Categoria>,
    uscite: List<TotaleCategoria>,
    totaleCentesimi: Long,
    sfondoScuro: Boolean
): List<Posto> {
    if (categorie.isEmpty()) return emptyList()

    val spesaPerCategoria = uscite.associate { it.categoria.id to it.totaleCentesimi }

    // Chi non ha speso prende comunque un pezzetto di perimetro, altrimenti non
    // avrebbe un posto dove stare. A mese completamente vuoto i pesi risultano
    // tutti uguali e le icone tornano equidistanti, che e' esattamente cio' che
    // serve quando non c'e' niente da confrontare.
    val spesaMedia = totaleCentesimi.toFloat() / categorie.size
    val quotaSenzaSpese = (spesaMedia * QUOTA_SENZA_SPESE).coerceAtLeast(1f)

    val pesi = categorie.map { categoria ->
        val spesa = spesaPerCategoria[categoria.id] ?: 0L
        if (spesa > 0L) spesa.toFloat() else quotaSenzaSpese
    }
    val sommaPesi = pesi.sum()

    var inizio = PARTENZA
    return categorie.mapIndexed { posizione, categoria ->
        val ampiezza = GIRO * pesi[posizione] / sommaPesi
        val posto = Posto(
            categoria = categoria,
            colore = categoria.coloreSu(sfondoScuro),
            angoloIcona = inizio + ampiezza / 2,
            haFetta = (spesaPerCategoria[categoria.id] ?: 0L) > 0L,
            // Lo stacco si toglie dall'ampiezza disegnata ma non
            // dall'avanzamento, altrimenti le fette non chiuderebbero il giro.
            inizioFetta = inizio + STACCO / 2,
            ampiezzaFetta = (ampiezza - STACCO).coerceAtLeast(FETTA_MINIMA)
        )
        inizio += ampiezza
        posto
    }
}

private fun polare(raggio: Float, gradi: Float): Offset =
    Offset(raggio * cosDi(gradi), raggio * sinDi(gradi))

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
