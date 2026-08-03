package com.matteo.spese.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RicorrenzaDao {

    @Query("SELECT * FROM ricorrenze ORDER BY prossimoGiorno, id")
    fun osservaTutte(): Flow<List<Ricorrenza>>

    /**
     * Le regole attive gia' scadute, lette una volta sola (non un Flow).
     *
     * Il generatore ha bisogno di una fotografia, non di un flusso: se osservasse
     * i cambiamenti, ogni operazione che genera lo farebbe ripartire.
     */
    @Query("SELECT * FROM ricorrenze WHERE attiva = 1 AND prossimoGiorno <= :giorno")
    suspend fun scaduteAl(giorno: Long): List<Ricorrenza>

    @Insert
    suspend fun inserisci(ricorrenza: Ricorrenza): Long

    @Update
    suspend fun aggiorna(ricorrenza: Ricorrenza)

    @Delete
    suspend fun elimina(ricorrenza: Ricorrenza)
}

/**
 * Eseguire un blocco dentro una transazione del database.
 *
 * Esiste come interfaccia, e non come chiamata diretta a Room, per due motivi.
 * Il generatore delle scadenze non deve conoscere Room, come tutto il resto che
 * si vuole poter provare sulla JVM; e nei test se ne passa una versione che
 * esegue e basta, senza database.
 *
 * A cosa serve la transazione: il generatore inserisce un'operazione E sposta
 * avanti la scadenza. Se l'app morisse fra le due cose, la scadenza resterebbe
 * indietro e alla riapertura la stessa operazione verrebbe registrata di nuovo.
 */
fun interface InTransazione {
    suspend operator fun invoke(blocco: suspend () -> Unit)
}
