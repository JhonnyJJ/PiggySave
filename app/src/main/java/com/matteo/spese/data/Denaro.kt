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
 * Quante cifre puo' avere la parte intera dell'importo.
 *
 * Serve a due cose. La prima: in centesimi l'importo diventa 100 volte piu'
 * grande, e oltre i 18-19 caratteri non entra piu' in un Long. La seconda, meno
 * ovvia: "1e999999999" e' un BigDecimal perfettamente legittimo e costruirlo
 * costa nulla, ma normalizzarlo con setScale() proverebbe ad allocare un numero
 * da un miliardo di cifre. Per questo il controllo va fatto PRIMA di setScale.
 *
 * 15 cifre = fino a 999.999.999.999.999 €, cioe' mille miliardi di volte oltre
 * qualunque spesa vera, e resta un ordine di grandezza sotto il limite del Long.
 */
private const val MAX_CIFRE_INTERE = 15

/**
 * Converte quello che l'utente digita in centesimi.
 *
 * Accetta sia "12,50" sia "12.50", ignora spazi e il simbolo dell'euro.
 * Restituisce null se il testo non e' un importo valido: il chiamante decide
 * cosa fare (qui: disabilitare il pulsante Salva).
 *
 * Non lancia mai: viene chiamata a ogni carattere digitato, durante la
 * ricomposizione di Compose, dove un'eccezione fa cadere l'intera app.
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

    // precision() - scale() = numero di cifre prima della virgola.
    if (valore.precision() - valore.scale() > MAX_CIFRE_INTERE) return null

    return valore
        .setScale(2, RoundingMode.HALF_UP)
        .movePointRight(2)
        .longValueExact()
}
