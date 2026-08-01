package com.matteo.spese.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.matteo.spese.data.AppDatabase
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.Spesa
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Tutto quello che la schermata deve disegnare, in un oggetto solo.
 * La UI legge questo e nient'altro: non fa calcoli, non tocca il database.
 */
data class StatoSpese(
    val spese: List<Spesa> = emptyList(),
    val totaleMeseCentesimi: Long = 0,
    val totaliPerCategoria: List<Pair<Categoria, Long>> = emptyList()
)

/**
 * Il ViewModel sopravvive alla rotazione dello schermo e ai cambi di
 * configurazione: se tenessi questi dati dentro l'Activity, ruotando il
 * telefono perderesti tutto.
 */
class SpeseViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.get(application).spesaDao()

    val stato: StateFlow<StatoSpese> = dao.osservaTutte()
        .map { lista -> calcola(lista) }
        .stateIn(
            scope = viewModelScope,
            // Smette di osservare il DB 5 secondi dopo che la UI sparisce.
            // Se l'utente torna subito (o ruota lo schermo) non si ricarica nulla.
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StatoSpese()
        )

    private fun calcola(lista: List<Spesa>): StatoSpese {
        val meseCorrente = YearMonth.now()
        val zona = ZoneId.systemDefault()

        val delMese = lista.filter { spesa ->
            val giorno = Instant.ofEpochMilli(spesa.data).atZone(zona).toLocalDate()
            YearMonth.from(giorno) == meseCorrente
        }

        return StatoSpese(
            spese = lista,
            totaleMeseCentesimi = delMese.sumOf { it.importoCentesimi },
            totaliPerCategoria = delMese
                .groupBy { it.categoria }
                .map { (categoria, spese) -> categoria to spese.sumOf { it.importoCentesimi } }
                .sortedByDescending { it.second }
        )
    }

    fun aggiungi(importoCentesimi: Long, categoria: Categoria, nota: String, data: Long) {
        viewModelScope.launch {
            dao.inserisci(
                Spesa(
                    importoCentesimi = importoCentesimi,
                    categoria = categoria,
                    nota = nota.trim(),
                    data = data
                )
            )
        }
    }

    fun elimina(spesa: Spesa) {
        viewModelScope.launch { dao.elimina(spesa) }
    }
}
