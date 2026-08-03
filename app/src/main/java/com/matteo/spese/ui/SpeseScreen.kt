package com.matteo.spese.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.formattaEuro
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoGiorno = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALY)

/**
 * Quanto resta a schermo il messaggio di eliminazione, in millisecondi.
 *
 * Lo chiudiamo noi invece di affidarci a SnackbarDuration.Short. Material 3
 * calcola la durata passando da AccessibilityManager, che puo' allungarla, e su
 * questo emulatore il messaggio non spariva piu': misurato, restava a schermo
 * oltre trenta secondi senza timeout di accessibilita' impostati.
 *
 * Quattro secondi sono il valore che Material userebbe di suo: il tempo di
 * accorgersi dell'eliminazione e ripensarci, senza restare fra i piedi.
 */
private const val DURATA_MESSAGGIO = 4_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeseScreen(
    onImpostazioni: () -> Unit,
    vm: SpeseViewModel = viewModel(factory = SpeseViewModel.Factory)
) {

    // collectAsStateWithLifecycle (e non collectAsState) sospende la raccolta
    // quando l'app va in background: niente lavoro inutile a schermo spento.
    val stato by vm.stato.collectAsStateWithLifecycle()

    // Quale form e' aperto: null = nessuno. Il tipo dice il verso del movimento,
    // la categoria serve quando il form lo apre un'icona del grafico.
    var formTipo by rememberSaveable { mutableStateOf<Tipo?>(null) }
    var formCategoriaId by rememberSaveable { mutableStateOf<Long?>(null) }

    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // stringResource e' una funzione @Composable: si puo' chiamare solo mentre
    // Compose sta disegnando, non dentro una coroutine o una callback. I testi
    // dello snackbar servono piu' tardi, dentro scope.launch, quindi vanno
    // letti adesso e tenuti da parte.
    val messaggioEliminato = stringResource(R.string.operazione_eliminata)
    val etichettaAnnulla = stringResource(R.string.azione_annulla)

    val chiudiForm = {
        formTipo = null
        formCategoriaId = null
    }

    // Apre il form di uscita gia' impostato su una categoria. Lo usano sia le
    // icone del grafico sia quelle della riga delle categorie inutilizzate.
    val apriUscitaIn: (Categoria) -> Unit = { categoria ->
        formCategoriaId = categoria.id
        formTipo = Tipo.USCITA
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.titolo_spese), fontWeight = FontWeight.SemiBold)
                },
                actions = {
                    IconButton(onClick = onImpostazioni) {
                        Icon(
                            Icons.Default.Settings,
                            // Un'icona da sola e' muta per chi usa un lettore di
                            // schermo: senza questa descrizione il pulsante
                            // verrebbe annunciato come "pulsante" e basta.
                            contentDescription = stringResource(R.string.titolo_impostazioni)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            PulsantiMovimento(
                onEntrata = { formTipo = Tipo.ENTRATA },
                onUscita = { formTipo = Tipo.USCITA }
            )
        },
        floatingActionButtonPosition = FabPosition.Center,
        snackbarHost = { SnackbarHost(snackbarHost) }
    ) { padding ->

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                // spazio extra in fondo, altrimenti i pulsanti coprono l'ultima riga
                bottom = padding.calculateBottomPadding() + 120.dp,
                start = 16.dp,
                end = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            // Il grafico c'e' sempre, anche a mese vuoto: le sue icone sono il
            // modo principale per registrare una spesa, quindi nasconderle
            // quando non c'e' ancora nulla renderebbe la schermata inutilizzabile
            // proprio nel momento in cui serve di piu'.
            item(key = "grafico") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    GraficoCategorie(
                        uscite = stato.usciteInOrdine,
                        totaleUsciteCentesimi = stato.totaleUsciteMese,
                        saldoCentesimi = stato.saldoCentesimi,
                        onCategoria = apriUscitaIn
                    )
                }
            }

            if (stato.categorieSenzaUscite.isNotEmpty()) {
                item(key = "senza-uscite") {
                    CategorieSenzaSpese(stato.categorieSenzaUscite, apriUscitaIn)
                }
            }

            if (stato.giorni.isEmpty()) {
                item(key = "vuoto") { MessaggioVuoto() }
            } else {
                if (stato.usciteDelMese.isNotEmpty()) {
                    item(key = "legenda") {
                        LegendaUscite(stato.usciteDelMese, stato.totaleUsciteMese)
                    }
                }

                stato.giorni.forEach { gruppo ->
                    item(key = "header-${gruppo.giorno}") {
                        IntestazioneGiorno(gruppo.giorno, gruppo.nettoCentesimi, stato.oggi)
                    }

                    // La 'key' e' importante: dice a Compose quale riga e' quale.
                    // Senza, cancellando un elemento le animazioni impazziscono.
                    items(gruppo.voci, key = { it.movimento.id }) { voce ->
                        RigaMovimento(
                            voce = voce,
                            onElimina = {
                                vm.elimina(voce.movimento)
                                scope.launch {
                                    // Chiude lo snackbar eventualmente ancora a
                                    // schermo prima di aprire il proprio.
                                    //
                                    // showSnackbar si mette in coda: se cancelli
                                    // due righe di fila, il secondo messaggio
                                    // aspetta che il primo finisca, e nel
                                    // frattempo l'"Annulla" che vedi appartiene
                                    // ancora alla riga di prima.
                                    snackbarHost.currentSnackbarData?.dismiss()

                                    // Chiude il messaggio da solo dopo qualche
                                    // secondo (vedi DURATA_MESSAGGIO).
                                    // Il timer viene annullato appena
                                    // showSnackbar ritorna, cosi' se nel
                                    // frattempo e' comparso un messaggio piu'
                                    // recente non chiudiamo quello sbagliato.
                                    val timer = launch {
                                        delay(DURATA_MESSAGGIO)
                                        snackbarHost.currentSnackbarData?.dismiss()
                                    }

                                    val esito = snackbarHost.showSnackbar(
                                        message = messaggioEliminato,
                                        actionLabel = etichettaAnnulla,
                                        duration = SnackbarDuration.Short
                                    )
                                    timer.cancel()

                                    if (esito == SnackbarResult.ActionPerformed) {
                                        // ripristina, non registra: rimette la
                                        // stessa riga con lo stesso id.
                                        vm.ripristina(voce.movimento)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    formTipo?.let { tipo ->
        NuovoMovimentoSheet(
            tipo = tipo,
            categorie = stato.categorie,
            categoriaIniziale = formCategoriaId,
            onChiudi = chiudiForm,
            onSalva = { centesimi, categoriaId, nota, data ->
                vm.registra(centesimi, tipo, categoriaId, nota, data)
                chiudiForm()
            }
        )
    }
}

/**
 * I due pulsanti al centro in basso: soldi che entrano, soldi che escono.
 * Sono l'azione principale dell'app, per questo stanno dove il pollice arriva.
 */
@Composable
private fun PulsantiMovimento(onEntrata: () -> Unit, onUscita: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ExtendedFloatingActionButton(
            onClick = onUscita,
            icon = { Icon(Icons.Default.Remove, contentDescription = null) },
            text = { Text(stringResource(R.string.azione_addebito)) },
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
        ExtendedFloatingActionButton(
            onClick = onEntrata,
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.azione_accredito)) }
        )
    }
}

/**
 * Le categorie in cui questo mese non e' ancora uscito niente.
 *
 * Sul cerchio non possono starci: le fette riempiono i 360 gradi con le sole
 * spese vere, ed e' cio' che lo tiene interamente colorato. Ma devono restare
 * raggiungibili in un tocco, altrimenti a inizio mese, quando il grafico e'
 * vuoto, non ci sarebbe nessuna scorciatoia per registrare.
 */
@Composable
private fun CategorieSenzaSpese(
    categorie: List<Categoria>,
    onCategoria: (Categoria) -> Unit
) {
    val scuro = sfondoScuro()

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.non_usate_questo_mese),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            categorie.forEach { categoria ->
                IconaCategoria(
                    categoria = categoria,
                    colore = categoria.coloreSu(scuro),
                    onClick = { onCategoria(categoria) },
                    lato = 40.dp
                )
            }
        }
    }
}

/**
 * I numeri che l'anello non puo' dire: quanto e' costata ogni categoria.
 * Niente barre proporzionali, quelle ormai le fa il grafico.
 */
@Composable
private fun LegendaUscite(uscite: List<TotaleCategoria>, totaleCentesimi: Long) {
    val scuro = sfondoScuro()

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(vertical = 10.dp)) {

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.addebiti_del_mese),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    totaleCentesimi.formattaEuro(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))

            uscite.forEach { voce ->
                val colore = voce.categoria.coloreSu(scuro)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        iconaDi(voce.categoria.icona),
                        contentDescription = null,
                        tint = colore,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        voce.categoria.nome,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        voce.totaleCentesimi.formattaEuro(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun IntestazioneGiorno(giorno: LocalDate, netto: Long, oggi: LocalDate) {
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
            netto.formattaEuro(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RigaMovimento(voce: VoceMovimento, onElimina: () -> Unit) {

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

    val entrata = voce.movimento.tipo == Tipo.ENTRATA
    val colore = voce.categoria?.coloreSu(sfondoScuro())
        ?: MaterialTheme.colorScheme.onSurfaceVariant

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
                        .size(36.dp)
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
                    if (voce.movimento.nota.isNotBlank()) {
                        Text(
                            voce.movimento.nota,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    stringResource(
                        if (entrata) R.string.importo_accredito else R.string.importo_addebito,
                        voce.movimento.importoCentesimi.formattaEuro()
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entrata) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

@Composable
private fun MessaggioVuoto() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.vuoto_titolo),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.vuoto_messaggio),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
