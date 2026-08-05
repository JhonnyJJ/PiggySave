package com.matteo.spese.data

/**
 * Leggere e scrivere CSV, senza sapere niente di spese.
 *
 * Sembra un formato banale e non lo e': un CSV scritto a mano con
 * `campi.joinToString(",")` si rompe la prima volta che qualcuno mette una
 * virgola in una nota, e il file si apre storto senza dare errore. Le regole
 * vere (quelle dell'RFC 4180) sono tre e stanno tutte qui sotto.
 *
 * Il separatore in lettura non e' fissato: si indovina. Un CSV esportato da un
 * telefono italiano usa spesso il punto e virgola, perche' la virgola li' e'
 * il separatore dei decimali, e rifiutarlo vorrebbe dire rifiutare meta' dei
 * file veri.
 */

/** Il separatore che si usa scrivendo: la virgola, che e' quello standard. */
const val SEPARATORE_CSV = ','

/**
 * Un campo diventa "fra virgolette" solo se ne ha bisogno, cioe' se contiene il
 * separatore, delle virgolette o un a capo. Le virgolette dentro si raddoppiano:
 * e' cosi' che l'RFC dice di scriverle, ed e' cio' che Excel si aspetta.
 */
fun campoCsv(valore: String, separatore: Char = SEPARATORE_CSV): String {
    val vaProtetto = valore.any { it == separatore || it == '"' || it == '\n' || it == '\r' }
    if (!vaProtetto) return valore
    return '"' + valore.replace("\"", "\"\"") + '"'
}

/** Una riga di CSV, gia' protetta campo per campo. */
fun rigaCsv(campi: List<String>, separatore: Char = SEPARATORE_CSV): String =
    campi.joinToString(separatore.toString()) { campoCsv(it, separatore) }

/**
 * Qual e' il separatore di questo file.
 *
 * Si guarda solo la prima riga e si conta: vince quello che compare di piu' fra
 * virgola, punto e virgola e tabulazione. Contare su tutto il file sarebbe piu'
 * lento e non piu' giusto — se l'intestazione non lo contiene, non lo contiene.
 * A parita' vince la virgola, che e' lo standard.
 */
fun separatoreDi(testo: String): Char {
    val prima = testo.lineSequence().firstOrNull { it.isNotBlank() } ?: return SEPARATORE_CSV
    // Le virgolette vanno saltate: un separatore dentro un campo protetto non
    // e' un separatore, ed e' proprio il caso che farebbe sbagliare il conto.
    var dentroVirgolette = false
    val conteggi = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
    for (c in prima) {
        when {
            c == '"' -> dentroVirgolette = !dentroVirgolette
            !dentroVirgolette && c in conteggi -> conteggi[c] = conteggi.getValue(c) + 1
        }
    }
    val massimo = conteggi.values.max()
    if (massimo == 0) return SEPARATORE_CSV
    // A parita' vince la virgola, che e' lo standard.
    return if (conteggi.getValue(',') == massimo) ','
    else conteggi.entries.first { it.value == massimo }.key
}

/**
 * Da testo a righe di campi.
 *
 * Un a capo dentro un campo protetto NON separa due righe: e' il motivo per cui
 * questo non si puo' scrivere con `testo.split("\n")` e poi `split(",")`. Una
 * nota su due righe manderebbe fuori sincrono tutto il resto del file.
 *
 * Le righe completamente vuote spariscono: le lasciano dietro quasi tutti gli
 * esportatori, in fondo al file, e non significano niente.
 */
fun leggiCsv(testo: String, separatore: Char = separatoreDi(testo)): List<List<String>> {
    val righe = mutableListOf<List<String>>()
    var campi = mutableListOf<String>()
    val campo = StringBuilder()
    var dentroVirgolette = false
    var i = 0

    // Il BOM che Excel mette in testa ai suoi UTF-8. Se resta attaccato, la
    // prima intestazione non combacia mai e il file sembra avere colonne
    // sconosciute — per un carattere invisibile.
    val t = testo.removePrefix("﻿")

    fun chiudiRiga() {
        campi.add(campo.toString())
        campo.clear()
        if (campi.any { it.isNotBlank() }) righe.add(campi)
        campi = mutableListOf()
    }

    while (i < t.length) {
        val c = t[i]
        when {
            dentroVirgolette && c == '"' && i + 1 < t.length && t[i + 1] == '"' -> {
                campo.append('"'); i++
            }
            c == '"' -> dentroVirgolette = !dentroVirgolette
            !dentroVirgolette && c == separatore -> {
                campi.add(campo.toString()); campo.clear()
            }
            !dentroVirgolette && (c == '\n' || c == '\r') -> {
                // \r\n conta per un a capo solo, non due.
                if (c == '\r' && i + 1 < t.length && t[i + 1] == '\n') i++
                chiudiRiga()
            }
            else -> campo.append(c)
        }
        i++
    }
    if (campo.isNotEmpty() || campi.isNotEmpty()) chiudiRiga()

    return righe
}
