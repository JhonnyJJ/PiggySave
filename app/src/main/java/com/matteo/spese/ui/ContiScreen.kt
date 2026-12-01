package com.matteo.spese.ui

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.formattaEuro

/**
 * L'elenco dei conti, con il saldo di ciascuno e in cima quello di tutti.
 *
 * Il totale sta in cima e non in fondo: e' la domanda con cui si apre questa
 * schermata ("quanto ho, in tutto?"), e i conti sotto sono la sua risposta
 * divisa in pezzi. E' lo stesso numero del saldo della schermata principale,
 * calcolato qui per conto e sommato.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContiScreen(
    onIndietro: () -> Unit,
    vm: ContiViewModel = viewModel(factory = ContiViewModel.Factory)
) {
    val stato by vm.stato.collectAsStateWithLifecycle()

    // null = nessun form aperto, NUOVO = si sta creando, altrimenti l'id.
    var inModifica by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.titolo_conti), fontWeight = FontWeight.SemiBold)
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
                onClick = { inModifica = NUOVO },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.azione_nuovo_conto)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                // spazio in fondo, altrimenti il pulsante copre l'ultima riga
                bottom = padding.calculateBottomPadding() + 96.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = CHIAVE_TOTALE) {
                RigaTotale(stato.totaleCentesimi)
            }
            items(stato.voci, key = { it.conto.id }) { voce ->
                RigaConto(voce = voce, onClick = { inModifica = voce.conto.id })
            }
        }
    }

    inModifica?.let { id ->
        // Ripescata dallo stato a ogni giro invece che copiata all'apertura,
        // come per le categorie: il form mostra sempre il conto com'e' nel
        // database, non come credevamo di averlo lasciato.
        val voce = stato.voci.firstOrNull { it.conto.id == id }

        ModificaContoSheet(
            voce = voce,
            altre = stato.voci,
            colorePerNuovo = stato.colorePerNuovo,
            onChiudi = { inModifica = null },
            onSalva = { nome, icona, colore, saldoIniziale ->
                if (voce == null) {
                    vm.crea(nome, icona, colore, saldoIniziale)
                } else {
                    vm.aggiorna(
                        voce.conto.copy(
                            nome = nome,
                            icona = icona,
                            coloreArgb = colore,
                            saldoInizialeCentesimi = saldoIniziale
                        )
                    )
                }
                inModifica = null
            },
            onArchivia = { archiviato ->
                voce?.let { vm.archivia(it.conto, archiviato) }
                inModifica = null
            },
            onElimina = {
                voce?.let { vm.elimina(it.conto) }
                inModifica = null
            },
            // Il form resta aperto: vedi SistemaSaldo.
            onSistemaSaldo = { saldoVero -> voce?.let { vm.sistemaSaldo(it.conto.id, saldoVero) } }
        )
    }
}

/** Vedi NUOVA in CategorieScreen: un id vero non e' mai 0. */
private const val NUOVO = 0L

/**
 * La chiave della riga del totale. Negativa perche' non possa mai coincidere
 * con l'id di un conto: due righe con la stessa chiave fanno cadere LazyColumn.
 */
private const val CHIAVE_TOTALE = -1L

@Composable
private fun RigaTotale(totaleCentesimi: Long) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        // Il colore "primario" del tema la stacca dai conti: e' la somma, non
        // uno di loro.
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.conti_totale),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                totaleCentesimi.formattaEuro(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun RigaConto(voce: VoceConto, onClick: () -> Unit) {
    val colore = Color(voce.conto.coloreArgb).adattaA(sfondoScuro())

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Un conto archiviato resta in elenco, perche' i suoi soldi restano
            // nel totale; attenuato, perche' non e' piu' uno di quelli in uso.
            .alpha(if (voce.conto.archiviato) 0.6f else 1f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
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
                    iconaDi(voce.conto.icona),
                    contentDescription = null,
                    tint = colore,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    voce.conto.nome,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                val operazioni = pluralStringResource(
                    R.plurals.operazioni_nella_categoria,
                    voce.operazioni,
                    voce.operazioni
                )
                Text(
                    if (voce.conto.archiviato) {
                        stringResource(
                            R.string.conto_sottotitolo,
                            stringResource(R.string.conto_archiviato),
                            operazioni
                        )
                    } else {
                        operazioni
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                voce.saldoCentesimi.formattaEuro(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                // In rosso solo se sotto zero: il colore dice "attenzione", e
                // un conto in positivo non ha niente da segnalare.
                color = if (voce.saldoCentesimi < 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
