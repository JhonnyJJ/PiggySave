package com.matteo.spese.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Un ContoDao in memoria, condiviso fra i test che hanno bisogno dei conti.
 *
 * `inUso` fa la parte della foreign key ON DELETE RESTRICT: eliminare un conto
 * a cui qualcosa punta ancora lancia, come farebbe SQLite. Senza, un test
 * direbbe di si' a del codice che sul telefono cade perche' toglie i conti
 * prima delle operazioni.
 */
class ContiFinti(
    iniziali: List<Conto> = listOf(contoDiPartenza()),
    private val inUso: (Long) -> Boolean = { false }
) : ContoDao {

    val righe = MutableStateFlow(iniziali)

    override fun osservaTutti(): Flow<List<Conto>> = righe

    /** Con un id gia' scritto lo tiene, con id 0 ne inventa uno: come Room. */
    override suspend fun inserisci(conto: Conto): Long {
        val id = if (conto.id != 0L) conto.id else (righe.value.maxOfOrNull { it.id } ?: 0L) + 1
        righe.update { it + conto.copy(id = id) }
        return id
    }

    override suspend fun aggiorna(conto: Conto) {
        righe.update { lista -> lista.map { if (it.id == conto.id) conto else it } }
    }

    override suspend fun impostaSaldoIniziale(id: Long, centesimi: Long) {
        righe.update { lista ->
            lista.map { if (it.id == id) it.copy(saldoInizialeCentesimi = centesimi) else it }
        }
    }

    override suspend fun elimina(conto: Conto) {
        check(!inUso(conto.id)) { "FOREIGN KEY constraint failed" }
        righe.update { lista -> lista.filterNot { it.id == conto.id } }
    }
}
