package com.matteo.spese.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.Spesa
import com.matteo.spese.data.formattaEuro
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoGiorno = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALY)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeseScreen(vm: SpeseViewModel = viewModel(factory = SpeseViewModel.Factory)) {

    // collectAsStateWithLifecycle (e non collectAsState) sospende la raccolta
    // quando l'app va in background: niente lavoro inutile a schermo spento.
    val stato by vm.stato.collectAsStateWithLifecycle()

    var formAperto by rememberSaveable { mutableStateOf(false) }
    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // stringResource e' una funzione @Composable: si puo' chiamare solo mentre
    // Compose sta disegnando, non dentro una coroutine o una callback. I testi
    // dello snackbar servono piu' tardi, dentro scope.launch, quindi vanno
    // letti adesso e tenuti da parte.
    val messaggioEliminata = stringResource(R.string.spesa_eliminata)
    val etichettaAnnulla = stringResource(R.string.azione_annulla)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.titolo_spese), fontWeight = FontWeight.SemiBold)
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { formAperto = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.azione_aggiungi)) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHost) }
    ) { padding ->

        if (stato.giorni.isEmpty()) {
            StatoVuoto(Modifier.padding(padding))
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                // spazio extra in fondo, altrimenti il FAB copre l'ultima riga
                bottom = padding.calculateBottomPadding() + 96.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { RiepilogoMese(stato) }

            stato.giorni.forEach { gruppo ->
                item(key = "header-${gruppo.giorno}") {
                    IntestazioneGiorno(gruppo.giorno, gruppo.totaleCentesimi, stato.oggi)
                }

                // La 'key' e' importante: dice a Compose quale riga e' quale.
                // Senza, cancellando un elemento le animazioni impazziscono.
                items(gruppo.spese, key = { it.id }) { spesa ->
                    RigaSpesa(
                        spesa = spesa,
                        onElimina = {
                            vm.elimina(spesa)
                            scope.launch {
                                // Chiude lo snackbar eventualmente ancora a
                                // schermo prima di aprire il proprio.
                                //
                                // showSnackbar si mette in coda: se cancelli due
                                // righe di fila, il secondo messaggio aspetta che
                                // il primo finisca, e nel frattempo l'"Annulla"
                                // che vedi appartiene ancora alla riga di prima.
                                // Premendolo ti tornerebbe indietro la spesa
                                // sbagliata. Cosi' invece l'ultimo messaggio
                                // sostituisce il precedente, che e' quello che
                                // l'utente si aspetta.
                                snackbarHost.currentSnackbarData?.dismiss()

                                val esito = snackbarHost.showSnackbar(
                                    message = messaggioEliminata,
                                    actionLabel = etichettaAnnulla
                                )
                                if (esito == SnackbarResult.ActionPerformed) {
                                    // ripristina, non aggiungi: rimette la
                                    // stessa riga con lo stesso id.
                                    vm.ripristina(spesa)
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (formAperto) {
        AggiungiSpesaSheet(
            onChiudi = { formAperto = false },
            onSalva = { centesimi, categoria, nota, data ->
                vm.aggiungi(centesimi, categoria, nota, data)
                formAperto = false
            }
        )
    }
}

@Composable
private fun RiepilogoMese(stato: StatoSpese) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                stringResource(R.string.totale_del_mese),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                stato.totaleMeseCentesimi.formattaEuro(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            if (stato.totaliPerCategoria.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))

                val massimo = stato.totaliPerCategoria.first().second.coerceAtLeast(1)
                stato.totaliPerCategoria.forEach { (categoria, totale) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 3.dp)
                    ) {
                        Text(
                            stringResource(categoria.etichetta),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.width(80.dp)
                        )
                        // Barra proporzionale: larghezza = quota sul massimo.
                        Box(
                            Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.08f))
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(totale.toFloat() / massimo.toFloat())
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(categoria.colore)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            totale.formattaEuro(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntestazioneGiorno(giorno: LocalDate, totale: Long, oggi: LocalDate) {
    // 'oggi' arriva dallo stato invece di essere letto qui con LocalDate.now().
    // Cosi' a mezzanotte le etichette si aggiornano da sole, ed e' possibile
    // provare questa funzione fingendo che sia un giorno qualsiasi.
    val etichetta = when (giorno) {
        oggi -> stringResource(R.string.giorno_oggi)
        oggi.minusDays(1) -> stringResource(R.string.giorno_ieri)
        else -> giorno.format(formatoGiorno).replaceFirstChar { it.uppercase() }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            etichetta,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            totale.formattaEuro(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RigaSpesa(spesa: Spesa, onElimina: () -> Unit) {

    val statoSwipe = rememberSwipeToDismissBoxState()

    // L'eliminazione va fatta qui, non dentro confirmValueChange.
    // Quella funzione serve a Compose per chiedere "accetto questo swipe?"
    // mentre il dito e' ancora sullo schermo, e puo' essere invocata piu' volte
    // durante il gesto: e' il posto sbagliato per un'azione che cancella dati.
    // LaunchedEffect invece parte una volta sola, quando currentValue cambia
    // davvero, cioe' a gesto concluso e animazione finita.
    LaunchedEffect(statoSwipe.currentValue) {
        if (statoSwipe.currentValue == SwipeToDismissBoxValue.EndToStart) {
            onElimina()
        }
    }

    SwipeToDismissBox(
        state = statoSwipe,
        enableDismissFromStartToEnd = false,   // si cancella solo trascinando a sinistra
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.azione_elimina),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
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
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(spesa.categoria.colore)
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(spesa.categoria.etichetta),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    if (spesa.nota.isNotBlank()) {
                        Text(
                            spesa.nota,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    spesa.importoCentesimi.formattaEuro(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun StatoVuoto(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.vuoto_titolo),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.vuoto_messaggio),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
