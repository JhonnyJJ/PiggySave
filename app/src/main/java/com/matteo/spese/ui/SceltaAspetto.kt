package com.matteo.spese.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.matteo.spese.R

/*
 * I selettori di icona e colore, comuni ai form delle categorie e dei conti.
 *
 * Stavano dentro ModificaCategoriaSheet. Sono usciti quando e' arrivato il
 * secondo form che li voleva: copiarli avrebbe voluto dire due tavolozze che
 * prima o poi si comportano in modo diverso, e la regola 27 (niente colori
 * illeggibili) da tenere in piedi in due posti.
 */

/**
 * La griglia delle icone, disegnate nel colore scelto.
 *
 * L'anteprima usa il colore scelto: icona e colore si guardano insieme, e
 * sceglierli su due griglie separate senza vedere il risultato costringerebbe
 * a immaginarselo.
 */
@Composable
fun SceltaIcona(
    icona: String,
    colore: Int,
    scuro: Boolean,
    onIcona: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ICONE.forEach { (chiave, disegno) ->
            val scelta = chiave == icona
            val tinta = Color(colore).adattaA(scuro)

            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (scelta) tinta.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
                    .then(
                        if (scelta) {
                            Modifier.border(2.dp, tinta, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .selectable(
                        selected = scelta,
                        role = Role.RadioButton,
                        onClick = { onIcona(chiave) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    disegno,
                    // La chiave salvata nel database ("bicchiere") e' tecnica e
                    // non tradotta: il nome da leggere ad alta voce sta in
                    // strings.xml, tramite NOMI_ICONE. Senza, il selettore
                    // sarebbe una griglia di pulsanti muti e indistinguibili.
                    contentDescription = NOMI_ICONE[chiave]?.let {
                        stringResource(it)
                    },
                    tint = if (scelta) tinta else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * La tavolozza, piu' l'ultima casella che apre i cursori del colore fatto a mano.
 *
 * `chiave` e' l'id di cio' che si sta modificando: serve a far ripartire lo
 * stato dei cursori (aperti o chiusi) quando si apre un'altra voce, invece di
 * restare come li si era lasciati sulla precedente.
 */
@Composable
fun SceltaColore(
    colore: Int,
    scuro: Boolean,
    onColore: (Int) -> Unit,
    chiave: Long?
) {
    // I cursori partono gia' aperti se il colore nella tavolozza non c'e': e'
    // l'unico posto da cui puo' essere venuto, e chiuderli costringerebbe a
    // riaprirli per capire da dove.
    var cursoriAperti by rememberSaveable(chiave) { mutableStateOf(colore !in TAVOLOZZA) }

    // stringResource e' @Composable: non si puo' chiamare dentro il blocco
    // semantics{}, che e' una normale lambda. I testi vanno letti adesso e
    // tenuti da parte.
    val etichettaColore = stringResource(R.string.colore_scegli)
    val etichettaColoreScelto = stringResource(R.string.colore_selezionato)
    val etichettaColoreLibero = stringResource(R.string.colore_libero)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TAVOLOZZA.forEach { argb ->
            val scelto = argb == colore
            val mostrato = Color(argb).adattaA(scuro)

            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(mostrato)
                    .selectable(
                        selected = scelto,
                        role = Role.RadioButton,
                        onClick = { onColore(argb) }
                    )
                    // Un cerchio colorato non ha nulla da leggere: senza questa
                    // etichetta chi non vede avrebbe diciotto pulsanti identici
                    // e muti. Il colore in se' non e' dicibile, ma almeno si sa
                    // quale e' quello scelto.
                    .semantics {
                        contentDescription =
                            if (scelto) etichettaColoreScelto else etichettaColore
                    },
                contentAlignment = Alignment.Center
            ) {
                if (scelto) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        // Il segno di spunta sta SOPRA il colore scelto
                        // dall'utente, che puo' essere chiaro o scuro: il
                        // bianco fisso sparirebbe sul giallo.
                        tint = contrastoSu(mostrato),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // L'ultima casella non e' un colore: apre i cursori. Sta in fondo alla
        // fila e non altrove perche' e' la continuazione naturale della scelta,
        // non un'altra funzione.
        val suMisura = colore !in TAVOLOZZA
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    if (suMisura) Color(colore).adattaA(scuro)
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .selectable(
                    selected = suMisura,
                    role = Role.RadioButton,
                    onClick = { cursoriAperti = true }
                )
                .semantics { contentDescription = etichettaColoreLibero },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Colorize,
                contentDescription = null,
                tint = if (suMisura) {
                    contrastoSu(Color(colore).adattaA(scuro))
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(22.dp)
            )
        }
    }

    if (cursoriAperti) {
        Spacer(Modifier.height(16.dp))
        CursoriColore(colore = colore, scuro = scuro, onColore = onColore)
    }
}

/**
 * I due cursori del colore fatto a mano: tonalita' e intensita'.
 *
 * Due e non tre. Il terzo sarebbe la luminosita', ed e' proprio quello che si
 * puo' sbagliare: con la luminosita' libera si arriva a un giallo quasi bianco,
 * invisibile sul tema chiaro, o a un blu quasi nero, invisibile su quello
 * scuro. Tenendola fissa, qualunque colore si scelga resta leggibile su
 * entrambi — e restano due manopole invece di tre.
 *
 * La tonalita' e' il colore in se', l'intensita' quanto e' acceso: al minimo
 * viene un grigio, al massimo una tinta piena.
 */
@Composable
private fun CursoriColore(
    colore: Int,
    scuro: Boolean,
    onColore: (Int) -> Unit
) {
    // Ricavati dal colore invece che tenuti a parte: cosi' toccando una casella
    // della tavolozza i cursori si spostano da soli su quel colore, e non
    // restano fermi su una posizione che non c'entra piu' niente.
    val (tonalita, intensita) = remember(colore) { tonalitaEIntensitaDi(colore) }

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.colore_tonalita),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = tonalita,
            onValueChange = { onColore(coloreLibero(it, intensita)) },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = Color(colore).adattaA(scuro),
                activeTrackColor = Color(colore).adattaA(scuro)
            )
        )

        Text(
            stringResource(R.string.colore_intensita),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = intensita,
            onValueChange = { onColore(coloreLibero(tonalita, it)) },
            // Non si scende sotto un minimo: a intensita' zero tutti i colori
            // diventerebbero lo stesso grigio, e sull'anello le categorie non
            // si distinguerebbero piu' l'una dall'altra.
            valueRange = INTENSITA_MINIMA..1f,
            colors = SliderDefaults.colors(
                thumbColor = Color(colore).adattaA(scuro),
                activeTrackColor = Color(colore).adattaA(scuro)
            )
        )
    }
}

/** Sotto questa, i colori diventano grigi indistinguibili fra loro. */
private const val INTENSITA_MINIMA = 0.25f

/**
 * Bianco o nero, quello che si legge sopra il colore dato.
 *
 * La soglia sulla luminanza e' la stessa regola usata da `sfondoScuro()`.
 * Serve perche' il segno di spunta sta sopra un colore scelto dall'utente: un
 * bianco fisso sparirebbe sul giallo, un nero fisso sul viola scuro.
 */
private fun contrastoSu(colore: Color): Color =
    if (colore.luminance() < 0.5f) Color.White else Color.Black
