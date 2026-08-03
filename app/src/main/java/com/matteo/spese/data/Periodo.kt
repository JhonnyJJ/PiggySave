package com.matteo.spese.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Su quale arco di tempo guardare le spese.
 *
 * Non finisce nel database: e' una scelta di lettura, non un dato. Vive nello
 * stato del ViewModel e riparte da MESE a ogni apertura, che e' il periodo su
 * cui la gente ragiona quando pensa "quanto ho speso".
 */
enum class Periodo {
    GIORNO,
    SETTIMANA,
    MESE,
    ANNO
}

/**
 * Il primo giorno del periodo che contiene `oggi`.
 *
 * La settimana comincia di lunedi': e' cosi' in Italia e in gran parte
 * d'Europa, mentre il default di molte librerie e' la domenica. Con la domenica
 * il "questa settimana" del lunedi' mattina conterrebbe il fine settimana
 * appena passato, che nessuno considera parte della settimana in corso.
 */
fun Periodo.inizioA(oggi: LocalDate): LocalDate = when (this) {
    Periodo.GIORNO -> oggi
    Periodo.SETTIMANA -> oggi.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    Periodo.MESE -> oggi.withDayOfMonth(1)
    Periodo.ANNO -> oggi.withDayOfYear(1)
}

/**
 * L'ultimo giorno del periodo che contiene `oggi`.
 *
 * Arriva alla fine del periodo e non si ferma a oggi. La differenza non si vede
 * — un'operazione non puo' avere una data futura, il calendario del form non la
 * fa scegliere e il generatore delle ricorrenze non va oltre oggi — ma
 * fermarsi a oggi renderebbe il risultato dipendente dall'ora in cui si guarda,
 * e i test darebbero esiti diversi a seconda del giorno del mese.
 *
 * "Questo mese" vuol dire il mese, non "il mese fino a stamattina".
 */
fun Periodo.fineA(oggi: LocalDate): LocalDate = when (this) {
    Periodo.GIORNO -> oggi
    Periodo.SETTIMANA -> oggi.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    Periodo.MESE -> oggi.with(TemporalAdjusters.lastDayOfMonth())
    Periodo.ANNO -> oggi.with(TemporalAdjusters.lastDayOfYear())
}

/** Se un giorno cade nel periodo che contiene `oggi`. */
fun Periodo.contiene(giorno: LocalDate, oggi: LocalDate): Boolean =
    !giorno.isBefore(inizioA(oggi)) && !giorno.isAfter(fineA(oggi))
