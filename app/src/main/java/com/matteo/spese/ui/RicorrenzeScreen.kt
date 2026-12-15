package com.matteo.spese.ui

import androidx.compose.runtime.remember
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.Frequenza
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.formattaEuro
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// Mese abbreviato: "3 set 2026" e non "3 settembre 2026". Nella riga c'e' anche
// la cadenza, e il nome per esteso mandava la data a capo su mezza parola.
private val formatoScadenza = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALY)

/**
 * Le operazioni che si ripetono da sole: affitto, stipendio, abbonamenti.
 *
 * Ogni riga dice la prossima scadenza, perche' e' l'unica informazione che
 * permette di capire se una regola sta per muovere dei soldi. Senza, l'utente
 * scoprirebbe l'addebito solo dopo, guardando il saldo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RicorrenzeScreen(
    onIndietro: () -> Unit,
    vm: RicorrenzeViewModel = viewModel(factory = RicorrenzeViewModel.Factory)
) {
    val stato by vm.stato.collectAsStateWithLifecycle()
    var formAperto by rememberSaveable { mutableStateOf(false) }
    // L'id e non la regola: cosi' il form ridisegna con i valori appena salvati
    // invece di tenere in mano una copia vecchia.
    var idInModifica by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.titolo_ricorrenze),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onIndietro) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.azione_indietro)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { formAperto = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.azione_nuova_ricorrenza)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (stato.voci.isEmpty()) {
                item(key = "vuoto") { RicorrenzeVuote() }
            } else {
                items(stato.voci, key = { it.ricorrenza.id }) { voce ->
                    RigaRicorrenza(
                        voce = voce,
                        onAttiva = { attiva -> vm.cambiaAttiva(voce.ricorrenza, attiva) },
                        onModifica = { idInModifica = voce.ricorrenza.id },
                        onElimina = { vm.elimina(voce.ricorrenza) }
                    )
                }
            }
        }
    }

    if (formAperto) {
        NuovaRicorrenzaSheet(
            categorie = stato.categorie,
            oggi = stato.oggi,
            conti = stato.contiAttivi,
            onChiudi = { formAperto = false },
            onSalva = { centesimi, tipo, categoriaId, nota, frequenza, scadenza, contoId ->
                vm.crea(centesimi, tipo, categoriaId, nota, frequenza, scadenza, contoId)
                formAperto = false
            }
        )
    }

    stato.voci.firstOrNull { it.ricorrenza.id == idInModifica }?.let { voce ->
        NuovaRicorrenzaSheet(
            // Piu' la sua, se e' stata archiviata: vedi categoriePerIlForm.
            categorie = remember(stato.categorie, voce.categoria) {
                categoriePerIlForm(stato.categorie, voce.categoria, Tipo.USCITA)
            },
            oggi = stato.oggi,
            esistente = voce.ricorrenza,
            // remember per la stessa ragione che nella schermata principale:
            // contiPerIlForm costruisce una lista (regola 3).
            conti = remember(stato.contiAttivi, voce.conto) {
                contiPerIlForm(stato.contiAttivi, voce.conto)
            },
            onChiudi = { idInModifica = null },
            onSalva = { centesimi, tipo, categoriaId, nota, frequenza, scadenza, contoId ->
                vm.modifica(
                    voce.ricorrenza, centesimi, tipo, categoriaId, nota, frequenza, scadenza,
                    contoId
                )
                idInModifica = null
            }
        )
    }
}

@Composable
private fun RigaRicorrenza(
    voce: VoceRicorrenza,
    onAttiva: (Boolean) -> Unit,
    onModifica: () -> Unit,
    onElimina: () -> Unit
) {
    val regola = voce.ricorrenza
    val entrata = regola.tipo == Tipo.ENTRATA
    val scuro = sfondoScuro()
    val colore = voce.categoria?.coloreSu(scuro)
        ?: MaterialTheme.colorScheme.onSurfaceVariant

    var confermaAperta by rememberSaveable(regola.id) { mutableStateOf(false) }

    // Si tocca la riga per correggerla, come per le operazioni nell'elenco.
    // Non un'icona a matita in piu': la riga ha gia' un interruttore e un
    // cestino, e un terzo comando in fila renderebbe ognuno piu' difficile da
    // prendere.
    Card(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onModifica),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colore.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (entrata) Icons.Default.Add else iconaDi(voce.categoria?.icona ?: ""),
                    contentDescription = null,
                    tint = colore,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    voce.categoria?.nome
                        ?: stringResource(
                            if (entrata) R.string.azione_accredito
                            else R.string.senza_categoria
                        ),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                // Cadenza e prossima scadenza su due righe e non su una sola:
                // insieme superano la larghezza rimasta e la data andava a capo
                // spezzata a meta'. Due frasi corte si leggono meglio di una
                // lunga che si rompe.
                Text(
                    stringResource(etichettaDi(regola.frequenza)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    // Su una regola spenta la scadenza non avanza: mostrarla
                    // prometterebbe una data che non arrivera'.
                    when {
                        regola.attiva -> stringResource(
                            R.string.ricorrenza_prossima,
                            voce.prossimoGiorno.format(formatoScadenza)
                        )
                        // Il motivo per cui l'interruttore non risponde, e
                        // cosa fare: un interruttore grigio e basta non lo
                        // direbbe.
                        voce.bloccataDaArchivio && voce.contoArchiviato -> stringResource(
                            R.string.ricorrenza_conto_archiviato,
                            voce.conto?.nome.orEmpty()
                        )
                        voce.bloccataDaArchivio -> stringResource(
                            R.string.ricorrenza_categoria_archiviata,
                            voce.categoria?.nome.orEmpty()
                        )
                        else -> stringResource(R.string.ricorrenza_sospesa)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (regola.nota.isNotBlank()) {
                    Text(
                        regola.nota,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Importo e interruttore incolonnati: affiancati toglievano
            // larghezza al testo a sinistra, e la data andava a capo.
            // Interruttore ed eliminazione restano invece separati: spegnere e'
            // reversibile, eliminare no.
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    stringResource(
                        if (entrata) R.string.importo_accredito
                        else R.string.importo_addebito,
                        regola.importoCentesimi.formattaEuro()
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entrata) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Switch(
                    checked = regola.attiva,
                    onCheckedChange = onAttiva,
                    enabled = !voce.bloccataDaArchivio
                )
            }
            IconButton(onClick = { confermaAperta = true }) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.azione_elimina),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (confermaAperta) {
        ConfermaEliminaRicorrenza(
            onConferma = {
                confermaAperta = false
                onElimina()
            },
            onAnnulla = { confermaAperta = false }
        )
    }
}

/**
 * La conferma prima di eliminare una regola.
 *
 * C'e' perche' eliminare non e' come spegnere: si perdono importo, categoria e
 * cadenza, e non c'e' un "Annulla" come per le operazioni. Il testo dice anche
 * cosa NON succede, cioe' che le operazioni gia' registrate restano: e' la
 * domanda che uno si fa prima di premere.
 */
@Composable
private fun ConfermaEliminaRicorrenza(onConferma: () -> Unit, onAnnulla: () -> Unit) {
    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(stringResource(R.string.elimina_ricorrenza_titolo)) },
        text = { Text(stringResource(R.string.elimina_ricorrenza_messaggio)) },
        confirmButton = {
            TextButton(onClick = onConferma) {
                Text(stringResource(R.string.azione_elimina))
            }
        },
        dismissButton = {
            TextButton(onClick = onAnnulla) {
                Text(stringResource(R.string.azione_annulla))
            }
        }
    )
}

@Composable
private fun RicorrenzeVuote() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.ricorrenze_vuote_titolo),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.ricorrenze_vuote_messaggio),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Il nome da mostrare per ogni cadenza. `when` e non mappa: vedi etichettaDi(tema). */
internal fun etichettaDi(frequenza: Frequenza): Int = when (frequenza) {
    Frequenza.SETTIMANALE -> R.string.frequenza_settimanale
    Frequenza.MENSILE -> R.string.frequenza_mensile
    Frequenza.ANNUALE -> R.string.frequenza_annuale
}
