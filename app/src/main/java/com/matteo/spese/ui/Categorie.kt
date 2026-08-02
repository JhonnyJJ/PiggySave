package com.matteo.spese.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.matteo.spese.R
import com.matteo.spese.data.Categoria

/**
 * Come si presenta ogni categoria: che colore ha e come si chiama a schermo.
 *
 * Vive nel layer UI e non dentro l'enum perche' il modello dati non deve sapere
 * ne' di Compose ne' delle risorse Android. L'enum resta un elenco di nomi
 * secchi che si puo' salvare su DB, esportare in CSV o testare sulla JVM senza
 * trascinarsi dietro mezzo framework.
 */
val Categoria.colore: Color
    get() = when (this) {
        Categoria.SPESA -> Color(0xFF2E7D32)
        Categoria.CASA -> Color(0xFF1565C0)
        Categoria.TRASPORTI -> Color(0xFFEF6C00)
        Categoria.SVAGO -> Color(0xFF6A1B9A)
        Categoria.SALUTE -> Color(0xFFC62828)
        Categoria.ALTRO -> Color(0xFF546E7A)
    }

/**
 * Non la stringa gia' pronta, ma il suo identificativo in strings.xml: e' il
 * composable a risolverlo con stringResource, cosi' se l'utente cambia lingua
 * al sistema le etichette cambiano insieme a tutto il resto.
 *
 * Il when non ha un ramo 'else' apposta: se domani aggiungi una categoria
 * all'enum, il compilatore si ferma qui e ti obbliga a darle un nome. Un 'else'
 * zittirebbe l'errore e ti ritroveresti la categoria nuova etichettata come
 * un'altra, senza che nessuno te lo dica.
 */
@get:StringRes
val Categoria.etichetta: Int
    get() = when (this) {
        Categoria.SPESA -> R.string.categoria_spesa
        Categoria.CASA -> R.string.categoria_casa
        Categoria.TRASPORTI -> R.string.categoria_trasporti
        Categoria.SVAGO -> R.string.categoria_svago
        Categoria.SALUTE -> R.string.categoria_salute
        Categoria.ALTRO -> R.string.categoria_altro
    }
