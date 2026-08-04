package com.matteo.spese.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Le due sponde su cui una data attraversa l'app, e le quattro conversioni che
 * servono a passarle senza perdere un giorno per strada.
 *
 * **Nel database** un'operazione porta un istante in millisecondi, e il giorno a
 * cui appartiene e' quello del **fuso locale**: e' cosi' che deve essere, perche'
 * "la spesa di martedi'" vuol dire martedi' dove sta chi l'ha fatta.
 *
 * **Nel DatePicker di Material** invece i millisecondi sono sempre **mezzanotte
 * UTC**. Non e' una scelta di questo progetto, e' come e' fatto quel componente.
 *
 * Mescolare le due sponde costa esattamente un giorno, e solo per certi fusi.
 * E' successo davvero: il form diceva «Data: 5 agosto» e il calendario apriva
 * col 4 selezionato, perche' gli veniva passata la mezzanotte **locale** (che a
 * Roma, in agosto, e' le 22 del giorno prima in UTC) e lui la leggeva come UTC.
 * Confermando senza toccare niente, l'operazione slittava indietro di un giorno.
 *
 * Non si vedeva sull'emulatore perche' quello sta su GMT, dove le due sponde
 * coincidono. Si vede solo con un fuso diverso da zero:
 * `adb shell service call alarm 3 s16 Europe/Rome`.
 */

/** Come si salva un giorno: la sua mezzanotte nel fuso di chi usa l'app. */
fun LocalDate.aMezzanotteLocale(zona: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zona).toInstant().toEpochMilli()

/** Come si rilegge: a quale giorno locale appartiene questo istante. */
fun Long.giornoLocale(zona: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zona).toLocalDate()

/** Come si passa un giorno al DatePicker: mezzanotte UTC, che e' cio' che si aspetta. */
fun LocalDate.perIlCalendario(): Long =
    atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli()

/** Come si legge la risposta del DatePicker: anche quella e' mezzanotte UTC. */
fun Long.giornoDalCalendario(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.of("UTC")).toLocalDate()
