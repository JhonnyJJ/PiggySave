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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R

/**
 * L'elenco delle categorie, con quante operazioni usano ognuna.
 *
 * Il conteggio e' in chiaro su ogni riga e non solo dentro il form: e' la
 * risposta alla domanda "perche' si archivia invece di cancellarsi?", ed e'
 * meglio darla prima che l'utente se la ponga.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorieScreen(
    onIndietro: () -> Unit,
    vm: CategorieViewModel = viewModel(factory = CategorieViewModel.Factory)
) {
    val stato by vm.stato.collectAsStateWithLifecycle()

    // Quale form e' aperto: null = nessuno. Dentro, l'id della categoria da
    // modificare, oppure NUOVA per crearne una.
    var inModifica by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.titolo_categorie),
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
                onClick = { inModifica = NUOVA },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.azione_nuova_categoria)) }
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
            items(stato.voci, key = { it.categoria.id }) { voce ->
                RigaCategoria(voce = voce, onClick = { inModifica = voce.categoria.id })
            }
        }
    }

    inModifica?.let { id ->
        // La voce viene ripescata dallo stato a ogni ricomposizione invece di
        // essere copiata all'apertura: cosi' dopo un salvataggio il form mostra
        // subito il valore vero uscito dal database, non quello che credevamo
        // di aver scritto.
        val voce = stato.voci.firstOrNull { it.categoria.id == id }

        ModificaCategoriaSheet(
            voce = voce,
            altre = stato.voci,
            onChiudi = { inModifica = null },
            onSalva = { nome, icona, colore, verso ->
                if (voce == null) {
                    vm.crea(nome, icona, colore, verso)
                } else {
                    vm.aggiorna(
                        voce.categoria.copy(
                            nome = nome,
                            icona = icona,
                            coloreArgb = colore,
                            verso = verso
                        )
                    )
                }
                inModifica = null
            },
            onArchivia = { archiviata ->
                voce?.let { vm.archivia(it.categoria, archiviata) }
                inModifica = null
            },
            onElimina = {
                voce?.let { vm.elimina(it.categoria) }
                inModifica = null
            }
        )
    }
}

/**
 * L'id fasullo che significa "sto creando, non modificando".
 *
 * Un id vero non e' mai 0: Room li assegna a partire da 1. Serve un valore
 * perche' la variabile e' `rememberSaveable`, che sa mettere via un Long ma non
 * un tipo inventato da noi.
 */
private const val NUOVA = 0L

@Composable
private fun RigaCategoria(voce: VoceCategoria, onClick: () -> Unit) {
    val colore = voce.categoria.coloreSu(sfondoScuro())

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            // Attenuata come un conto archiviato: resta in elenco per poterla
            // riattivare, ma non e' piu' una di quelle in uso.
            .alpha(if (voce.categoria.archiviata) 0.6f else 1f),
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
                    iconaDi(voce.categoria.icona),
                    contentDescription = null,
                    tint = colore,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    voce.categoria.nome,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(2.dp))
                val sottotitolo = stringResource(
                    R.string.categoria_sottotitolo,
                    stringResource(etichettaVerso(voce.categoria.verso)),
                    pluralStringResource(
                        R.plurals.operazioni_nella_categoria,
                        voce.operazioni,
                        voce.operazioni
                    )
                )
                Text(
                    // Il verso accanto al conteggio, non su una riga sua: e'
                    // un aggettivo della categoria, non un secondo dato. Sta
                    // qui perche' senza, due categorie chiamate "Regali" — una
                    // per lato — sarebbero due righe identiche.
                    // pluralStringResource (sopra) e non un if: "1 operazione"
                    // contro "2 operazioni" e' una regola della lingua, e
                    // ogni lingua ha la sua.
                    if (voce.categoria.archiviata) {
                        stringResource(
                            R.string.categoria_sottotitolo,
                            stringResource(R.string.categoria_archiviata),
                            sottotitolo
                        )
                    } else {
                        sottotitolo
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
