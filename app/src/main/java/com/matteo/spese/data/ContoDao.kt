package com.matteo.spese.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContoDao {

    @Query("SELECT * FROM conti ORDER BY ordine, id")
    fun osservaTutti(): Flow<List<Conto>>

    @Insert
    suspend fun inserisci(conto: Conto): Long

    @Update
    suspend fun aggiorna(conto: Conto)

    /**
     * Cambia il solo saldo iniziale, senza passare dall'entita' intera.
     *
     * Chi lo chiama (le impostazioni, l'import da Monefy, il trasloco dalle
     * vecchie preferenze) conosce l'id e il numero, non il resto del conto:
     * con `aggiorna` dovrebbe prima rileggerlo, e fra la lettura e la scrittura
     * potrebbe sovrascrivere un nome appena cambiato.
     */
    @Query("UPDATE conti SET saldoInizialeCentesimi = :centesimi WHERE id = :id")
    suspend fun impostaSaldoIniziale(id: Long, centesimi: Long)

    /**
     * Fallisce se il conto ha ancora delle operazioni o delle ricorrenze: la
     * foreign key e' ON DELETE RESTRICT apposta (vedi Movimento.contoId).
     */
    @Delete
    suspend fun elimina(conto: Conto)
}
