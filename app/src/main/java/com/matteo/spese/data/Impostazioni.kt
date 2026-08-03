package com.matteo.spese.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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

    val tema: Flow<TemaScelto> = store.data
        // Se il file e' illeggibile (disco pieno, contenuto corrotto) DataStore
        // fa cadere il flusso con una IOException. Senza questo ramo l'app
        // resterebbe per sempre sulla schermata d'avvio ad aspettare un valore
        // che non arrivera' mai: vedi la condizione in MainActivity.
        .catch { errore ->
            if (errore is IOException) emit(emptyPreferences()) else throw errore
        }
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

    companion object {
        private val CHIAVE_TEMA = stringPreferencesKey("tema")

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
