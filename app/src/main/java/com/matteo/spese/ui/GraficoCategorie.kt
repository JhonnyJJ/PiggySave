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
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Sotto questo corpo i totali al centro non si rimpiccioliscono piu'.
 *
 * Su uno schermo basso il cerchio si fa piccolo (vedi ZonaGrafico in
 * SpeseScreen) e con lui il buco in mezzo. Il totale ha `maxLines = 1`, e con
 * il corpo di sempre non ci stava piu': andava a capo dopo il segno e restava
 * a schermo solo il "−". Ora il testo cala fino a starci.
 */
private val CORPO_MINIMO = 12.sp

/** Oltre questo il grafico non cresce: su un tablet diventerebbe un manifesto. */
private val LATO_MASSIMO = 420.dp

/**
 * Come si divide il cerchietto di un'icona che porta anche la sua percentuale.
 *
 * La percentuale sta **dentro** il cerchietto, sotto al simbolo, e non sotto al
 * cerchietto. Non e' una scelta di gusto: le icone orbitano gia' a un passo dal
 * bordo del riquadro (F_INGOMBRO_ICONE e' 0.4975 su un massimo di 0.5), quindi
 * fuori non c'e' un millimetro dove scrivere. Metterlo comunque avrebbe voluto
 * dire tirare le icone verso il centro, dove pero' c'e' l'anello, e quindi
 * rimpicciolire anche l'anello e il buco in cui stanno i totali: un numero in
 * piu' pagato con tutto il resto piu' piccolo.
 *
 * Il corpo del testo e' una frazione del cerchietto e non una misura in sp:
 * questa scritta e' parte di un disegno, e se seguisse la dimensione di
 * carattere del sistema, con quella grande sfonderebbe il cerchio che la
 * contiene. Chi ha bisogno di caratteri grandi la percentuale la trova scritta
 * per esteso nella legenda sotto il grafico, e il lettore di schermo la
 * annuncia insieme al nome della categoria.
 */
private const val F_GLIFO = 0.5f
private const val F_GLIFO_CON_QUOTA = 0.40f
private const val F_TESTO_QUOTA = 0.24f

private val SPESSORE_LINEA = 2.dp
/** Quanto la linea si stacca dall'icona prima di partire. */
private val STACCO_DA_ICONA = 3.dp

/** Il lato oltre il quale le icone uscirebbero dal riquadro. Vedi il test. */
internal const val F_INGOMBRO_ICONE = F_RAGGIO_ICONE + F_LATO_ICONA / 2

/**
 * Quanti gradi devono separare due icone vicine perche' non si tocchino.
 *
 * Non e' un numero a occhio: un'icona larga F_LATO_ICONA, vista dal centro alla
 * distanza F_RAGGIO_ICONE, occupa
 * `2 * asin((F_LATO_ICONA / 2) / F_RAGGIO_ICONE)` gradi, cioe' circa 19.6. I
 * gradi in piu' sono l'aria fra una e l'altra: attaccate si leggerebbero come
 * un blocco unico.
 */
internal const val SEPARAZIONE_MINIMA = 24f

/**
 * Allontana gli angoli troppo vicini, restando il piu' possibile vicino a dove
 * erano.
 *
 * Serve perche' le icone stanno al centro della propria fetta, e due fette
 * sottili e vicine mettono le loro icone una sopra l'altra. Succedeva gia'
 * prima, ma il filtro per periodo lo rende normale: su "oggi" spesso c'e' una
 * spesa grande e tante piccole, e le piccole si ammucchiano tutte in un
 * angolino.
 *
 * Il metodo e' un rilassamento: si guarda ogni coppia di vicini e, se sono
 * troppo stretti, si allontanano di meta' della differenza ciascuno. Ripetuto
 * qualche volta, il sistema si assesta. Non e' la soluzione ottima al problema
 * (che e' quello classico delle etichette su un grafico), ma su una decina di
 * icone si assesta in pochi giri e sposta ognuna il minimo indispensabile.
 *
 * Gli angoli arrivano gia' in ordine crescente, perche' le fette sono disposte
 * una dopo l'altra lungo il cerchio.
 */
internal fun distanzia(centri: List<Float>, minimo: Float): List<Float> {
    val quante = centri.size
    if (quante <= 1) return centri

    // Se non ci stanno comunque, non c'e' niente da salvare: distribuirle in
    // parti uguali e' l'unica disposizione in cui nessuna copre un'altra piu'
    // delle altre.
    if (quante * minimo >= GIRO) {
        return List(quante) { centri.first() + it * (GIRO / quante) }
    }

    val angoli = centri.toMutableList()
    repeat(GIRI_DI_ASSESTAMENTO) {
        for (i in angoli.indices) {
            val dopo = (i + 1) % quante
            // Sull'ultima coppia si passa dal capo: il vicino "successivo" e'
            // il primo, un giro piu' avanti.
            val distanza =
                if (dopo == 0) angoli[dopo] + GIRO - angoli[i] else angoli[dopo] - angoli[i]
            val mancante = minimo - distanza
            if (mancante > 0) {
                angoli[i] -= mancante / 2
                angoli[dopo] += mancante / 2
            }
        }
    }
    return angoli
}

/** Quante volte ripetere il rilassamento. Oltre, non cambia piu' niente. */
private const val GIRI_DI_ASSESTAMENTO = 24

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

    // Le icone non stanno per forza al centro esatto della propria fetta: se
    // due fette sono sottili e vicine, le loro icone si sovrapporrebbero. Qui
    // vengono allontanate quel tanto che basta a non toccarsi.
    val angoliIcone = distanzia(fette.map { it.centro }, SEPARAZIONE_MINIMA)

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

                // La linea va dall'icona alla propria fetta. Quando l'icona e'
                // stata spostata per non accavallarsi, i due angoli non
                // coincidono e la linea risulta un po' inclinata: e' proprio
                // quella pendenza a dire quale fetta appartiene a quale icona.
                fette.forEachIndexed { i, fetta ->
                    disegnaCollegamento(
                        centro = centro,
                        gradiIcona = angoliIcone[i],
                        gradiFetta = fetta.centro,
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
        // Una riga si mostra solo se ha qualcosa da dire. "− 0,00 €" non e' un
        // totale: il segno davanti a uno zero non significa niente, e due zeri
        // non si leggono come "qui non hai speso" ma come un numero che non e'
        // arrivato. Vale anche per il periodo in cui e' solo entrato qualcosa:
        // li' l'assenza della riga rossa dice gia' tutto.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(larghezzaCentro)
        ) {
            if (totaleUsciteCentesimi == 0L && totaleAccreditiCentesimi == 0L) {
                Text(
                    stringResource(R.string.periodo_senza_operazioni),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                if (totaleUsciteCentesimi != 0L) {
                    Text(
                        stringResource(
                            R.string.importo_addebito,
                            totaleUsciteCentesimi.formattaEuro()
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        // Rimpicciolisce invece di andare a capo: vedi CORPO_MINIMO.
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = CORPO_MINIMO,
                            maxFontSize = MaterialTheme.typography.titleLarge.fontSize
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (totaleAccreditiCentesimi != 0L) {
                    Text(
                        stringResource(
                            R.string.importo_accredito,
                            totaleAccreditiCentesimi.formattaEuro()
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        // Rimpicciolisce invece di andare a capo: vedi CORPO_MINIMO.
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = CORPO_MINIMO,
                            maxFontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Ogni icona davanti alla propria fetta, spostata se serve.
        fette.forEachIndexed { i, fetta ->
            IconaCategoria(
                categoria = fetta.categoria,
                colore = fetta.colore,
                onClick = { onCategoria(fetta.categoria) },
                lato = latoIcona,
                percentuale = fetta.percentuale,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(
                        x = raggioIcone * cosDi(angoliIcone[i]),
                        y = raggioIcone * sinDi(angoliIcone[i])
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
    gradiIcona: Float,
    gradiFetta: Float,
    colore: Color,
    daRaggio: Float,
    aRaggio: Float,
    spessore: Float
) {
    if (daRaggio <= aRaggio) return

    drawLine(
        color = colore.copy(alpha = 0.55f),
        start = centro + polare(daRaggio, gradiIcona),
        end = centro + polare(aRaggio, gradiFetta),
        strokeWidth = spessore,
        cap = StrokeCap.Round
    )
}

/**
 * Il cerchietto di una categoria, con dentro il suo simbolo e — sull'anello —
 * quanto pesa sul totale del periodo.
 *
 * `percentuale` e' null dove la domanda non ha senso: nella riga delle
 * categorie in cui non e' uscito niente, dove sarebbe zero per tutte.
 */
@Composable
internal fun IconaCategoria(
    categoria: Categoria,
    colore: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    lato: Dp = 48.dp,
    percentuale: Int? = null
) {
    val quota = percentuale?.let { quotaScritta(it) }

    // La percentuale entra nella descrizione invece di essere un secondo
    // annuncio: sono la stessa informazione, e un lettore di schermo che dicesse
    // "Casa" e poi "38%" costringerebbe a tenere insieme due voci separate.
    val descrizione = when {
        // Un mese passato puo' avere una fetta di una categoria archiviata
        // dopo: la fetta resta, perche' quei soldi sono usciti li', ma
        // toccarla non apre il form, che quella categoria non la propone piu'.
        categoria.archiviata && quota != null ->
            stringResource(R.string.categoria_archiviata_quota, categoria.nome, quota)
        categoria.archiviata -> categoria.nome
        quota == null -> stringResource(R.string.registra_in_categoria, categoria.nome)
        else -> stringResource(R.string.registra_in_categoria_quota, categoria.nome, quota)
    }

    Box(
        modifier
            .size(lato)
            .clip(CircleShape)
            .background(colore.copy(alpha = 0.18f))
            .clickable(enabled = !categoria.archiviata, onClick = onClick)
            // Il nome della categoria non e' scritto da nessuna parte: senza
            // questa descrizione un lettore di schermo annuncerebbe "pulsante"
            // e basta, e l'app sarebbe inservibile per chi non vede.
            // mergeDescendants: la percentuale qui dentro e' gia' nella
            // descrizione, e senza verrebbe annunciata anche per conto suo.
            .semantics(mergeDescendants = true) { contentDescription = descrizione },
        contentAlignment = Alignment.Center
    ) {
        if (quota == null) {
            Icon(
                iconaDi(categoria.icona),
                contentDescription = null,
                tint = colore,
                modifier = Modifier.size(lato * F_GLIFO)
            )
        } else {
            // Il corpo del testo si ricava dal lato del cerchietto: vedi il
            // commento su F_TESTO_QUOTA per il perche' non sia in sp.
            val corpo = with(LocalDensity.current) { (lato * F_TESTO_QUOTA).toSp() }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    iconaDi(categoria.icona),
                    contentDescription = null,
                    tint = colore,
                    modifier = Modifier.size(lato * F_GLIFO_CON_QUOTA)
                )
                Text(
                    quota,
                    color = colore,
                    fontSize = corpo,
                    // Senza, l'interlinea resterebbe quella dello stile (16sp
                    // fissi) e la scritta si porterebbe dietro un margine piu'
                    // alto di lei, spingendo il simbolo fuori dal cerchio.
                    lineHeight = corpo * 1.1f,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

/**
 * La percentuale come va scritta.
 *
 * Zero non vuol dire "niente": vuol dire meno di mezzo punto, cioe' una spesa
 * che esiste ma non arriva all'uno per cento. Scrivere "0%" accanto a un'icona
 * che sull'anello ha comunque la sua fetta si leggerebbe come un errore.
 */
@Composable
internal fun quotaScritta(percentuale: Int): String =
    if (percentuale <= 0) stringResource(R.string.quota_categoria_minima)
    else stringResource(R.string.quota_categoria, percentuale)

/** Una fetta pronta da disegnare, con la categoria a cui appartiene. */
private data class Fetta(
    val categoria: Categoria,
    val colore: Color,
    val inizio: Float,
    val ampiezza: Float,
    /** Meta' della fetta: e' li' che sta l'icona. */
    val centro: Float,
    /**
     * Quanto pesa sul totale, gia' arrotondata dal ViewModel.
     *
     * Non si ricava dall'ampiezza della fetta, che qui sopra viene allargata al
     * minimo visibile (FETTA_MINIMA): quella e' una bugia utile per far vedere
     * le spese piccole, e leggerla come un numero la trasformerebbe in una
     * bugia e basta.
     */
    val percentuale: Int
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
            centro = inizio + ampiezza / 2,
            percentuale = voce.percentuale
        )
        inizio += ampiezza
        fetta
    }
}

private fun polare(raggio: Float, gradi: Float): Offset =
    Offset(raggio * cosDi(gradi), raggio * sinDi(gradi))

private fun cosDi(gradi: Float): Float = cos(Math.toRadians(gradi.toDouble())).toFloat()
private fun sinDi(gradi: Float): Float = sin(Math.toRadians(gradi.toDouble())).toFloat()
