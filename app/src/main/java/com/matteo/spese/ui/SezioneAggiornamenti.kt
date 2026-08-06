package com.matteo.spese.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.matteo.spese.BuildConfig
import com.matteo.spese.R
import com.matteo.spese.data.INDETERMINATO
import java.io.File

/**
 * Aggiornare l'app senza il Play Store, dalle Impostazioni.
 *
 * **Cosa succede davvero, in ordine:** si chiede a un indirizzo se e' uscita
 * una versione nuova; se si', si scarica l'APK; se ne verifica l'impronta; e
 * solo allora si passa il file all'installer di Android, che chiede il permesso
 * all'utente su una schermata di sistema. Ogni passo e' visibile e nessuno
 * parte da solo: l'ultimo, in particolare, non lo puo' fare l'app.
 *
 * Il ViewModel arriva da fuori invece di essere creato qui: lo stesso oggetto
 * serve anche alla schermata principale, che sopra l'icona delle impostazioni
 * mostra un pallino quando c'e' qualcosa da scaricare. Due istanze vorrebbero
 * dire due controlli e due risposte diverse.
 *
 * Se l'indirizzo degli aggiornamenti non e' configurato, questa sezione non
 * compare affatto: una voce che non puo' funzionare e' peggio di una voce che
 * non c'e'.
 */
@Composable
fun SezioneAggiornamenti(
    vm: AggiornamentiViewModel,
    snackbar: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    if (!vm.attivo) return

    val contesto = LocalContext.current
    val stato by vm.stato.collectAsStateWithLifecycle()

    // Il sistema ha autorizzato quest'app a installare pacchetti? Si chiede
    // qui e non una volta sola: l'utente puo' concederlo mentre l'app e' aperta
    // (e' proprio quello che gli chiediamo di fare) e togliere il permesso
    // dalle impostazioni del telefono in qualunque momento.
    var chiediPermesso by rememberSaveable { mutableStateOf(false) }

    // Al ritorno dalle impostazioni di sistema si riprova da soli: mandare
    // qualcuno a cambiare un interruttore e poi fargli ritrovare la stessa
    // schermata ferma, da toccare di nuovo, sembra che non sia servito a niente.
    val tornaDalPermesso = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val adesso = stato
        if (adesso is StatoAggiornamenti.Pronto && contesto.puoInstallare()) {
            contesto.apriInstaller(adesso.apk)
        }
    }

    val installa: (File) -> Unit = { apk ->
        if (contesto.puoInstallare()) contesto.apriInstaller(apk) else chiediPermesso = true
    }

    // I messaggi che si dicono e basta passano dallo snackbar; quelli che
    // richiedono un'azione (c'e' una versione nuova) restano sulla scheda.
    val messaggio = messaggioDi(stato)
    LaunchedEffect(messaggio) {
        if (messaggio == null) return@LaunchedEffect
        // Regola 8: senza questo, l'esito di un import letto poco prima
        // resterebbe in coda davanti a questo.
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(messaggio)
        vm.chiudi()
    }

    Column(modifier) {
        Text(
            stringResource(R.string.impostazioni_aggiornamenti),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Column {
                VoceImpostazioni(
                    icona = Icons.Default.SystemUpdate,
                    titolo = stringResource(R.string.aggiornamenti_cerca),
                    sottotitolo = sottotitoloDi(stato),
                    abilitata = stato !is StatoAggiornamenti.Controllo &&
                        stato !is StatoAggiornamenti.Scaricamento,
                    // System.currentTimeMillis() in una callback va bene: la
                    // regola 3 vieta di leggere l'orologio mentre si disegna,
                    // non quando si tocca.
                    onClick = { vm.controllaOra(System.currentTimeMillis()) }
                )

                when (val corrente = stato) {
                    is StatoAggiornamenti.Disponibile -> {
                        HorizontalDivider()
                        Novita(
                            versione = corrente.aggiornamento.versionName,
                            note = corrente.aggiornamento.note,
                            azione = stringResource(R.string.aggiornamenti_scarica),
                            onAzione = { vm.scarica(corrente.aggiornamento) },
                            onDopo = vm::chiudi
                        )
                    }

                    is StatoAggiornamenti.Scaricamento -> {
                        HorizontalDivider()
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                stringResource(R.string.aggiornamenti_scaricamento),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            // Due indicatori diversi e non uno solo: quando il
                            // server non dichiara la lunghezza, una barra ferma
                            // a zero sembrerebbe un download bloccato.
                            if (corrente.progresso == INDETERMINATO) {
                                LinearProgressIndicator(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { corrente.progresso },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                )
                            }
                        }
                    }

                    is StatoAggiornamenti.Pronto -> {
                        HorizontalDivider()
                        Novita(
                            versione = corrente.aggiornamento.versionName,
                            note = stringResource(R.string.aggiornamenti_pronto),
                            azione = stringResource(R.string.aggiornamenti_installa),
                            onAzione = { installa(corrente.apk) },
                            onDopo = vm::chiudi
                        )
                    }

                    else -> Unit
                }
            }
        }
    }

    if (chiediPermesso) {
        AlertDialog(
            onDismissRequest = { chiediPermesso = false },
            title = { Text(stringResource(R.string.aggiornamenti_permesso_titolo)) },
            text = { Text(stringResource(R.string.aggiornamenti_permesso_messaggio)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        chiediPermesso = false
                        tornaDalPermesso.launch(contesto.impostazioniOrigini())
                    }
                ) {
                    Text(stringResource(R.string.aggiornamenti_permesso_vai))
                }
            },
            dismissButton = {
                TextButton(onClick = { chiediPermesso = false }) {
                    Text(stringResource(R.string.azione_annulla))
                }
            }
        )
    }
}

/**
 * Il riquadro che annuncia la versione nuova.
 *
 * "Piu' tardi" c'e' apposta: un aggiornamento che si puo' solo accettare e' un
 * aggiornamento che si accetta per sbaglio mentre si cercava altro. Rimandare
 * non perde niente — il controllo automatico lo ritrova domani.
 */
@Composable
private fun Novita(
    versione: String,
    note: String,
    azione: String,
    onAzione: () -> Unit,
    onDopo: () -> Unit
) {
    Column(Modifier.padding(16.dp)) {
        Text(
            stringResource(R.string.aggiornamenti_disponibile, versione),
            style = MaterialTheme.typography.bodyLarge
        )
        if (note.isNotBlank()) {
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onDopo) {
                Text(stringResource(R.string.aggiornamenti_piu_tardi))
            }
            Button(onClick = onAzione, modifier = Modifier.padding(start = 8.dp)) {
                Text(azione)
            }
        }
    }
}

/**
 * La riga sotto "Cerca aggiornamenti".
 *
 * Di norma dice quale versione e' installata: e' l'informazione che serve
 * quando si scrive a qualcuno per dire che qualcosa non va, ed e' l'unico posto
 * dell'app in cui compare.
 */
@Composable
private fun sottotitoloDi(stato: StatoAggiornamenti): String = when (stato) {
    is StatoAggiornamenti.Controllo -> stringResource(R.string.aggiornamenti_in_corso)
    // Solo il versionName: il versionCode accanto ("1.4 (4)") e' il numero che
    // conta per Android, non per chi legge. Sono due numeri che dicono la stessa
    // cosa in due modi, e quello fra parentesi cresce da solo a ogni release
    // senza aggiungere niente a chi guarda la schermata.
    else -> stringResource(R.string.aggiornamenti_versione_installata, BuildConfig.VERSION_NAME)
}

/**
 * Gli stati che si raccontano in una riga e spariscono.
 *
 * Sta qui e non nel ViewModel perche' e' testo, e il testo sta in strings.xml
 * (regola 6): un ViewModel che leggesse le risorse avrebbe bisogno di un
 * Context, cioe' proprio di cio' che tenerlo fuori dalla UI serve a evitare.
 */
@Composable
private fun messaggioDi(stato: StatoAggiornamenti): String? = when (stato) {
    StatoAggiornamenti.GiaAggiornata -> stringResource(R.string.aggiornamenti_gia_aggiornata)
    is StatoAggiornamenti.Fallito -> stringResource(
        when (stato.motivo) {
            MotivoFallimento.RETE -> R.string.aggiornamenti_errore_rete
            MotivoFallimento.ANNUNCIO -> R.string.aggiornamenti_errore_annuncio
            MotivoFallimento.NON_SICURO -> R.string.aggiornamenti_errore_non_sicuro
            MotivoFallimento.IMPRONTA -> R.string.aggiornamenti_errore_impronta
        }
    )
    else -> null
}

/**
 * Quest'app puo' chiedere di installare pacchetti?
 *
 * Da Android 8 il permesso non e' piu' una casella unica di sistema: e'
 * concesso app per app, e va chiesto mandando l'utente in una schermata delle
 * impostazioni. Non esiste un modo di ottenerlo da dentro l'app, ed e' giusto
 * cosi': e' il permesso di installare software.
 */
private fun Context.puoInstallare(): Boolean = packageManager.canRequestPackageInstalls()

private fun Context.impostazioniOrigini(): Intent = Intent(
    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
    // Senza il "package:", la schermata che si apre e' l'elenco di tutte le
    // app invece della voce di questa, e l'utente deve cercarsela.
    Uri.parse("package:$packageName")
)

/**
 * Passa l'APK all'installer di sistema.
 *
 * Il file NON viene passato come `file://`: da Android 7 mandare a un'altra app
 * un percorso dentro casa nostra fa cadere l'app con FileUriExposedException.
 * Il FileProvider ne fa un `content://` e il flag di lettura vale solo per
 * quell'uri e per quella volta.
 *
 * `packageName` e non una stringa scritta a mano: in debug il pacchetto ha il
 * suffisso `.debug`, e un'authority sbagliata da' un errore che parla di
 * provider non trovato invece che di aggiornamenti.
 */
private fun Context.apriInstaller(apk: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.aggiornamenti", apk)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // L'installer e' un'altra applicazione: senza questo flag il sistema
        // si rifiuta di avviarlo da un Context che non e' un'Activity.
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startActivity(intent)
}
