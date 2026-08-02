package com.matteo.spese.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoriaDao {

    @Query("SELECT * FROM categorie ORDER BY ordine, id")
    fun osservaTutte(): Flow<List<Categoria>>

    /** Restituisce l'id assegnato: serve per selezionare subito la categoria appena creata. */
    @Insert
    suspend fun inserisci(categoria: Categoria): Long

    @Update
    suspend fun aggiorna(categoria: Categoria)

    @Delete
    suspend fun elimina(categoria: Categoria)
}
