package com.matteo.spese.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAO = Data Access Object. Tu dichiari solo le firme dei metodi e la query SQL:
 * il codice che le implementa lo scrive Room durante la compilazione (via KSP).
 *
 * Le query che restituiscono Flow sono "osservabili": quando una riga della
 * tabella cambia, Room riemette automaticamente la lista aggiornata e la UI
 * si ridisegna da sola. Non devi mai ricaricare i dati a mano.
 */
@Dao
interface MovimentoDao {

    @Query("SELECT * FROM movimenti ORDER BY data DESC, id DESC")
    fun osservaTutti(): Flow<List<Movimento>>

    @Insert
    suspend fun inserisci(movimento: Movimento)

    /**
     * Riscrive la riga con lo stesso id.
     *
     * Room la riconosce dalla chiave primaria: passare un movimento con id 0
     * non aggiornerebbe niente e non darebbe nessun errore, il che e' il modo
     * piu' silenzioso possibile di perdere una modifica.
     */
    @Update
    suspend fun aggiorna(movimento: Movimento)

    @Delete
    suspend fun elimina(movimento: Movimento)
}
