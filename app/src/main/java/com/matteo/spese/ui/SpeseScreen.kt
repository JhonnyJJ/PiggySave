package com.matteo.spese.ui

import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Periodo
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.formattaEuro
import com.matteo.spese.data.giornoLocale
import com.matteo.spese.data.siModificaDalForm
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val formatoGiorno = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALY)

/**
 * La data nelle righe della tendina: "3 ago".
 *
 * Il mese abbreviato e senza anno perche' quelle righe stanno tutte dentro il
 * periodo mostrato, che ha gia' il suo nome scritto sopra il cerchio: ripetere
 * "2026" su ogni riga occuperebbe lo spazio della nota.
 */
private val formatoGiornoCorto = DateTimeFormatter.ofPattern("d MMM", Locale.ITALY)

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

/**
 * Quanto del pannello resta visibile da chiuso.
 *
 * Deve bastare alla maniglia piu' la riga del saldo, e quasi niente di piu':
 * ogni dp speso qui e' un dp tolto al cerchio, che e' esattamente cio' che il
 * pannello serviva a guadagnare.
 *
 * Il "quasi" e' voluto: sotto il saldo si intravede il bordo arrotondato della
 * prima scheda, e quel bordo dice "qui sotto c'e' altro". Piu' spazio di cosi'
 * farebbe spuntare anche la prima riga di testo tagliata a meta', che non si
 * legge come un invito ma come un difetto.
 *
 * Era 104.dp finche' la riga del saldo era di solo testo. Da quando ha a
 * sinistra il pulsante che cambia elenco, la riga e' alta quanto l'area
 * toccabile di quel pulsante (48dp, il minimo per essere presa col dito), e con
 * il vecchio valore il pulsante restava mezzo nascosto sotto il bordo — cioe'
 * proprio lo switch che deve essere raggiungibile senza aprire niente.
 */
private val ALTEZZA_LINGUETTA = 116.dp

/** L'altezza della TopAppBar di Material 3: serve per non farcisi coprire. */
private val ALTEZZA_BARRA = 64.dp

/**
 * L'altezza della maniglia che il pannello si disegna da solo.
 *
 * Va sottratta perche' non fa parte del contenuto che gli passiamo: il pannello
 * e' alto quanto la maniglia PIU' il nostro Column. Dimenticarsene lo faceva
 * salire di 48dp piu' del previsto, fin sopra la barra in alto.
 */
private val ALTEZZA_MANIGLIA = 48.dp

/**
 * Quanto bisogna trascinare per cambiare periodo.
 *
 * Abbastanza da non farlo per sbaglio sfiorando il cerchio mentre si tira su il
 * pannello, poco da non dover fare un gesto ampio. Conta la distanza totale del
 * gesto, non i passi durante il trascinamento: un colpo di pollice sposta di un
 * periodo, quanto lungo sia.
 */
private val SOGLIA_TRASCINAMENTO = 72.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeseScreen(
    onImpostazioni: () -> Unit,
    aggiornamentoDisponibile: Boolean = false,
    vm: SpeseViewModel = viewModel(factory = SpeseViewModel.Factory)
) {

    // collectAsStateWithLifecycle (e non collectAsState) sospende la raccolta
    // quando l'app va in background: niente lavoro inutile a schermo spento.
    val stato by vm.stato.collectAsStateWithLifecycle()

    // Letto qui e non dove serve: dentro un blocco `semantics` non si puo'
    // chiamare stringResource, che e' @Composable (regola 6).
    val avvisoAggiornamento = stringResource(R.string.aggiornamenti_disponibile_badge)

    // Quale form e' aperto: null = nessuno. Il tipo dice il verso del movimento,
    // la categoria serve quando il form lo apre un'icona del grafico.
    var formTipo by rememberSaveable { mutableStateOf<Tipo?>(null) }
    var formCategoriaId by rememberSaveable { mutableStateOf<Long?>(null) }

    // Gli id, e non le voci intere: dopo un salvataggio la voce vecchia sarebbe
    // una fotografia scaduta, mentre l'id ripesca sempre quella vera dallo stato.
    var idInModifica by rememberSaveable { mutableStateOf<Long?>(null) }
    var idInDettaglio by rememberSaveable { mutableStateOf<Long?>(null) }
    var selettorePeriodo by rememberSaveable { mutableStateOf(false) }

    // Come sono raggruppate le operazioni nel pannello. Parte per categoria
    // perche' e' la domanda che ci si fa aprendo l'app — "in cosa se ne vanno"
    // — mentre l'ordine di tempo serve dopo, per ritrovare una riga precisa.
    // E' una scelta di presentazione e sta qui, non nel ViewModel: non cambia
    // nessun dato, e a schermo chiuso non c'e' niente da ricordare.
    var perCategoria by rememberSaveable { mutableStateOf(true) }

    val voceCon: (Long?) -> VoceMovimento? = { id ->
        if (id == null) null
        else stato.giorni.firstNotNullOfOrNull { gruppo ->
            gruppo.voci.firstOrNull { it.movimento.id == id }
        }
    }

    val snackbarHost = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Il pannello parte chiuso: all'apertura si vuole vedere il cerchio, non un
    // elenco. Il saldo resta comunque leggibile perche' sta sulla linguetta.
    val statoPannello = rememberBottomSheetScaffoldState(
        bottomSheetState = rememberStandardBottomSheetState(
            initialValue = SheetValue.PartiallyExpanded
        )
    )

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
        // Un'archiviata non arriva qui (la sua icona non si tocca), ma se ci
        // arrivasse non va preselezionata: il form non la mostra fra le scelte.
        if (!categoria.archiviata) {
            formCategoriaId = categoria.id
            formTipo = Tipo.USCITA
        }
    }

    val eliminaConAnnulla: (VoceMovimento) -> Unit = { voce ->
        vm.elimina(voce.movimento)
        scope.launch {
            // Chiude lo snackbar eventualmente ancora a schermo prima di aprire
            // il proprio.
            //
            // showSnackbar si mette in coda: se cancelli due righe di fila, il
            // secondo messaggio aspetta che il primo finisca, e nel frattempo
            // l'"Annulla" che vedi appartiene ancora alla riga di prima.
            snackbarHost.currentSnackbarData?.dismiss()

            // Chiude il messaggio da solo dopo qualche secondo (vedi
            // DURATA_MESSAGGIO). Il timer viene annullato appena showSnackbar
            // ritorna, cosi' se nel frattempo e' comparso un messaggio piu'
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
                // ripristina, non registra: rimette la stessa riga con lo
                // stesso id.
                vm.ripristina(voce.movimento)
            }
        }
    }

    // Quanto puo' diventare alto il pannello.
    //
    // Senza un limite si prende tutta la finestra: la maniglia finisce sotto la
    // status bar (visto sull'emulatore, sembra rotto) e la barra in alto sparisce,
    // quindi da pannello aperto non si raggiungono piu' le impostazioni.
    // Lasciandogli tutto tranne la status bar e la barra in alto, il pannello si
    // ferma dove deve e quelle due restano sempre a disposizione.
    val insetInAlto = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    BoxWithConstraints {
    val altezzaPannello = maxHeight - insetInAlto - ALTEZZA_BARRA - ALTEZZA_MANIGLIA

    BottomSheetScaffold(
        scaffoldState = statoPannello,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    TitoloConti(stato = stato, onScelta = vm::scegliConto)
                },
                navigationIcon = {
                    // Il periodo si cambia da qui o dall'etichetta sopra il
                    // cerchio: due strade per la stessa cosa, una sempre nello
                    // stesso posto e una accanto ai numeri che governa.
                    IconButton(onClick = { selettorePeriodo = true }) {
                        Icon(
                            Icons.Default.DateRange,
                            contentDescription = stringResource(R.string.azione_cambia_periodo)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onImpostazioni) {
                        // Il pallino sta sull'icona e non altrove perche' e'
                        // esattamente la strada da fare: l'aggiornamento si
                        // scarica dalle impostazioni. Un avviso che segnala una
                        // cosa senza indicare dove si fa e' solo un fastidio.
                        BadgedBox(
                            badge = {
                                if (aggiornamentoDisponibile) {
                                    Badge(
                                        // Un pallino senza numero e' muto: per
                                        // chi usa un lettore di schermo va
                                        // detto a parole cosa segnala.
                                        modifier = Modifier.semantics {
                                            contentDescription = avvisoAggiornamento
                                        }
                                    )
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                // Un'icona da sola e' muta per chi usa un lettore di
                                // schermo: senza questa descrizione il pulsante
                                // verrebbe annunciato come "pulsante" e basta.
                                contentDescription = stringResource(R.string.titolo_impostazioni)
                            )
                        }
                    }
                }
            )
        },
        sheetPeekHeight = ALTEZZA_LINGUETTA,
        sheetContent = {
            PannelloNumeri(
                stato = stato,
                altezza = altezzaPannello,
                perCategoria = perCategoria,
                onCambiaVista = { perCategoria = !perCategoria },
                onElimina = eliminaConAnnulla,
                onModifica = { idInModifica = it.movimento.id },
                onDettaglio = { idInDettaglio = it.movimento.id }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHost) }
    ) { padding ->

        // Il contenuto sopra il pannello non scorre: e' fatto per starci tutto.
        // E' proprio questo che permette al cerchio di essere grande, invece di
        // essere il primo elemento di una lista lunga.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Lo spazio fra la barra in alto e i pulsanti e' sempre lo stesso, e
            // il cerchio ne occupa il centro: e' quello che lo tiene fermo. Come
            // si dividono quello spazio lo decide ZonaGrafico, qui sotto.
            ZonaGrafico(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                etichetta = {
                    // Dice cosa sono i numeri dentro l'anello, e li' sopra e'
                    // l'unico posto in cui non puo' essere frainteso. Senza,
                    // "450 €" non direbbe se e' di oggi o dell'anno.
                    EtichettaPeriodo(
                        periodo = stato.periodo,
                        scostamento = stato.scostamento,
                        riferimento = stato.riferimento,
                        oggi = stato.oggi
                    )
                },
                grafico = {
                    // Il grafico c'e' sempre, anche a periodo vuoto: le sue
                    // icone sono il modo principale per registrare una spesa,
                    // quindi nasconderle quando non c'e' ancora nulla renderebbe
                    // la schermata inutilizzabile proprio nel momento in cui
                    // serve di piu'.
                    CaroselloPeriodi(
                        stato = stato,
                        onCategoria = apriUscitaIn,
                        onSposta = vm::spostaPeriodo
                    )
                },
                riga = if (stato.categorieSenzaUscite.isEmpty()) null else {
                    {
                        // Il distacco dai pulsanti va messo qui sotto e non
                        // fra i due: appoggiandosi al fondo, la riga non ha
                        // piu' niente dopo di se' che la tenga lontana.
                        Box(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
                            CategorieSenzaSpese(stato.categorieSenzaUscite, apriUscitaIn)
                        }
                    }
                }
            )

            PulsantiMovimento(
                onEntrata = { formTipo = Tipo.ENTRATA },
                onUscita = { formTipo = Tipo.USCITA },
                // Con un conto solo non c'e' dove spostare i soldi.
                onTrasferimento = if (stato.piuConti) {
                    { formTipo = Tipo.TRASFERIMENTO }
                } else {
                    null
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
    }

    formTipo?.let { tipo ->
        NuovoMovimentoSheet(
            tipo = tipo,
            categoriePerUscita = stato.categoriePerUscita,
            categoriePerEntrata = stato.categoriePerEntrata,
            oggi = stato.oggi,
            categoriaIniziale = formCategoriaId,
            conti = stato.contiAttivi,
            contoIniziale = stato.contoProposto,
            onChiudi = chiudiForm,
            onSalva = { centesimi, tipoScelto, categoriaId, nota, data, contoId, destinazione ->
                vm.registra(centesimi, tipoScelto, categoriaId, nota, data, contoId, destinazione)
                chiudiForm()
            }
        )
    }

    voceCon(idInDettaglio)?.let { voce ->
        DettaglioMovimentoSheet(
            voce = voce,
            mostraConto = stato.piuConti,
            onChiudi = { idInDettaglio = null },
            onModifica = {
                // Prima si chiude il dettaglio, poi si apre la modifica: due
                // fogli aperti insieme si accavallerebbero.
                idInDettaglio = null
                idInModifica = voce.movimento.id
            },
            onElimina = {
                idInDettaglio = null
                eliminaConAnnulla(voce)
            }
        )
    }

    if (selettorePeriodo) {
        SelettorePeriodo(
            scelto = stato.periodo,
            onScelta = {
                vm.cambiaPeriodo(it)
                selettorePeriodo = false
            },
            onChiudi = { selettorePeriodo = false }
        )
    }

    // takeIf: per arrivare qui con una rettifica serve una strada che oggi non
    // c'e' (lo swipe e il pulsante sono spenti). Ma il form la scambierebbe
    // per un accredito, e salvando la trasformerebbe in uno: meglio che la
    // condizione stia anche qui, dove il danno si farebbe.
    voceCon(idInModifica)?.takeIf { it.movimento.siModificaDalForm() }?.let { voce ->
        NuovoMovimentoSheet(
            tipo = voce.movimento.tipo,
            // Piu' la sua, se e' stata archiviata dopo: vedi categoriePerIlForm.
            categoriePerUscita = remember(stato.categoriePerUscita, voce.categoria) {
                categoriePerIlForm(stato.categoriePerUscita, voce.categoria, Tipo.USCITA)
            },
            categoriePerEntrata = remember(stato.categoriePerEntrata, voce.categoria) {
                categoriePerIlForm(stato.categoriePerEntrata, voce.categoria, Tipo.ENTRATA)
            },
            oggi = stato.oggi,
            esistente = voce.movimento,
            // remember: contiPerIlForm costruisce una lista, e il corpo di un
            // composable rigira a ogni ricomposizione (regola 3).
            conti = remember(stato.contiAttivi, voce.conto, voce.contoDestinazione) {
                contiPerIlForm(stato.contiAttivi, voce.conto, voce.contoDestinazione)
            },
            onChiudi = { idInModifica = null },
            onSalva = { centesimi, tipoScelto, categoriaId, nota, data, contoId, destinazione ->
                vm.modifica(
                    voce.movimento, centesimi, tipoScelto, categoriaId, nota, data, contoId,
                    destinazione
                )
                idInModifica = null
            }
        )
    }
}

/**
 * Il titolo in cima, che con piu' conti diventa il selettore del conto.
 *
 * Sta nel titolo e non in una riga sotto la barra per due motivi. Il primo e'
 * lo spazio: tutto quello che sta sopra i pulsanti e' calcolato per tenere il
 * cerchio grande e fermo, e una riga in piu' lo rimpicciolirebbe. Il secondo e'
 * che il titolo dice gia' "di cosa parla questa schermata", ed e' esattamente
 * la domanda a cui risponde il conto scelto.
 *
 * Con un conto solo resta il nome dell'app: chi non usa i conti non deve
 * trovarsi davanti un menu con una voce sola.
 */
@Composable
private fun TitoloConti(stato: StatoConto, onScelta: (Long?) -> Unit) {
    if (!stato.piuConti) {
        Text(stringResource(R.string.titolo_app), fontWeight = FontWeight.SemiBold)
        return
    }

    var aperto by remember { mutableStateOf(false) }
    val etichettaScegli = stringResource(R.string.azione_scegli_conto)

    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClickLabel = etichettaScegli, role = Role.DropdownList) {
                    aperto = true
                }
                .padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stato.contoScelto?.nome ?: stringResource(R.string.conti_totale),
                fontWeight = FontWeight.SemiBold,
                // Un nome lungo si taglia invece di andare a capo: la barra ha
                // un'altezza fissa, e su due righe coprirebbe le icone ai lati.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }

        DropdownMenu(expanded = aperto, onDismissRequest = { aperto = false }) {
            VoceMenuConto(
                icona = Icons.Default.AccountBalanceWallet,
                colore = MaterialTheme.colorScheme.onSurfaceVariant,
                nome = stringResource(R.string.conti_totale),
                saldoCentesimi = stato.saldoDiTutti,
                scelta = stato.contoScelto == null,
                onClick = {
                    onScelta(null)
                    aperto = false
                }
            )
            HorizontalDivider()
            val scuro = sfondoScuro()
            stato.saldiConti.forEach { voce ->
                VoceMenuConto(
                    icona = iconaDi(voce.conto.icona),
                    colore = Color(voce.conto.coloreArgb).adattaA(scuro),
                    nome = voce.conto.nome,
                    saldoCentesimi = voce.saldoCentesimi,
                    scelta = stato.contoScelto?.id == voce.conto.id,
                    onClick = {
                        onScelta(voce.conto.id)
                        aperto = false
                    }
                )
            }
        }
    }
}

/**
 * Una voce del menu dei conti, con il suo saldo.
 *
 * Il saldo sta nel menu e non solo nella schermata dopo averlo scelto: la
 * domanda "quanti contanti ho?" si risolve aprendo il menu e leggendo, senza
 * dover cambiare vista e poi tornare indietro.
 */
@Composable
private fun VoceMenuConto(
    icona: ImageVector,
    colore: Color,
    nome: String,
    saldoCentesimi: Long,
    scelta: Boolean,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(nome, fontWeight = if (scelta) FontWeight.SemiBold else FontWeight.Normal)
        },
        onClick = onClick,
        leadingIcon = { Icon(icona, contentDescription = null, tint = colore) },
        trailingIcon = {
            Text(
                saldoCentesimi.formattaEuro(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (saldoCentesimi < 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        },
        // La voce scelta si riconosce anche senza leggere: lo sfondo la segna
        // come succede nei menu di sistema.
        modifier = if (scelta) {
            Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
        } else {
            Modifier
        }
    )
}

/**
 * Lo spazio sopra i pulsanti: l'etichetta del periodo, il cerchio e, in fondo,
 * la riga delle categorie non usate.
 *
 * La riga si appoggia al fondo invece di stare in fila sotto al cerchio. In
 * fila era piu' ordinato ma spostava tutto: comparendo allungava la colonna, e
 * la colonna e' centrata, quindi il cerchio saliva di meta' della riga. Succede
 * scorrendo fra i periodi — in un mese hai usato tutte le categorie, in quello
 * prima no — e li' il salto e' proprio dove l'occhio sta guardando.
 *
 * Appoggiata al fondo pero' la riga non occupa spazio, ci sta **sopra**: finche'
 * lo schermo e' alto non si tocca niente, ma su un telefono piu' basso il
 * cerchio centrato ci finiva addosso, con le sue icone in orbita mescolate ai
 * cerchietti della riga, mentre sopra restava spazio vuoto. Per questo non e'
 * un Box con dentro una Column centrata, ma un Layout che decide in tre passi:
 *
 * 1. centrato in tutto lo spazio, come prima. Su uno schermo alto finisce qui e
 *    non cambia un pixel;
 * 2. se cosi' toccherebbe la riga, sale quanto basta a non toccarla, usando lo
 *    spazio sopra;
 * 3. se nemmeno in cima ci sta, il cerchio si rimpicciolisce: gli si passa
 *    un'altezza massima e CaroselloPeriodi si adatta (vedi li').
 *
 * Lo spazio della riga si tiene da parte **anche quando la riga non c'e'**
 * (RISERVA_RIGA). Altrimenti su uno schermo basso il cerchio salirebbe e
 * scenderebbe scorrendo fra un mese con tutte le categorie usate e uno senza:
 * proprio il salto che appoggiare la riga al fondo doveva evitare.
 */
@Composable
private fun ZonaGrafico(
    etichetta: @Composable () -> Unit,
    grafico: @Composable () -> Unit,
    riga: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier
) {
    Layout(
        // Tre contenuti separati e non uno solo, cosi' nella misura si sa quale
        // e' quale senza contare i figli. La riga assente e' una lista vuota.
        contents = listOf(etichetta, grafico, riga ?: {}),
        modifier = modifier
    ) { (perEtichetta, perGrafico, perRiga), vincoli ->
        val alto = vincoli.maxHeight
        val largo = vincoli.maxWidth
        val liberi = vincoli.copy(minWidth = 0, minHeight = 0)

        val misuraEtichetta = perEtichetta.first().measure(liberi)
        val misuraRiga = perRiga.firstOrNull()?.measure(liberi)
        val distacco = DISTACCO_ETICHETTA.roundToPx()
        // Il massimo fra la riga vera e quella prevista: se le categorie non
        // usate sono tante da andare a capo, la riga e' piu' alta del previsto
        // e va rispettata lo stesso.
        val riserva = maxOf(misuraRiga?.height ?: 0, RISERVA_RIGA.roundToPx())

        // Passo 3: al grafico si concede solo l'altezza che resta. Se basta,
        // il carosello prende la sua misura di sempre e questo non conta.
        val restaPerGrafico =
            (alto - riserva - misuraEtichetta.height - distacco).coerceAtLeast(0)
        val misuraGrafico = perGrafico.first().measure(liberi.copy(maxHeight = restaPerGrafico))

        val blocco = misuraEtichetta.height + distacco + misuraGrafico.height
        // Passi 1 e 2: centrato, ma mai sotto il bordo alto della riga.
        val cima = ((alto - blocco) / 2)
            .coerceAtMost(alto - riserva - blocco)
            .coerceAtLeast(0)

        layout(largo, alto) {
            misuraEtichetta.placeRelative((largo - misuraEtichetta.width) / 2, cima)
            misuraGrafico.placeRelative(
                (largo - misuraGrafico.width) / 2,
                cima + misuraEtichetta.height + distacco
            )
            misuraRiga?.placeRelative((largo - misuraRiga.width) / 2, alto - misuraRiga.height)
        }
    }
}

/** Fra l'etichetta del periodo e il cerchio. */
private val DISTACCO_ETICHETTA = 12.dp

/**
 * Quanto e' alta la riga delle categorie non usate quando sta su una riga sola:
 * 20 di margine, 16 di scritta, 8 di stacco, 40 di cerchietti, 20 di margine.
 *
 * Serve solo quando la riga non c'e', per tenerle il posto (vedi ZonaGrafico).
 * Quando c'e' si usa la sua misura vera, quindi un errore qui non fa mai
 * toccare le due cose: al massimo fa spostare il cerchio di qualche dp fra un
 * periodo e l'altro.
 */
private val RISERVA_RIGA = 104.dp

/**
 * I tre anelli affiancati: il periodo mostrato e i suoi vicini.
 *
 * Quello al centro e' a piena opacita', i due ai lati sono smorzati e spuntano
 * appena oltre il bordo. Non sono decorazione: dicono che c'e' altro da vedere e
 * da che parte, cosa che una schermata ferma non puo' dire in nessun altro modo
 * se non scrivendola.
 *
 * La pagina e' piu' STRETTA dello schermo, ed e' proprio questo che fa spuntare
 * i vicini: con la pagina larga quanto lo schermo starebbero esattamente fuori
 * campo. Il prezzo e' un cerchio un po' piu' piccolo, ed e' inevitabile —
 * intravedere qualcosa ai lati vuol dire lasciargli dello spazio.
 */
@Composable
private fun CaroselloPeriodi(
    stato: StatoConto,
    onCategoria: (Categoria) -> Unit,
    onSposta: (Int) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val larghezza = maxWidth
        // Il riquadro e' quadrato, quindi non puo' essere piu' largo
        // dell'altezza che gli lasciano: su uno schermo basso ZonaGrafico gliene
        // passa meno della larghezza, e il cerchio si rimpicciolisce invece di
        // finire addosso a quello che sta sotto.
        val larghezzaPagina = minOf(larghezza * QUOTA_PAGINA, maxHeight)
        // Il passo e' PIU' CORTO della pagina, e non e' un caso: l'anello
        // occupa solo il 62% del riquadro (il resto sono le icone in orbita),
        // quindi con un passo largo quanto la pagina il cerchio del vicino
        // finirebbe tutto fuori campo e ai lati si vedrebbero solo le sue
        // icone. Accorciandolo, i vicini si sovrappongono un po' e la loro
        // torta spunta davvero.
        //
        // Si ricava dalla pagina e non dallo schermo: quando il cerchio si
        // rimpicciolisce, i vicini devono avvicinarsi con lui. Misurato sullo
        // schermo resterebbero dov'erano, e da un cerchio piu' piccolo
        // sembrerebbero lontanissimi. A pagina piena il conto da' lo stesso
        // numero di prima (0.70 della larghezza).
        val passo = with(LocalDensity.current) {
            (larghezzaPagina * (QUOTA_PASSO / QUOTA_PAGINA)).toPx()
        }

        // Lo scostamento del gesto, in pixel. Animatable e non un semplice
        // Float: al rilascio deve poter tornare a posto da solo, con
        // un'animazione invece che con un salto.
        val trascinamento = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()

        Box(
            Modifier
                .fillMaxWidth()
                .height(larghezzaPagina)
                // La chiave e' il periodo: cambiandolo, un gesto a meta' viene
                // dimenticato invece di completarsi sulla scala sbagliata.
                .pointerInput(stato.periodo, stato.scostamento) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val quanto = trascinamento.value
                            // Un gesto, un passo: si guarda quanto si e' andati
                            // in tutto, non quante volte si e' superata la
                            // soglia strada facendo.
                            val verso = when {
                                quanto >= SOGLIA_TRASCINAMENTO.toPx() -> -1
                                quanto <= -SOGLIA_TRASCINAMENTO.toPx() -> 1
                                else -> 0
                            }
                            scope.launch {
                                if (verso == 0) {
                                    // Non abbastanza: torna da dov'e' venuto.
                                    trascinamento.animateTo(0f, ASSESTAMENTO)
                                } else {
                                    // Finisce di scorrere fino a mettere al
                                    // centro il vicino, POI cambia i dati e
                                    // rimette lo scostamento a zero. Le due
                                    // cose sono di fila e senza sospensioni in
                                    // mezzo: se ci fosse un fotogramma fra
                                    // l'una e l'altra, si vedrebbe il nuovo
                                    // periodo comparire di lato e saltare al
                                    // centro.
                                    trascinamento.animateTo(-verso * passo, ASSESTAMENTO)
                                    trascinamento.snapTo(0f)
                                    onSposta(verso)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { trascinamento.animateTo(0f, ASSESTAMENTO) }
                        }
                    ) { cambiamento, spostamento ->
                        cambiamento.consume()
                        scope.launch {
                            // In avanti oltre il periodo corrente non c'e'
                            // niente: il gesto si puo' fare, ma frena subito,
                            // come una lista che ha finito gli elementi.
                            val grezzo = trascinamento.value + spostamento
                            val limite =
                                if (stato.scostamento >= 0) -passo * QUOTA_RESISTENZA
                                else -passo
                            trascinamento.snapTo(grezzo.coerceIn(limite, passo))
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            stato.viste.forEach { vista ->
                val distanza = vista.scostamento - stato.scostamento
                val corrente = distanza == 0

                GraficoCategorie(
                    uscite = vista.uscite,
                    totaleUsciteCentesimi = vista.totaleUscite,
                    totaleAccreditiCentesimi = vista.totaleAccrediti,
                    // I vicini non si toccano: sono li' per essere guardati, e
                    // un'icona che apre il form per un mese che non stai
                    // guardando registrerebbe la spesa nel posto sbagliato.
                    onCategoria = if (corrente) onCategoria else { _ -> },
                    modifier = Modifier
                        .width(larghezzaPagina)
                        .graphicsLayer {
                            translationX = distanza * passo + trascinamento.value
                            alpha = if (corrente) 1f else OPACITA_VICINI
                        }
                )
            }
        }
    }
}

/** Quanto della larghezza prende il riquadro di ogni periodo. */
private const val QUOTA_PAGINA = 0.86f

/**
 * Di quanto si sposta il carosello per cambiare periodo.
 *
 * Alzandolo i vicini si allontanano fino a sparire; abbassandolo entrano di
 * piu' e a un certo punto vanno a coprire le icone di quello al centro. A 0.70
 * la torta del vicino spunta di una ventina di dp e resta appena oltre le icone.
 */
private const val QUOTA_PASSO = 0.70f

/** Quanto restano smorzati i periodi ai lati. */
private const val OPACITA_VICINI = 0.30f

/** Di quanto ci si puo' spingere in avanti quando non c'e' un periodo dopo. */
private const val QUOTA_RESISTENZA = 0.15f

private val ASSESTAMENTO = tween<Float>(durationMillis = 280)

private val formatoGiornoBreve = DateTimeFormatter.ofPattern("d MMMM", Locale.ITALY)
private val formatoGiornoConAnno = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALY)
private val formatoMese = DateTimeFormatter.ofPattern("LLLL", Locale.ITALY)
private val formatoMeseConAnno = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALY)
private val formatoGiornoENumero = DateTimeFormatter.ofPattern("d", Locale.ITALY)

/**
 * Che cosa stai guardando: il titolo della schermata, in pratica.
 *
 * Non si tocca. Il periodo si sceglie dal pulsante in alto a sinistra e si
 * scorre trascinando il cerchio: un'etichetta che facesse anche da pulsante
 * darebbe tre modi per la stessa cosa, e nessuno abbastanza evidente.
 */
@Composable
private fun EtichettaPeriodo(
    periodo: Periodo,
    scostamento: Int,
    riferimento: LocalDate,
    oggi: LocalDate
) {
    Text(
        nomeDelPeriodo(periodo, scostamento, riferimento, oggi),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * Come si chiama il periodo mostrato.
 *
 * Solo quello corrente ha un nome proprio ("Oggi", "Questo mese"), perche' e'
 * cosi' che lo chiamerebbe chiunque e perche' e' l'unico che non ha bisogno di
 * essere collocato: e' adesso. Tutti gli altri portano la data vera.
 *
 * Anche il precedente, che prima diceva "Ieri" e "Mese scorso". Quei nomi si
 * capiscono al primo passo indietro, ma scorrendo si finiva a leggere
 * "Mese scorso" e poi "Giugno": due modi di dire la stessa cosa nello stesso
 * posto, e nessuno dei due dice a colpo d'occhio quanto si e' andati indietro.
 * Con il nome vero la sequenza e' una sola — Agosto, Luglio, Giugno — e si
 * legge come un calendario.
 *
 * L'anno compare solo quando non e' quello corrente: scriverlo sempre
 * allungherebbe l'etichetta per un'informazione che nove volte su dieci e' gia'
 * nota.
 */
@Composable
private fun nomeDelPeriodo(
    periodo: Periodo,
    scostamento: Int,
    riferimento: LocalDate,
    oggi: LocalDate
): String {
    if (scostamento == 0) return stringResource(etichettaDi(periodo))

    val stessoAnno = riferimento.year == oggi.year
    return when (periodo) {
        Periodo.GIORNO ->
            riferimento.format(if (stessoAnno) formatoGiornoBreve else formatoGiornoConAnno)

        // La settimana e' l'unica che non ha un nome: si dice con i suoi
        // estremi. Se sta tutta dentro un mese il mese si scrive una volta
        // sola, altrimenti due ("28 luglio – 3 agosto").
        Periodo.SETTIMANA -> {
            val fine = riferimento.plusDays(6)
            val inizio =
                if (riferimento.month == fine.month) riferimento.format(formatoGiornoENumero)
                else riferimento.format(formatoGiornoBreve)
            val a = fine.format(if (stessoAnno) formatoGiornoBreve else formatoGiornoConAnno)
            stringResource(R.string.periodo_da_a, inizio, a)
        }

        Periodo.MESE ->
            riferimento.format(if (stessoAnno) formatoMese else formatoMeseConAnno)
                .replaceFirstChar { it.uppercase() }

        Periodo.ANNO -> riferimento.year.toString()
    }
}

/**
 * La scelta del periodo.
 *
 * Un foglio dal basso e non un menu a tendina: il menu si aprirebbe attaccato a
 * chi lo ha chiamato, e qui i chiamanti sono due in posti diversi dello schermo.
 * Cosi' la scelta e' sempre la stessa, e arriva sempre da dove arriva il pollice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelettorePeriodo(
    scelto: Periodo,
    onScelta: (Periodo) -> Unit,
    onChiudi: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onChiudi) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp)
                .selectableGroup()
        ) {
            Text(
                stringResource(R.string.periodo_titolo),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp)
            )
            Periodo.entries.forEach { periodo ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = periodo == scelto,
                            role = Role.RadioButton,
                            onClick = { onScelta(periodo) }
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = periodo == scelto, onClick = null)
                    Text(
                        stringResource(etichettaDi(periodo)),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
            }
        }
    }
}

/** Il nome di ogni periodo. `when` e non mappa: vedi etichettaDi(tema). */
internal fun etichettaDi(periodo: Periodo): Int = when (periodo) {
    Periodo.GIORNO -> R.string.periodo_giorno
    Periodo.SETTIMANA -> R.string.periodo_settimana
    Periodo.MESE -> R.string.periodo_mese
    Periodo.ANNO -> R.string.periodo_anno
}

/** Il titolo della legenda, che deve seguire il periodo scelto. */
internal fun titoloLegendaDi(periodo: Periodo): Int = when (periodo) {
    Periodo.GIORNO -> R.string.addebiti_di_oggi
    Periodo.SETTIMANA -> R.string.addebiti_della_settimana
    Periodo.MESE -> R.string.addebiti_del_mese
    Periodo.ANNO -> R.string.addebiti_dell_anno
}

/**
 * Il pannello che si tira su dal basso: saldo, legenda ed elenco operazioni.
 *
 * Sta qui tutto cio' che e' un numero da consultare, mentre sopra resta solo
 * cio' su cui si agisce. E' il motivo per cui il cerchio ha potuto crescere: la
 * schermata principale non deve piu' fare spazio a una lista che puo' essere
 * lunga mille righe.
 *
 * Il saldo e' in cima e ricade dentro l'altezza della linguetta, quindi si legge
 * anche a pannello chiuso, senza fare nessun gesto.
 */
@Composable
private fun PannelloNumeri(
    stato: StatoConto,
    altezza: Dp,
    perCategoria: Boolean,
    onCambiaVista: () -> Unit,
    onElimina: (VoceMovimento) -> Unit,
    onModifica: (VoceMovimento) -> Unit,
    onDettaglio: (VoceMovimento) -> Unit
) {
    // Quali tendine sono aperte, per chiave di gruppo.
    //
    // Il saver e' scritto a mano perche' rememberSaveable sa cavarsela da solo
    // solo con i tipi che stanno in un Bundle, e una lista osservabile non e'
    // fra quelli: senza, ruotando lo schermo si richiuderebbe tutto.
    val aperte = rememberSaveable(
        saver = listSaver<SnapshotStateList<Long>, Long>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf<Long>() }

    Column(
        Modifier
            .fillMaxWidth()
            // Altezza fissa e non fillMaxSize: e' cosi' che il pannello sa dove
            // fermarsi da aperto, invece di prendersi tutta la finestra.
            .height(altezza)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Lo switch fra i due elenchi sta qui e non sopra la lista: e'
            // l'unica riga che si vede anche a pannello chiuso, quindi si
            // raggiunge senza prima tirare su niente.
            //
            // L'offset recupera lo spazio che l'IconButton si tiene attorno al
            // disegno (48dp di area toccabile per un'icona da 24): senza,
            // l'icona risulterebbe rientrata rispetto alle schede sotto, che
            // sono allineate al bordo del pannello.
            IconButton(
                onClick = onCambiaVista,
                modifier = Modifier.offset(x = (-12).dp)
            ) {
                Icon(
                    // L'icona e' quella della vista in cui si va, non di quella
                    // in cui si e': un pulsante dice cosa fa.
                    if (perCategoria) Icons.AutoMirrored.Filled.List else Icons.Default.Category,
                    contentDescription = stringResource(
                        if (perCategoria) R.string.azione_mostra_storico
                        else R.string.azione_mostra_categorie
                    )
                )
            }
            Text(
                stringResource(R.string.saldo_attuale),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                stato.saldoCentesimi.formattaEuro(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                // Un saldo negativo non e' un errore, ma va visto a colpo
                // d'occhio: e' l'unico caso in cui il colore dice qualcosa che
                // il numero da solo direbbe piu' piano.
                color = if (stato.saldoCentesimi < 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }

        // weight(1f): la lista prende tutta l'altezza che resta, e scorre al
        // proprio interno. Senza, il pannello aperto proverebbe a essere alto
        // quanto tutte le operazioni messe insieme.
        LazyColumn(
            modifier = Modifier.weight(1f),
            // Lo spazio in fondo tiene conto della barra dei gesti: senza,
            // l'ultima operazione finisce sotto la lineetta di sistema e non si
            // riesce ne' a leggerla ne' a farci lo swipe.
            contentPadding = PaddingValues(
                bottom = 24.dp + WindowInsets.navigationBars
                    .asPaddingValues()
                    .calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (perCategoria) {
                // Qui il vuoto e' quello del PERIODO, non di tutta l'app: si
                // puo' avere un anno pieno di operazioni e un "oggi" senza
                // niente, e in quel caso e' giusto dirlo.
                if (stato.gruppiDelPeriodo.isEmpty()) {
                    item(key = "vuoto") { MessaggioVuoto() }
                } else {
                    item(key = "totale") {
                        IntestazioneUscite(
                            totaleCentesimi = stato.totaleUscitePeriodo,
                            titolo = titoloLegendaDi(stato.periodo),
                            confronto = stato.confronto,
                            periodo = stato.periodo
                        )
                    }

                    items(stato.gruppiDelPeriodo, key = { it.chiave }) { gruppo ->
                        SchedaGruppo(
                            gruppo = gruppo,
                            aperto = gruppo.chiave in aperte,
                            oggi = stato.oggi,
                            onApri = {
                                if (gruppo.chiave in aperte) aperte.remove(gruppo.chiave)
                                else aperte.add(gruppo.chiave)
                            },
                            onVoce = onDettaglio
                        )
                    }
                }
            } else if (stato.giorni.isEmpty()) {
                item(key = "vuoto") { MessaggioVuoto() }
            } else {
                if (stato.usciteDelPeriodo.isNotEmpty()) {
                    item(key = "legenda") {
                        LegendaUscite(
                            uscite = stato.usciteDelPeriodo,
                            totaleCentesimi = stato.totaleUscitePeriodo,
                            titolo = titoloLegendaDi(stato.periodo),
                            confronto = stato.confronto,
                            periodo = stato.periodo
                        )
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
                            onElimina = { onElimina(voce) },
                            onModifica = { onModifica(voce) },
                            onDettaglio = { onDettaglio(voce) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * I due pulsanti al centro in basso: soldi che entrano, soldi che escono.
 * Sono l'azione principale dell'app, per questo stanno dove il pollice arriva.
 */
@Composable
private fun PulsantiMovimento(
    onEntrata: () -> Unit,
    onUscita: () -> Unit,
    onTrasferimento: (() -> Unit)?
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        // Piccolo e con la sola icona, accanto agli altri due e non al loro
        // posto: si usa molto meno di addebito e accredito, e tre pulsanti
        // larghi uguali non ci starebbero su uno schermo da 360dp.
        if (onTrasferimento != null) {
            SmallFloatingActionButton(
                onClick = onTrasferimento,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Icon(
                    Icons.Default.SwapHoriz,
                    contentDescription = stringResource(R.string.azione_trasferimento)
                )
            }
        }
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
private fun LegendaUscite(
    uscite: List<TotaleCategoria>,
    totaleCentesimi: Long,
    titolo: Int,
    confronto: ConfrontoPeriodo?,
    periodo: Periodo
) {
    val scuro = sfondoScuro()

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(vertical = 10.dp)) {

            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(titolo),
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
                RigaConfronto(confronto, periodo)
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
                    // La stessa percentuale che sta dentro l'icona sull'anello.
                    // Qui e' testo normale, quindi segue la dimensione di
                    // carattere scelta nel sistema: sul disegno non puo'.
                    Text(
                        quotaScritta(voce.percentuale),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp)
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

/**
 * Quanto e' uscito nel periodo, sopra l'elenco per categoria.
 *
 * E' la stessa riga che nella vista per giorni fa da titolo alla legenda, qui
 * senza scheda attorno: sotto ci sono gia' le schede dei gruppi, e una scheda
 * dentro l'altra sembrerebbe che il totale appartenga alla prima categoria.
 *
 * Dice "addebiti" e non "totale" perche' e' quello che conta: gli accrediti
 * hanno un gruppo loro, e sommare le due cose non direbbe niente di utile.
 */
@Composable
private fun IntestazioneUscite(
    totaleCentesimi: Long,
    titolo: Int,
    confronto: ConfrontoPeriodo?,
    periodo: Periodo
) {
    Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(titolo),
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
        RigaConfronto(confronto, periodo)
    }
}

/**
 * «12% in meno rispetto al mese prima», sotto il totale degli addebiti.
 *
 * Sta attaccata al numero che commenta e non altrove: da sola non vorrebbe dire
 * niente, e' proprio il "rispetto a cosa" di quella cifra.
 *
 * Non c'e' nel primo periodo in cui l'app e' stata usata: li' `confronto` e'
 * null perche' un "prima" non esiste, e la riga sparisce invece di dire zero
 * (vedi StatoConto.confronto).
 */
@Composable
private fun RigaConfronto(confronto: ConfrontoPeriodo?, periodo: Periodo) {
    if (confronto == null) return

    val conCosa = stringResource(rispettoA(periodo))

    // La percentuale quando c'e', l'importo quando il periodo prima era a zero:
    // li' una variazione percentuale non esiste, ma "45,00 € in piu'" si puo'
    // sempre dire, ed e' la stessa notizia detta nell'unico modo disponibile.
    val quanto = confronto.variazionePercento
        ?.let { stringResource(R.string.quota_categoria, abs(it)) }
        ?: abs(confronto.differenzaCentesimi).formattaEuro()

    val testo = when {
        confronto.differenzaCentesimi > 0 -> stringResource(R.string.confronto_in_piu, quanto, conCosa)
        confronto.differenzaCentesimi < 0 -> stringResource(R.string.confronto_in_meno, quanto, conCosa)
        else -> stringResource(R.string.confronto_uguale, conCosa)
    }

    Text(
        testo,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** Con che cosa ci si confronta. `when` e non mappa: vedi etichettaDi(tema). */
private fun rispettoA(periodo: Periodo): Int = when (periodo) {
    Periodo.GIORNO -> R.string.confronto_rispetto_giorno
    Periodo.SETTIMANA -> R.string.confronto_rispetto_settimana
    Periodo.MESE -> R.string.confronto_rispetto_mese
    Periodo.ANNO -> R.string.confronto_rispetto_anno
}

/**
 * Un gruppo dell'elenco per categoria: la riga con il totale, e la tendina.
 *
 * Le operazioni non si vedono finche' non si tocca. E' il punto della vista:
 * chiuse, le categorie stanno tutte in una schermata e si leggono come una
 * classifica; aperte una alla volta, si vede da dove viene quel totale.
 *
 * Qui le righe non si trascinano per eliminare come nello storico: toccandone
 * una si apre il dettaglio, che ha i suoi pulsanti. Uno swipe dentro una
 * tendina che a sua volta sta in una lista che scorre sarebbe un gesto in piu'
 * su un bersaglio piu' piccolo, e l'eliminazione per sbaglio si paga.
 */
@Composable
private fun SchedaGruppo(
    gruppo: GruppoCategoria,
    aperto: Boolean,
    oggi: LocalDate,
    onApri: () -> Unit,
    onVoce: (VoceMovimento) -> Unit
) {
    val entrata = gruppo.tipo == Tipo.ENTRATA

    // Gli accrediti, i trasferimenti e le uscite orfane non hanno un colore
    // dell'utente: si prendono quelli del tema, gli stessi che usa la riga
    // dello storico.
    val colore = gruppo.categoria?.coloreSu(sfondoScuro())
        ?: if (entrata) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant

    val nome = gruppo.categoria?.nome ?: stringResource(
        when (gruppo.tipo) {
            Tipo.ENTRATA -> R.string.gruppo_accrediti
            Tipo.USCITA -> R.string.senza_categoria
            Tipo.TRASFERIMENTO -> R.string.gruppo_trasferimenti
            Tipo.RETTIFICA -> R.string.gruppo_rettifiche
        }
    )

    // La freccia gira invece di essere sostituita da un'altra: e' lo stesso
    // oggetto che si muove, e il movimento dice da solo che la riga si e'
    // aperta, senza che si debba riconoscere un disegno nuovo.
    val giro by animateFloatAsState(if (aperto) 180f else 0f, label = "freccia")

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(
                        // Un lettore di schermo legge questa etichetta attaccata
                        // al contenuto della riga: "Casa, apri".
                        onClickLabel = stringResource(
                            if (aperto) R.string.azione_chiudi_gruppo
                            else R.string.azione_apri_gruppo
                        ),
                        onClick = onApri
                    )
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(giro)
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colore.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        when (gruppo.tipo) {
                            Tipo.ENTRATA -> Icons.Default.Add
                            Tipo.TRASFERIMENTO -> Icons.Default.SwapHoriz
                            Tipo.USCITA -> iconaDi(gruppo.categoria?.icona ?: "")
                            Tipo.RETTIFICA -> ICONA_RETTIFICA
                        },
                        contentDescription = null,
                        tint = colore,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    nome,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.width(8.dp))
                Conteggio(gruppo.voci.size)
                Spacer(Modifier.weight(1f))

                // La percentuale c'e' solo sulle uscite: un accredito non e'
                // una parte di quello che si e' speso.
                gruppo.percentuale?.let { quota ->
                    Text(
                        quotaScritta(quota),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                }
                Text(
                    // Un trasferimento senza segno: quanti soldi hanno cambiato
                    // tasca, non quanti ne sono entrati o usciti.
                    when (gruppo.tipo) {
                        Tipo.ENTRATA -> stringResource(
                            R.string.importo_accredito, gruppo.totaleCentesimi.formattaEuro()
                        )
                        Tipo.USCITA -> stringResource(
                            R.string.importo_addebito, gruppo.totaleCentesimi.formattaEuro()
                        )
                        Tipo.TRASFERIMENTO -> gruppo.totaleCentesimi.formattaEuro()
                        // Il totale delle rettifiche ha il segno (vedi
                        // gruppiDi): si scrive come quello di un accredito o
                        // di un addebito, a seconda di dove e' andato il saldo.
                        Tipo.RETTIFICA -> stringResource(
                            if (gruppo.totaleCentesimi >= 0) R.string.importo_accredito
                            else R.string.importo_addebito,
                            abs(gruppo.totaleCentesimi).formattaEuro()
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (entrata) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            // La tendina si apre e si chiude scorrendo: senza animazione le
            // righe comparirebbero di colpo e la lista sotto salterebbe giu'
            // senza che si capisca da dove sono uscite.
            AnimatedVisibility(visible = aperto) {
                Column(Modifier.padding(bottom = 6.dp)) {
                    gruppo.voci.forEach { voce ->
                        RigaOperazioneBreve(
                            voce = voce,
                            colore = colore,
                            oggi = oggi,
                            onClick = { onVoce(voce) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Quante operazioni ci sono nel gruppo.
 *
 * Non e' un Badge di Material: quello si colora di errore, e un pallino rosso
 * accanto a una categoria si legge come un avviso invece che come un conteggio.
 */
@Composable
private fun Conteggio(quante: Int) {
    // Il numero da solo verrebbe letto attaccato al nome — "Casa 3" — e
    // sembrerebbe parte del nome. A voce va detto per esteso.
    val descrizione = pluralStringResource(
        R.plurals.operazioni_nella_categoria, quante, quante
    )

    Box(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 7.dp, vertical = 1.dp)
            .semantics(mergeDescendants = true) { contentDescription = descrizione },
        contentAlignment = Alignment.Center
    ) {
        Text(
            stringResource(R.string.conteggio_operazioni, quante),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

/**
 * Una riga dentro la tendina: quanto, la nota e quando.
 *
 * E' volutamente piu' scarna della riga dello storico: qui la categoria e'
 * gia' scritta nell'intestazione del gruppo, e ripeterla su ogni riga
 * riempirebbe lo schermo con la stessa parola.
 */
@Composable
private fun RigaOperazioneBreve(
    voce: VoceMovimento,
    colore: Color,
    oggi: LocalDate,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 56.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Il pallino non e' decorazione: e' quello che tiene insieme la riga e
        // il gruppo a cui appartiene, adesso che il nome della categoria non
        // c'e' piu'.
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(colore)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            // Qui la cifra va senza segno: lo dice gia' il gruppo ("Casa",
            // "Accrediti"). Le rettifiche invece stanno in un gruppo solo ma
            // vanno nei due versi, e senza segno una in piu' e una in meno
            // sarebbero due righe uguali.
            if (voce.movimento.tipo == Tipo.RETTIFICA) {
                importoDi(voce)
            } else {
                voce.movimento.importoCentesimi.formattaEuro()
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        // Lo spazio che avanza appartiene a UNO SOLO di questi due, e non e' un
        // dettaglio: prima la nota aveva weight(1f, fill = false) e subito dopo
        // c'era uno Spacer con weight(1f), quindi Row divideva l'avanzo a meta'
        // fra i due. La nota, non riempiendo, lasciava indietro la sua parte, e
        // quel resto finiva DOPO la data, che quindi non arrivava mai al bordo:
        // si fermava un po' piu' in la' o piu' in qua a seconda di quanto erano
        // lunghe la nota e la data stessa. Bastava un "Oggi" al posto di un
        // "3 ago" per spostarla, e le date non risultavano in colonna.
        //
        // Con un solo elemento elastico l'avanzo e' tutto suo, e la data si
        // appoggia sempre al margine destro.
        // Su un trasferimento senza nota, al suo posto il da-dove-a-dove: nel
        // gruppo "Trasferimenti" e' l'unica cosa che distingue un prelievo da
        // una ricarica.
        val descrizione = if (voce.movimento.tipo == Tipo.TRASFERIMENTO && voce.movimento.nota.isBlank()) {
            titoloDi(voce)
        } else {
            voce.movimento.nota
        }
        if (descrizione.isNotBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                descrizione,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // Una nota lunga deve cedere lei: la data che sta dopo e' corta
                // e non ha altro posto dove andare.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        // Il distacco serve perche' adesso la nota arriva fin qui: senza,
        // troncandosi andrebbe a toccare la data.
        Spacer(Modifier.width(10.dp))
        Text(
            quandoBreve(voce.movimento.data, oggi),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * La data di una riga della tendina, corta: "Oggi", "Ieri", "3 ago".
 *
 * Il giorno arriva da `oggi` dello stato e non da LocalDate.now(): dentro un
 * composable l'orologio non si legge (regola 3), o le etichette resterebbero
 * ferme a ieri finche' non si tocca qualcosa.
 */
@Composable
private fun quandoBreve(millis: Long, oggi: LocalDate): String {
    val giorno = millis.giornoLocale()
    return when (giorno) {
        oggi -> stringResource(R.string.giorno_oggi)
        oggi.minusDays(1) -> stringResource(R.string.giorno_ieri)
        else -> giorno.format(formatoGiornoCorto)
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
private fun RigaMovimento(
    voce: VoceMovimento,
    onElimina: () -> Unit,
    onModifica: () -> Unit,
    onDettaglio: () -> Unit
) {

    val statoSwipe = rememberSwipeToDismissBoxState()
    val scopeRiga = rememberCoroutineScope()

    // Le azioni vanno fatte qui, non dentro confirmValueChange.
    // Quella funzione serve a Compose per chiedere "accetto questo swipe?"
    // mentre il dito e' ancora sullo schermo, e puo' essere invocata piu' volte
    // durante il gesto: e' il posto sbagliato per un'azione che tocca i dati.
    // LaunchedEffect invece parte una volta sola, quando currentValue cambia
    // davvero, cioe' a gesto concluso e animazione finita.
    LaunchedEffect(statoSwipe.currentValue) {
        when (statoSwipe.currentValue) {
            SwipeToDismissBoxValue.EndToStart -> onElimina()

            // Trascinando a destra la riga NON deve sparire: aprire un form non
            // e' eliminare, e la riga e' ancora li'. Va quindi rimessa a posto
            // a mano, perche' SwipeToDismissBox la lascia dov'e'.
            //
            // snapTo e non reset(): reset() torna indietro con un'animazione,
            // e quell'animazione sull'emulatore non arrivava mai in fondo — la
            // riga restava scostata, con la matita ferma a schermo, anche
            // lanciandola da uno scope che non viene annullato. snapTo e'
            // istantaneo e non ha niente da farsi interrompere. Non si perde
            // nemmeno niente: in quel momento il form copre gia' lo schermo,
            // quindi l'animazione non la vedrebbe nessuno.
            SwipeToDismissBoxValue.StartToEnd -> {
                onModifica()
                scopeRiga.launch { statoSwipe.snapTo(SwipeToDismissBoxValue.Settled) }
            }

            SwipeToDismissBoxValue.Settled -> Unit
        }
    }

    val colore = coloreIconaDi(voce)

    // I due sfondi dicono cosa succede lasciando andare, e vanno letti mentre il
    // dito e' ancora sullo schermo: per questo dipendono dalla direzione in
    // corso e non dal risultato.
    val versoDestra = statoSwipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd

    SwipeToDismissBox(
        state = statoSwipe,
        // Una rettifica non si modifica (vedi siModificaDalForm): il gesto a
        // destra non parte nemmeno, invece di aprire un form che non la sa
        // mostrare. Eliminarla invece si', come qualunque altra riga.
        enableDismissFromStartToEnd = voce.movimento.siModificaDalForm(),
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (versoDestra) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = if (versoDestra) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                }
            ) {
                Icon(
                    if (versoDestra) Icons.Default.Edit else Icons.Default.Delete,
                    contentDescription = stringResource(
                        if (versoDestra) R.string.azione_modifica
                        else R.string.azione_elimina
                    ),
                    tint = if (versoDestra) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
        }
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onDettaglio),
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
                        iconaDi(voce),
                        contentDescription = null,
                        tint = colore,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        titoloDi(voce),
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
                    importoDi(voce),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = coloreImportoDi(voce)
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
