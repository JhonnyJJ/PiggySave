package com.matteo.spese.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import com.matteo.spese.R
import com.matteo.spese.data.Verso

/**
 * Il form di una categoria, usato sia per crearne una sia per modificarla.
 *
 * `voce` null significa "nuova": e' l'unica differenza fra i due casi, insieme
 * al titolo e alla presenza del pulsante che elimina. Un form solo invece di due
 * quasi identici, per lo stesso motivo di NuovoMovimentoSheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModificaCategoriaSheet(
    voce: VoceCategoria?,
    altre: List<VoceCategoria>,
    onChiudi: () -> Unit,
    onSalva: (nome: String, icona: String, coloreArgb: Int, verso: Verso) -> Unit,
    onElimina: () -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scuro = sfondoScuro()
    val categoria = voce?.categoria

    // rememberSaveable con una chiave sull'id: se ruoti il telefono col form
    // aperto non perdi quello che hai scritto, ma aprendo una categoria diversa
    // i campi ripartono dai suoi valori invece di restare su quelli di prima.
    var nome by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.nome ?: "")
    }
    var icona by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.icona ?: ICONE.keys.first())
    }
    var colore by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.coloreArgb ?: TAVOLOZZA.first())
    }
    // USCITA come partenza per una categoria nuova: e' quello che sono quasi
    // tutte, ed e' quello che erano tutte fino alla versione 4 del database.
    var verso by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria?.verso ?: Verso.USCITA)
    }
    // I cursori partono gia' aperti se la categoria ha un colore che nella
    // tavolozza non c'e': e' l'unico posto da cui puo' essere venuto, e
    // chiuderli costringerebbe a riaprirli per capire da dove.
    var cursoriAperti by rememberSaveable(categoria?.id) {
        mutableStateOf(categoria != null && categoria.coloreArgb !in TAVOLOZZA)
    }

    // Vuoto e gia' usato sono due cose diverse, e vanno tenute separate: al
    // primo giro il nome e' per forza vuoto, e mostrare li' "c'e' gia' una
    // categoria con questo nome" sarebbe un rimprovero per una colpa
    // inesistente. Il campo vuoto spegne Salva e basta, senza dire niente.
    val vuoto = nome.isBlank()
    val nomeOccupato = !vuoto && !altre.nomeLibero(nome, sePropria = categoria?.id)
    val puoSalvare = !vuoto && !nomeOccupato

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                // Una quarantina di icone, diciotto colori, i cursori e tre
                // campi: su uno schermo piccolo, o con i caratteri di sistema
                // ingranditi, il pulsante Salva finirebbe sotto il bordo e la
                // categoria non si potrebbe salvare. Il foglio si trascina, ma
                // non scorre da solo.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(
                    if (categoria == null) R.string.nuova_categoria
                    else R.string.modifica_categoria
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = nome,
                onValueChange = { nome = it },
                label = { Text(stringResource(R.string.campo_nome_categoria)) },
                singleLine = true,
                isError = nomeOccupato,
                supportingText = {
                    if (nomeOccupato) Text(stringResource(R.string.nome_gia_usato))
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_verso_categoria),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            // Tre scelte e non una spunta "vale anche per le entrate": con la
            // spunta, "solo entrate" si direbbe togliendo il verso principale,
            // che non e' una cosa che si possa scrivere su un interruttore.
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Verso.entries.forEachIndexed { indice, scelta ->
                    SegmentedButton(
                        selected = verso == scelta,
                        onClick = { verso = scelta },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = indice,
                            count = Verso.entries.size
                        )
                    ) {
                        Text(stringResource(etichettaVerso(scelta)))
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_icona),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            // L'anteprima usa il colore scelto: icona e colore si guardano
            // insieme, e sceglierli su due griglie separate senza vedere il
            // risultato costringerebbe a immaginarselo.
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
                                onClick = { icona = chiave }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            disegno,
                            // La chiave salvata nel database ("bicchiere") e'
                            // tecnica e non tradotta: il nome da leggere ad alta
                            // voce sta in strings.xml, tramite NOMI_ICONE.
                            // Senza, il selettore sarebbe diciotto pulsanti muti
                            // e indistinguibili.
                            contentDescription = NOMI_ICONE[chiave]?.let {
                                stringResource(it)
                            },
                            tint = if (scelta) tinta else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(
                stringResource(R.string.campo_colore),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            // stringResource e' @Composable: non si puo' chiamare dentro il
            // blocco semantics{}, che e' una normale lambda. I due testi vanno
            // letti adesso e tenuti da parte.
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
                                onClick = { colore = argb }
                            )
                            // Un cerchio colorato non ha nulla da leggere: senza
                            // questa etichetta chi non vede avrebbe diciotto
                            // pulsanti identici e muti. Il colore in se' non e'
                            // dicibile, ma almeno si sa quale e' quello scelto.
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
                                // dall'utente, che puo' essere chiaro o scuro:
                                // il bianco fisso sparirebbe sul giallo.
                                tint = contrastoSu(mostrato),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // L'ultima casella non e' un colore: apre i cursori. Sta in
                // fondo alla fila e non altrove perche' e' la continuazione
                // naturale della scelta, non un'altra funzione.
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
                CursoriColore(
                    colore = colore,
                    scuro = scuro,
                    onColore = { colore = it }
                )
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = { onSalva(nome, icona, colore, verso) },
                enabled = puoSalvare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.azione_salva))
            }

            // L'eliminazione compare solo su una categoria che esiste gia'.
            if (voce != null) {
                Spacer(Modifier.height(8.dp))

                if (voce.eliminabile) {
                    OutlinedButton(
                        onClick = onElimina,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            stringResource(R.string.azione_elimina_categoria),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                } else {
                    // Niente pulsante spento e basta: un pulsante grigio non
                    // dice perche' e' grigio. Qui il motivo e' scritto, con il
                    // numero esatto, perche' e' l'unica informazione che
                    // permette all'utente di sbloccarsi.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(14.dp)
                    ) {
                        Text(
                            pluralStringResource(
                                R.plurals.categoria_non_eliminabile,
                                voce.operazioni,
                                voce.operazioni
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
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
            // Non si scende sotto un minimo: a intensita' zero tutte le
            // categorie diventerebbero dello stesso grigio, e sull'anello non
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
 * Come si chiama ogni verso a schermo.
 *
 * `when` e non una mappa, per la stessa ragione di `etichettaDi` in
 * ImpostazioniScreen: aggiungendo un valore a Verso, una mappa lo ignorerebbe in
 * silenzio e il pulsante uscirebbe senza scritta, mentre questo non compila
 * finche' non gli si da' un'etichetta.
 */
internal fun etichettaVerso(verso: Verso): Int = when (verso) {
    Verso.USCITA -> R.string.verso_uscite
    Verso.ENTRATA -> R.string.verso_entrate
    Verso.ENTRAMBI -> R.string.verso_entrambi
}

/**
 * Bianco o nero, quello che si legge sopra il colore dato.
 *
 * La soglia sulla luminanza e' la stessa regola usata da `sfondoScuro()`.
 * Serve perche' il segno di spunta sta sopra un colore scelto dall'utente: un
 * bianco fisso sparirebbe sul giallo, un nero fisso sul viola scuro.
 */
private fun contrastoSu(colore: Color): Color =
    if (colore.luminance() < 0.5f) Color.White else Color.Black
