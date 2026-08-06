package com.matteo.spese.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.TemaScelto
import com.matteo.spese.data.formattaEuro
import com.matteo.spese.data.parseImportoInCentesimi
import com.matteo.spese.data.perIlCampoImporto
import kotlin.math.abs

/**
 * Le impostazioni dell'app. Per ora c'e' solo il tema.
 *
 * Non ha un ViewModel suo: riceve il valore e la callback da chi la mostra.
 * Il tema serve gia' a MainActivity, che sta piu' in alto di questa schermata,
 * e farlo leggere anche qui significherebbe averne due copie che possono
 * disallinearsi.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImpostazioniScreen(
    tema: TemaScelto,
    onTema: (TemaScelto) -> Unit,
    // Come il tema: lo stesso valore serve anche a SpeseViewModel, che lo somma
    // al saldo. Arriva da fuori perche' letto in due posti diversi
    // divergerebbe, ed e' proprio un saldo a non poter dire due cose diverse.
    saldoIniziale: Long,
    onSaldoIniziale: (Long) -> Unit,
    // Arriva da fuori per lo stesso motivo del tema: lo stesso oggetto serve
    // anche alla schermata principale, che segnala con un pallino che c'e' una
    // versione nuova. Con due istanze i due posti direbbero cose diverse.
    aggiornamenti: AggiornamentiViewModel,
    onCategorie: () -> Unit,
    onRicorrenze: () -> Unit,
    onIndietro: () -> Unit
) {
    // Lo snackbar sta qui e non dentro SezioneDati: uno snackbar vuole uno
    // Scaffold sopra di se' per sapere dove mettersi e di quanto scansare quello
    // che c'e' sotto, e lo Scaffold di questa schermata e' questo.
    val snackbar = remember { SnackbarHostState() }

    // La finestra del saldo iniziale, aperta o no. rememberSaveable: ruotando
    // il telefono con la finestra aperta deve restare aperta.
    var saldoDaModificare by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.titolo_impostazioni),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onIndietro) {
                        Icon(
                            // AutoMirrored: in arabo o in ebraico la freccia
                            // "indietro" punta a destra, e il sistema la gira
                            // da solo solo se si usa questa versione.
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.azione_indietro)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Text(
                stringResource(R.string.impostazioni_aspetto),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
            )

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                // selectableGroup dice al lettore di schermo che le righe qui
                // dentro sono alternative fra loro ("1 di 3"), non tre pulsanti
                // scollegati. Senza, l'annuncio non direbbe quante scelte ci sono.
                Column(Modifier.selectableGroup()) {
                    TemaScelto.entries.forEach { scelta ->
                        RigaTema(
                            etichetta = etichettaDi(scelta),
                            selezionata = scelta == tema,
                            onSeleziona = { onTema(scelta) }
                        )
                    }
                }
            }

            Text(
                stringResource(R.string.impostazioni_tema_spiegazione),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp, bottom = 24.dp)
            )

            Text(
                stringResource(R.string.impostazioni_dati),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column {
                    VoceImpostazioni(
                        icona = Icons.Default.AccountBalanceWallet,
                        titolo = stringResource(R.string.impostazioni_saldo_iniziale),
                        // Il valore attuale sta nel sottotitolo invece di una
                        // frase fissa: e' l'unica di queste voci ad avere un
                        // valore, e leggerlo senza aprire niente e' meta' del
                        // motivo per cui si tocca la riga.
                        sottotitolo = stringResource(
                            R.string.impostazioni_saldo_iniziale_sotto,
                            saldoIniziale.formattaEuro()
                        ),
                        onClick = { saldoDaModificare = true }
                    )
                    HorizontalDivider()
                    VoceImpostazioni(
                        icona = Icons.Default.Category,
                        titolo = stringResource(R.string.impostazioni_categorie),
                        sottotitolo = stringResource(R.string.impostazioni_categorie_sotto),
                        onClick = onCategorie
                    )
                    HorizontalDivider()
                    VoceImpostazioni(
                        icona = Icons.Default.Autorenew,
                        titolo = stringResource(R.string.impostazioni_ricorrenze),
                        sottotitolo = stringResource(R.string.impostazioni_ricorrenze_sotto),
                        onClick = onRicorrenze
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // Esportazione e backup in una scheda a parte, non insieme a
            // categorie e ricorrenze: quelle si aprono, queste fanno qualcosa.
            SezioneDati(snackbar = snackbar)

            Spacer(Modifier.height(24.dp))

            // In fondo, e non in cima: e' la cosa che si cerca piu' di rado, e
            // l'unica che porta dentro qualcosa dalla rete.
            SezioneAggiornamenti(vm = aggiornamenti, snackbar = snackbar)

            Spacer(Modifier.height(16.dp))
        }
    }

    if (saldoDaModificare) {
        SaldoInizialeDialog(
            saldoAttuale = saldoIniziale,
            onConferma = { centesimi ->
                saldoDaModificare = false
                onSaldoIniziale(centesimi)
            },
            onChiudi = { saldoDaModificare = false }
        )
    }
}

/**
 * Il saldo iniziale, con il segno scelto invece che digitato.
 *
 * **Perche' due pulsanti e non un meno da scrivere:** `KeyboardType.Decimal`
 * chiede al sistema il tastierino numerico, ma *quali tasti ci siano* lo decide
 * la tastiera installata, non noi. Gboard sull'emulatore il meno lo mostra;
 * un'altra tastiera, o la stessa in un'altra lingua, puo' non mostrarlo, e li'
 * il saldo negativo diventerebbe un valore che il campo accetta e l'utente non
 * ha modo di digitare.
 *
 * Il segno separato ha anche il vantaggio di dirsi a parole: "in rosso" si
 * capisce senza sapere che davanti a un numero il meno vuol dire debito.
 */
@Composable
private fun SaldoInizialeDialog(
    saldoAttuale: Long,
    onConferma: (Long) -> Unit,
    onChiudi: () -> Unit
) {
    // Il campo porta sempre un numero senza segno: il meno vive nel booleano
    // qui sotto. abs() e non il valore com'e', o riaprendo la finestra con un
    // saldo negativo il campo direbbe "-100" e il pulsante "in rosso" pure, e
    // confermando si otterrebbe cento euro in positivo.
    var testo by rememberSaveable {
        mutableStateOf(abs(saldoAttuale).perIlCampoImporto())
    }
    var inRosso by rememberSaveable { mutableStateOf(saldoAttuale < 0) }

    val centesimi = parseImportoInCentesimi(testo)
    // Regola 15: un campo vuoto non e' un campo sbagliato. Spegne il pulsante e
    // non dice niente; solo un valore scritto davvero e illeggibile va in rosso.
    val illeggibile = testo.isNotBlank() && centesimi == null

    AlertDialog(
        onDismissRequest = onChiudi,
        title = { Text(stringResource(R.string.saldo_iniziale_titolo)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.saldo_iniziale_spiegazione),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))

                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !inRosso,
                        onClick = { inRosso = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(stringResource(R.string.saldo_in_positivo))
                    }
                    SegmentedButton(
                        selected = inRosso,
                        onClick = { inRosso = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(stringResource(R.string.saldo_in_rosso))
                    }
                }

                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = testo,
                    onValueChange = { testo = it },
                    label = { Text(stringResource(R.string.campo_importo)) },
                    suffix = { Text(stringResource(R.string.simbolo_euro)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = illeggibile,
                    supportingText = {
                        if (illeggibile) Text(stringResource(R.string.importo_non_valido))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = centesimi != null,
                onClick = {
                    if (centesimi != null) onConferma(if (inRosso) -centesimi else centesimi)
                }
            ) {
                Text(stringResource(R.string.azione_salva))
            }
        },
        dismissButton = {
            TextButton(onClick = onChiudi) {
                Text(stringResource(R.string.azione_annulla))
            }
        }
    )
}

/**
 * Una riga di una scheda delle impostazioni: icona, titolo, riga di spiegazione.
 *
 * `abilitata` serve alle voci che fanno qualcosa invece di aprire una schermata:
 * mentre un import e' in corso non ha senso poterne far partire un altro, e il
 * grigio lo dice prima che il dito arrivi.
 */
@Composable
internal fun VoceImpostazioni(
    icona: ImageVector,
    titolo: String,
    sottotitolo: String,
    onClick: () -> Unit,
    abilitata: Boolean = true
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = abilitata, onClick = onClick)
            .alpha(if (abilitata) 1f else 0.4f)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icona,
            // Il titolo accanto dice gia' tutto: ripeterlo qui farebbe
            // annunciare la voce due volte a un lettore di schermo.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(Modifier.padding(start = 16.dp)) {
            Text(titolo, style = MaterialTheme.typography.bodyLarge)
            Text(
                sottotitolo,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RigaTema(
    etichetta: String,
    selezionata: Boolean,
    onSeleziona: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Il tocco vale su tutta la riga, non solo sul pallino: un bersaglio
            // da 20dp e' scomodo da centrare col pollice. Role.RadioButton fa
            // annunciare la riga come "scelta", non come "pulsante".
            .selectable(
                selected = selezionata,
                onClick = onSeleziona,
                role = Role.RadioButton
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // onClick = null: il click lo gestisce gia' la riga qui sopra. Se lo
        // gestisse anche il pallino, il lettore di schermo troverebbe due
        // bersagli sovrapposti per la stessa azione.
        RadioButton(selected = selezionata, onClick = null)
        Text(
            etichetta,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}

/**
 * Il nome da mostrare per ogni tema.
 *
 * E' un `when` e non una mappa apposta: se un giorno si aggiungesse un valore a
 * TemaScelto, la mappa lo ignorerebbe in silenzio e la riga comparirebbe vuota,
 * mentre questo `when` non compila finche' non gli si da' un'etichetta.
 */
@Composable
private fun etichettaDi(tema: TemaScelto): String = stringResource(
    when (tema) {
        TemaScelto.SISTEMA -> R.string.tema_sistema
        TemaScelto.CHIARO -> R.string.tema_chiaro
        TemaScelto.SCURO -> R.string.tema_scuro
    }
)
