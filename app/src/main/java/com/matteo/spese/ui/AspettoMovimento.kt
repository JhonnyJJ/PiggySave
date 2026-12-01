package com.matteo.spese.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.matteo.spese.R
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.formattaEuro
import kotlin.math.abs

/*
 * Come si presenta un'operazione: il nome, l'icona, l'importo col suo segno.
 *
 * Stava ripetuto nella riga dello storico, nella tendina e nel dettaglio, ogni
 * volta come un `if (entrata) ... else ...`. Con i trasferimenti quel "else"
 * sarebbe diventato "uscita" in tre posti diversi. Qui ogni decisione e' un
 * `when` sul tipo, e un tipo nuovo non compila finche' non gli si da' un
 * aspetto.
 */

/** Il nome della riga: la categoria, "Accredito", o da dove a dove. */
@Composable
fun titoloDi(voce: VoceMovimento): String = when (voce.movimento.tipo) {
    Tipo.TRASFERIMENTO -> stringResource(
        R.string.trasferimento_da_a,
        voce.conto?.nome.orEmpty(),
        voce.contoDestinazione?.nome.orEmpty()
    )
    Tipo.ENTRATA -> voce.categoria?.nome ?: stringResource(R.string.azione_accredito)
    Tipo.USCITA -> voce.categoria?.nome ?: stringResource(R.string.senza_categoria)
    Tipo.RETTIFICA -> stringResource(R.string.rettifica)
}

fun iconaDi(voce: VoceMovimento): ImageVector = when (voce.movimento.tipo) {
    Tipo.TRASFERIMENTO -> Icons.Default.SwapHoriz
    Tipo.ENTRATA -> Icons.Default.Add
    Tipo.USCITA -> iconaDi(voce.categoria?.icona ?: "")
    Tipo.RETTIFICA -> ICONA_RETTIFICA
}

/**
 * La bilancia: e' "far tornare i conti". Sta in una costante perche' la usano
 * anche il gruppo nell'elenco per categoria e il pulsante del conto, e sono la
 * stessa cosa vista da tre parti.
 */
val ICONA_RETTIFICA: ImageVector get() = Icons.Default.Balance

/**
 * Il colore dell'icona: quello della categoria se c'e', altrimenti uno neutro
 * del tema. Un trasferimento non ha categoria e non ne prende una in prestito:
 * colorarlo come un conto direbbe "questo e' dei contanti", mentre e' di due.
 */
@Composable
fun coloreIconaDi(voce: VoceMovimento): Color =
    voce.categoria?.coloreSu(sfondoScuro()) ?: MaterialTheme.colorScheme.onSurfaceVariant

/**
 * L'importo scritto con il segno di chi guarda (vedi VoceMovimento.segno):
 * "+ 50,00 €" sui contanti, "− 50,00 €" sulla carta, "50,00 €" su tutti.
 */
@Composable
fun importoDi(voce: VoceMovimento): String {
    // abs(): l'importo di una rettifica ha gia' il suo segno (vedi
    // Movimento.importoCentesimi), e il segno qui lo mette `segno`. Senza,
    // una rettifica in meno si leggerebbe "- -38,00 €".
    val cifra = abs(voce.movimento.importoCentesimi).formattaEuro()
    return when {
        voce.segno > 0 -> stringResource(R.string.importo_accredito, cifra)
        voce.segno < 0 -> stringResource(R.string.importo_addebito, cifra)
        else -> cifra
    }
}

/** Il colore dell'importo: evidenziato solo quando entrano soldi. */
@Composable
fun coloreImportoDi(voce: VoceMovimento): Color =
    if (voce.segno > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
