package com.matteo.spese.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.matteo.spese.R
import com.matteo.spese.data.Tipo
import com.matteo.spese.data.siModificaDalForm
import com.matteo.spese.data.formattaEuro
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val formatoCompleto =
    DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALY)

/**
 * Cosa c'e' dietro una riga dell'elenco, e cosa ci si puo' fare.
 *
 * Esiste per due motivi che si tengono insieme. Il primo: la riga mostra
 * categoria, nota e importo, ma non la data per esteso ne' da dove viene
 * l'operazione. Il secondo, meno ovvio: modifica ed eliminazione si fanno con
 * due swipe, e uno swipe non lo scopre nessuno da solo. Qui sono due pulsanti
 * scritti.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DettaglioMovimentoSheet(
    voce: VoceMovimento,
    /**
     * Se dire da quale conto. Con un conto solo e' un'informazione che non
     * distingue niente, e chi i conti non li usa non deve vederli comparire.
     */
    mostraConto: Boolean = false,
    onChiudi: () -> Unit,
    onModifica: () -> Unit,
    onElimina: () -> Unit
) {
    val statoSheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val movimento = voce.movimento
    // Se i soldi sono arrivati sul conto o ne sono usciti: decide "sul" o
    // "dal" conto. Per una rettifica lo dice il segno.
    val entrata = when (movimento.tipo) {
        Tipo.ENTRATA -> true
        Tipo.USCITA, Tipo.TRASFERIMENTO -> false
        Tipo.RETTIFICA -> movimento.importoCentesimi > 0
    }
    val scuro = sfondoScuro()
    val colore = coloreIconaDi(voce)

    val giorno = Instant.ofEpochMilli(movimento.data)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()

    ModalBottomSheet(onDismissRequest = onChiudi, sheetState = statoSheet) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colore.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        iconaDi(voce),
                        contentDescription = null,
                        tint = colore,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        titoloDi(voce),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        // Il giorno per esteso: nella lista c'e' solo
                        // "Oggi"/"Ieri" o il giorno senza anno.
                        giorno.format(formatoCompleto)
                            .replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    importoDi(voce),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = coloreImportoDi(voce)
                )
            }

            if (movimento.nota.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    movimento.nota,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            val conto = voce.conto
            if (mostraConto && conto != null && movimento.tipo != Tipo.TRASFERIMENTO) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        iconaDi(conto.icona),
                        contentDescription = null,
                        tint = Color(conto.coloreArgb).adattaA(scuro),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        // "Dal" e "sul": un addebito esce da un conto, un
                        // accredito ci entra. Una frase sola per tutti e due
                        // ("Conto: Carta") si leggerebbe come un'etichetta
                        // tecnica, non come quello che e' successo.
                        stringResource(
                            if (entrata) R.string.dettaglio_sul_conto else R.string.dettaglio_dal_conto,
                            conto.nome
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Una riga che si chiama "Rettifica" e non dice perche' non e' fra
            // le spese del mese sembrerebbe un errore dell'app. Detto qui, dove
            // la si guarda da vicino.
            if (movimento.tipo == Tipo.RETTIFICA) {
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        ICONA_RETTIFICA,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(R.string.rettifica_spiegazione),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Da dove viene, se non l'ha scritta l'utente. I due casi di null
            // sono diversi: nessuna ricorrenza, oppure una regola poi eliminata.
            if (movimento.ricorrenzaId != null) {
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Autorenew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        voce.ricorrenza?.let { regola ->
                            stringResource(
                                R.string.generata_da,
                                stringResource(etichettaDi(regola.frequenza)).lowercase()
                            )
                        } ?: stringResource(R.string.generata_da_regola_sparita),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Sparisce e non si spegne: una rettifica non si modifica mai,
                // non "per ora", e un pulsante grigio inviterebbe a cercare
                // cosa lo accende. Elimina resta e prende tutta la riga.
                if (movimento.siModificaDalForm()) {
                    Button(onClick = onModifica, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            stringResource(R.string.azione_modifica),
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
                OutlinedButton(onClick = onElimina, modifier = Modifier.weight(1f)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        stringResource(R.string.azione_elimina),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
        }
    }
}
