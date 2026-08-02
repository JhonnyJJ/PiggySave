package com.matteo.spese.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import com.matteo.spese.R
import com.matteo.spese.data.Categoria
import com.matteo.spese.data.parseImportoInCentesimi
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoData = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALY)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AggiungiSpesaSheet(
    onChiudi: () -> Unit,
    onSalva: (centesimi: Long, categoria: Categoria, nota: String, data: Long) -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // rememberSaveable e non remember: se ruoti il telefono col form aperto,
    // quello che hai gia' digitato non va perso.
    var importo by rememberSaveable { mutableStateOf("") }
    var nota by rememberSaveable { mutableStateOf("") }
    var categoria by rememberSaveable { mutableStateOf(Categoria.SPESA) }
    var dataMillis by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var calendarioAperto by rememberSaveable { mutableStateOf(false) }

    // Il pulsante Salva resta spento finche' l'importo non e' valido e > 0.
    val centesimi = parseImportoInCentesimi(importo)
    val puoSalvare = centesimi != null && centesimi > 0

    val dataScelta = remember(dataMillis) {
        Instant.ofEpochMilli(dataMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                stringResource(R.string.nuova_spesa),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = importo,
                onValueChange = { importo = it },
                label = { Text(stringResource(R.string.campo_importo)) },
                suffix = { Text(stringResource(R.string.simbolo_euro)) },
                singleLine = true,
                // Fa comparire il tastierino numerico invece della tastiera intera.
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = importo.isNotBlank() && centesimi == null,
                supportingText = {
                    if (importo.isNotBlank() && centesimi == null) {
                        Text(stringResource(R.string.importo_non_valido))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.campo_categoria),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Categoria.entries.forEach { c ->
                    FilterChip(
                        selected = categoria == c,
                        onClick = { categoria = c },
                        label = { Text(stringResource(c.etichetta)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.colore.copy(alpha = 0.20f)
                        )
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = nota,
                onValueChange = { nota = it },
                label = { Text(stringResource(R.string.campo_nota)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            TextButton(onClick = { calendarioAperto = true }) {
                Text(stringResource(R.string.data_scelta, dataScelta.format(formatoData)))
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { onSalva(centesimi!!, categoria, nota, dataMillis) },
                enabled = puoSalvare,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.azione_salva))
            }
        }
    }

    if (calendarioAperto) {
        val statoCalendario = rememberDatePickerState(
            initialSelectedDateMillis = dataMillis,
            // Nessuno registra spese future: le date successive a oggi
            // restano visibili ma non selezionabili.
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val giorno = Instant.ofEpochMilli(utcTimeMillis)
                        .atZone(ZoneId.of("UTC"))
                        .toLocalDate()
                    return !giorno.isAfter(LocalDate.now())
                }

                override fun isSelectableYear(year: Int): Boolean =
                    year <= LocalDate.now().year
            }
        )

        DatePickerDialog(
            onDismissRequest = { calendarioAperto = false },
            confirmButton = {
                TextButton(onClick = {
                    statoCalendario.selectedDateMillis?.let { scelto ->
                        // Il DatePicker restituisce mezzanotte UTC. Lo riconverto
                        // alla data locale, altrimenti chi sta in fuso orario
                        // negativo si vedrebbe la spesa registrata il giorno prima.
                        val giorno = Instant.ofEpochMilli(scelto)
                            .atZone(ZoneId.of("UTC"))
                            .toLocalDate()
                        dataMillis = giorno
                            .atStartOfDay(ZoneId.systemDefault())
                            .toInstant()
                            .toEpochMilli()
                    }
                    calendarioAperto = false
                }) { Text(stringResource(R.string.azione_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { calendarioAperto = false }) {
                    Text(stringResource(R.string.azione_annulla))
                }
            }
        ) {
            DatePicker(state = statoCalendario)
        }
    }
}
