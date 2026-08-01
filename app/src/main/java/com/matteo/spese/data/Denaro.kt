package com.matteo.spese.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

private val formatoEuro: NumberFormat = NumberFormat.getCurrencyInstance(Locale.ITALY)

/** 1234 -> "12,34 €" */
fun Long.formattaEuro(): String =
    formatoEuro.format(BigDecimal(this).movePointLeft(2))

/**
 * Converte quello che l'utente digita in centesimi.
 *
 * Accetta sia "12,50" sia "12.50", ignora spazi e il simbolo dell'euro.
 * Restituisce null se il testo non e' un importo valido: il chiamante decide
 * cosa fare (qui: disabilitare il pulsante Salva).
 *
 * Il passaggio da testo a centesimi avviene con BigDecimal e non con toDouble()
 * proprio per il motivo spiegato in Spesa.kt.
 */
fun parseImportoInCentesimi(testo: String): Long? {
    val pulito = testo.trim()
        .replace("€", "")
        .replace(" ", "")
        .replace(',', '.')

    if (pulito.isEmpty()) return null

    val valore = pulito.toBigDecimalOrNull() ?: return null
    if (valore < BigDecimal.ZERO) return null

    return valore
        .setScale(2, RoundingMode.HALF_UP)
        .movePointRight(2)
        .longValueExact()
}
