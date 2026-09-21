package com.matteo.spese.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Test delle preferenze, sulla JVM del PC.
 *
 * Sono possibili perche' Impostazioni si fa passare il DataStore dall'esterno
 * invece di aprirselo da un Context: qui gliene diamo uno che scrive in una
 * cartella temporanea, cancellata a fine test.
 *
 * ATTENZIONE, limite del PC e non dell'app: ogni test puo' scrivere UNA VOLTA
 * SOLA. Per non lasciare mai un file mezzo scritto, DataStore scrive di fianco
 * un `.tmp` e poi lo rinomina sopra l'originale; su Linux (cioe' su Android)
 * rinominare sovrascrive, su Windows File.renameTo fallisce se la destinazione
 * esiste gia'. Quindi la seconda scrittura sullo stesso file esplode con un
 * "Unable to rename", ma solo qui: sul telefono non succede.
 */
class ImpostazioniTest {

    @get:Rule
    val cartella = TemporaryFolder()

    // Un DataStore vuole uno scope suo, che vive quanto il file. Dispatchers.IO
    // e non il dispatcher del test: qui si scrive davvero su disco, e a tempo
    // virtuale l'attesa non finirebbe mai.
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun chiudi() {
        scope.cancel()
    }

    @Test
    fun `alla prima installazione il tema segue il sistema`() = runTest {
        val impostazioni = Impostazioni(archivio())

        // Il valore predefinito conta: e' quello che vede chi non ha mai aperto
        // le impostazioni, cioe' quasi tutti.
        assertEquals(TemaScelto.SISTEMA, impostazioni.tema.first())
    }

    @Test
    fun `la scelta dell'utente viene riletta uguale`() = runTest {
        val store = archivio()
        Impostazioni(store).impostaTema(TemaScelto.SCURO)

        // Rileggiamo da un'istanza nuova, non da quella che ha scritto: e' il
        // giro che fa l'app quando viene chiusa e riaperta, ed e' l'unico modo
        // di accorgersi se il valore fosse rimasto solo in memoria.
        assertEquals(TemaScelto.SCURO, Impostazioni(store).tema.first())
    }

    // Manca di proposito un test tipo "l'ultima scelta vince": richiederebbe due
    // scritture di fila, che su Windows non arrivano in fondo (vedi la nota in
    // cima). Sostituirlo con un secondo cambio di tema fa fallire la build.

    @Test
    fun `un valore salvato che non esiste piu' non fa cadere l'app`() = runTest {
        val store = archivio()
        // Cosa succede se un domani si rinomina un valore di TemaScelto: le
        // installazioni gia' in giro si ritrovano su disco una stringa che non
        // corrisponde piu' a niente. TemaScelto.valueOf() lancerebbe, e
        // l'eccezione arriverebbe durante la lettura che tiene a schermo la
        // schermata d'avvio: l'app non partirebbe piu'.
        store.edit { it[stringPreferencesKey("tema")] = "FLUORESCENTE" }

        assertEquals(TemaScelto.SISTEMA, Impostazioni(store).tema.first())
    }

    @Test
    fun `senza un vecchio saldo iniziale non c'e' niente da traslocare`() = runTest {
        // null e non zero: zero sarebbe un saldo da scrivere sul conto, e
        // riscriverlo a ogni avvio cancellerebbe quello impostato li'.
        assertEquals(null, Impostazioni(archivio()).vecchioSaldoIniziale())
    }

    @Test
    fun `il saldo iniziale delle versioni vecchie si ritrova con la sua chiave`() = runTest {
        val store = archivio()
        // Scritto a mano, con la chiave com'era, e non con un metodo di
        // Impostazioni: e' il file che si ritrova in tasca chi aggiorna, e se
        // un giorno la chiave cambiasse nome quel numero andrebbe perso.
        store.edit { it[longPreferencesKey("saldo_iniziale")] = -12_345L }

        assertEquals(-12_345L, Impostazioni(store).vecchioSaldoIniziale())
    }

    /**
     * Il file deve finire in `.preferences_pb`: DataStore lo pretende e lancia
     * se l'estensione e' un'altra. Non lo creiamo noi, ci pensa lui.
     */
    private fun archivio(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) {
            File(cartella.root, "impostazioni.preferences_pb")
        }
}
