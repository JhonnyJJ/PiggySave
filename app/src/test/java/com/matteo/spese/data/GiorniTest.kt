package com.matteo.spese.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Le conversioni fra un giorno e i millisecondi.
 *
 * Esistono per un difetto vero: il form diceva «Data: 5 agosto» e il calendario
 * apriva col 4 selezionato. Il motivo era che gli veniva passata la mezzanotte
 * **locale** mentre lui legge i millisecondi come mezzanotte **UTC**, e a Roma
 * in agosto le due cose distano due ore, cioe' un giorno intero se si parte da
 * mezzanotte.
 *
 * Non si vedeva sull'emulatore, che sta su GMT: li' le due sponde coincidono e
 * qualunque confusione fra le due passa inosservata. Per questo i test qui
 * sotto **nominano il fuso** invece di usare quello di sistema: un test che gira
 * su GMT non puo' accorgersi di un errore che esiste solo fuori da GMT.
 */
class GiorniTest {

    private val roma = ZoneId.of("Europe/Rome")
    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun `un giorno salvato e riletto e' lo stesso giorno`() {
        val giorno = LocalDate.of(2026, 8, 5)

        assertEquals(giorno, giorno.aMezzanotteLocale(roma).giornoLocale(roma))
        assertEquals(giorno, giorno.aMezzanotteLocale(newYork).giornoLocale(newYork))
    }

    @Test
    fun `il giro attraverso il calendario non perde un giorno`() {
        val giorno = LocalDate.of(2026, 8, 5)

        // E' il giro che faceva perdere un giorno: giorno -> calendario ->
        // giorno. Sbagliando sponda, a Roma tornava il 4.
        assertEquals(giorno, giorno.perIlCalendario().giornoDalCalendario())
    }

    @Test
    fun `mezzanotte locale e mezzanotte UTC non sono lo stesso istante`() {
        val giorno = LocalDate.of(2026, 8, 5)

        // Il cuore del difetto, scritto come numero: a Roma in agosto la
        // mezzanotte locale e' due ore PRIMA di quella UTC, quindi passata al
        // calendario come se fosse UTC cade nel giorno prima.
        val locale = giorno.aMezzanotteLocale(roma)
        val utc = giorno.perIlCalendario()
        assertEquals(-2 * 60 * 60 * 1000L, locale - utc)
        assertEquals(LocalDate.of(2026, 8, 4), locale.giornoDalCalendario())
    }

    @Test
    fun `a ovest di Greenwich lo sbaglio va nell'altro verso`() {
        val giorno = LocalDate.of(2026, 8, 5)

        // A New York la mezzanotte locale e' DOPO quella UTC, quindi lo stesso
        // errore non sposta il giorno: e' il motivo per cui un difetto del
        // genere si vede solo da certi fusi, e mai da quello sbagliato.
        val locale = giorno.aMezzanotteLocale(newYork)
        assertEquals(giorno, locale.giornoDalCalendario())
    }

    @Test
    fun `l'ora legale non sposta il giorno`() {
        // 29 marzo 2026: la notte in cui in Italia le lancette vanno avanti, e
        // la mezzanotte locale esiste ma il giorno dura 23 ore.
        val cambio = LocalDate.of(2026, 3, 29)
        assertEquals(cambio, cambio.aMezzanotteLocale(roma).giornoLocale(roma))

        // 25 ottobre 2026: quella in cui tornano indietro e le 02:00 capitano
        // due volte. Anche qui il giorno deve restare quello.
        val ritorno = LocalDate.of(2026, 10, 25)
        assertEquals(ritorno, ritorno.aMezzanotteLocale(roma).giornoLocale(roma))
    }
}
