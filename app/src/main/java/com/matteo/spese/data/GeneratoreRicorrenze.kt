package com.matteo.spese.data

import java.time.LocalDate
import java.time.ZoneId

/**
 * Quante scadenze arretrate si generano al massimo in un colpo solo.
 *
 * Serve un tetto perche' `prossimoGiorno` puo' essere in un passato remoto: una
 * regola settimanale con partenza sbagliata al 2015 genererebbe seicento
 * operazioni e l'app resterebbe ferma sulla schermata d'avvio a scriverle. Con
 * il tetto ne scrive un pezzo e riprende alla prossima apertura, senza mai
 * bloccarsi ne' perdere scadenze.
 */
private const val MASSIMO_PER_VOLTA = 120

/**
 * Trasforma in operazioni vere le ricorrenze scadute.
 *
 * Il punto delicato di tutta la funzione e' non registrare due volte la stessa
 * scadenza. Non ci si arriva "stando attenti": ci si arriva facendo in modo che
 * la stessa scadenza non possa essere vista due volte. Il meccanismo e'
 * `prossimoGiorno` sulla regola, che avanza insieme all'inserimento dentro una
 * transazione: dopo che una scadenza e' stata generata, per il database non e'
 * piu' scaduta, e riaprire l'app non la ritrova.
 *
 * Riceve il giorno dall'esterno invece di leggere l'orologio, cosi' i test
 * possono fingere che sia passato un anno.
 */
class GeneratoreRicorrenze(
    private val ricorrenzaDao: RicorrenzaDao,
    private val movimentoDao: MovimentoDao,
    private val inTransazione: InTransazione,
    private val zona: ZoneId = ZoneId.systemDefault()
) {

    /**
     * @return quante operazioni sono state registrate. Serve ai test e a poterlo
     *         dire all'utente, visto che il saldo gli cambia sotto gli occhi.
     */
    suspend fun generaFinoA(oggi: LocalDate): Int {
        var generate = 0

        ricorrenzaDao.scaduteAl(oggi.toEpochDay()).forEach { regola ->
            var corrente = regola
            var giorno = LocalDate.ofEpochDay(corrente.prossimoGiorno)
            var quante = 0

            while (!giorno.isAfter(oggi) && quante < MASSIMO_PER_VOLTA) {
                val prossimo = corrente.frequenza.prossimaDopo(giorno)
                val avanzata = corrente.copy(prossimoGiorno = prossimo.toEpochDay())

                // Le due scritture insieme: o tutte e due o nessuna. Se qui in
                // mezzo il processo venisse ucciso, alla riapertura la scadenza
                // risulterebbe ancora da fare e verrebbe registrata due volte.
                inTransazione {
                    movimentoDao.inserisci(
                        Movimento(
                            importoCentesimi = corrente.importoCentesimi,
                            tipo = corrente.tipo,
                            // Come in registra(): un accredito non porta con se'
                            // una categoria di spesa, o falserebbe il grafico.
                            categoriaId = if (corrente.tipo == Tipo.USCITA) {
                                corrente.categoriaId
                            } else {
                                null
                            },
                            nota = corrente.nota,
                            // Mezzogiorno e non mezzanotte: l'operazione deve
                            // cadere nel suo giorno anche se il fuso cambia di
                            // un'ora avanti o indietro.
                            data = giorno.atTime(12, 0)
                                .atZone(zona)
                                .toInstant()
                                .toEpochMilli(),
                            // Cosi' il dettaglio puo' dire da dove viene: un
                            // addebito comparso da solo, senza questa riga,
                            // sarebbe indistinguibile da uno scritto a mano.
                            ricorrenzaId = corrente.id,
                            // Esplicito, non lasciato al default: il default e'
                            // il conto principale, e l'affitto pagato dalla
                            // carta deve finire sulla carta.
                            contoId = corrente.contoId
                        )
                    )
                    ricorrenzaDao.aggiorna(avanzata)
                }

                corrente = avanzata
                giorno = prossimo
                quante++
                generate++
            }
        }

        return generate
    }
}
