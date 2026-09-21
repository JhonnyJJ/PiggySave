package com.matteo.spese.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.Conto

/**
 * La fila dei conti in un form: da dove escono, o dove entrano, questi soldi.
 *
 * Chip come le categorie, e non un menu a tendina: i conti sono pochi, e
 * vederli tutti insieme permette di cambiare con un tocco solo invece che
 * con due. Con un conto solo la fila non compare proprio (lo decide chi
 * chiama): una scelta con una sola risposta e' un campo in piu' da leggere.
 */
@Composable
fun SceltaConto(
    conti: List<Conto>,
    scelto: Long,
    onScelta: (Long) -> Unit,
    /** "Conto" di solito; "Da" e "A" nei trasferimenti, che ne hanno due. */
    etichetta: Int = R.string.campo_conto
) {
    val scuro = sfondoScuro()

    Spacer(Modifier.height(16.dp))
    Text(stringResource(etichetta), style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(8.dp))

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        conti.forEach { conto ->
            val colore = Color(conto.coloreArgb).adattaA(scuro)
            FilterChip(
                selected = conto.id == scelto,
                onClick = { onScelta(conto.id) },
                label = { Text(conto.nome) },
                leadingIcon = {
                    Icon(
                        iconaDi(conto.icona),
                        contentDescription = null,
                        tint = colore,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colore.copy(alpha = 0.20f)
                )
            )
        }
    }
}

/**
 * I conti fra cui scegliere in un form: quelli in uso, piu' quello attuale se
 * e' stato archiviato.
 *
 * Il secondo caso e' la modifica di una vecchia operazione dei contanti dopo
 * aver archiviato i contanti. Senza, nessun chip risulterebbe selezionato, e
 * salvando per correggere la nota l'operazione cambierebbe conto senza che
 * nessuno l'abbia chiesto.
 */
internal fun contiPerIlForm(attivi: List<Conto>, vararg attuali: Conto?): List<Conto> =
    // vararg perche' un trasferimento ne ha due, e tutti e due possono essere
    // stati archiviati dopo.
    attivi + attuali.filterNotNull().filter { attuale -> attivi.none { it.id == attuale.id } }
        .distinctBy { it.id }
