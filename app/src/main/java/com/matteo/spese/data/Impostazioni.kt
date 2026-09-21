package com.matteo.spese.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Quale tema vuole l'utente.
 *
 * SISTEMA non vuol dire "chiaro": vuol dire "decidilo tu guardando il telefono",
 * ed e' una risposta diversa a seconda dell'ora del giorno. Per questo sono tre
 * valori e non un Boolean.
 *
 * I nomi finiscono scritti tali e quali dentro il file delle preferenze:
 * rinominarne uno significa che le installazioni gia' in giro non lo
 * riconoscerebbero piu' e tornerebbero al valore predefinito.
 */
enum class TemaScelto { SISTEMA, CHIARO, SCURO }

/**
 * Le preferenze dell'utente, salvate su file accanto al database.
 *
 * Sta in `data` come Room: e' un altro posto in cui i dati si fermano. Non
 * conosce Compose ne' i testi da mostrare, che stanno in `ui` e in strings.xml.
 *
 * Riceve il DataStore dall'esterno invece di aprirselo da un Context, per lo
 * stesso motivo per cui il ViewModel riceve i DAO: cosi' si puo' provare sulla
 * JVM puntandolo a un file temporaneo, senza un telefono acceso.
 */
class Impostazioni(private val store: DataStore<Preferences>) {

    /**
     * Il file, gia' protetto dagli errori di lettura.
     *
     * Se il file e' illeggibile (disco pieno, contenuto corrotto) DataStore fa
     * cadere il flusso con una IOException. Senza questo ramo l'app resterebbe
     * per sempre sulla schermata d'avvio ad aspettare un tema che non arrivera'
     * mai: vedi la condizione in MainActivity.
     *
     * Sta qui in un punto solo e non ripetuto a ogni preferenza perche' vale per
     * tutte: una preferenza nuova che si scordasse il `catch` riporterebbe
     * indietro quel guasto, e lo riporterebbe in un modo che si vede solo su un
     * telefono col disco pieno.
     */
    private val preferenze: Flow<Preferences> = store.data
        .catch { errore ->
            if (errore is IOException) emit(emptyPreferences()) else throw errore
        }

    val tema: Flow<TemaScelto> = preferenze
        .map { preferenze ->
            val salvato = preferenze[CHIAVE_TEMA]
            // valueOf lancia se il nome non esiste piu'. Puo' succedere davvero:
            // basta rinominare un valore dell'enum e le installazioni vecchie si
            // ritrovano in tasca una stringa che non significa piu' niente.
            TemaScelto.entries.firstOrNull { it.name == salvato } ?: TemaScelto.SISTEMA
        }

    suspend fun impostaTema(scelto: TemaScelto) {
        store.edit { preferenze -> preferenze[CHIAVE_TEMA] = scelto.name }
    }

    /**
     * Quando si e' guardato l'ultima volta se c'era una versione nuova, in
     * millisecondi dall'epoca. 0 = mai.
     *
     * Sta su file e non in memoria perche' deve valere fra un'apertura e
     * l'altra: e' proprio riaprendo l'app dieci volte in un pomeriggio che un
     * controllo "all'avvio" diventa dieci richieste di rete.
     *
     * E' un istante e non una data perche' il confronto e' "sono passate 24
     * ore", non "e' un altro giorno": con la data, aprire l'app alle 23:55 e
     * poi alle 00:05 farebbe due controlli a dieci minuti di distanza.
     */
    val ultimoControlloAggiornamenti: Flow<Long> = preferenze
        .map { preferenze -> preferenze[CHIAVE_ULTIMO_CONTROLLO] ?: 0L }

    suspend fun segnaControlloAggiornamenti(quando: Long) {
        store.edit { preferenze -> preferenze[CHIAVE_ULTIMO_CONTROLLO] = quando }
    }

    /**
     * Il saldo iniziale come lo salvavano le versioni fino alla 5 del database,
     * o `null` se non c'e' (mai impostato, o gia' traslocato).
     *
     * Non si scrive piu': adesso il saldo iniziale e' un campo del conto (vedi
     * Conto e `traslocaSaldoIniziale`). Resta la lettura, perche' chi aggiorna
     * l'app ha ancora il numero in questo file, e il nome della chiave va
     * tenuto identico o quel numero andrebbe perso.
     *
     * `null` e non zero come assenza: zero e' un saldo iniziale valido, e
     * confonderlo con "niente da traslocare" riscriverebbe a zero, a ogni
     * avvio, un saldo impostato nel frattempo sul conto.
     */
    suspend fun vecchioSaldoIniziale(): Long? = preferenze.first()[CHIAVE_SALDO_INIZIALE]

    suspend fun dimenticaVecchioSaldoIniziale() {
        store.edit { preferenze -> preferenze.remove(CHIAVE_SALDO_INIZIALE) }
    }

    companion object {
        private val CHIAVE_TEMA = stringPreferencesKey("tema")
        private val CHIAVE_ULTIMO_CONTROLLO = longPreferencesKey("ultimo_controllo_aggiornamenti")
        // Solo da leggere: vedi vecchioSaldoIniziale.
        private val CHIAVE_SALDO_INIZIALE = longPreferencesKey("saldo_iniziale")

        fun get(context: Context): Impostazioni =
            Impostazioni(context.applicationContext.fileImpostazioni)
    }
}

/**
 * Il file delle preferenze, uno solo per processo.
 *
 * Il delegato va dichiarato qui fuori, a livello di file, e non dentro una
 * classe: DataStore pretende che dello stesso file esista una sola istanza
 * viva, e aprirlo due volte lancia un'eccezione. Scritto cosi', il compilatore
 * rende impossibile sbagliarsi.
 */
private val Context.fileImpostazioni: DataStore<Preferences>
        by preferencesDataStore(name = "impostazioni")
