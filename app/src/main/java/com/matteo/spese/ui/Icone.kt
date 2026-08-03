package com.matteo.spese.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.matteo.spese.R

/**
 * Il catalogo delle icone che l'utente puo' scegliere per una categoria.
 *
 * La chiave e' quello che finisce nel database; il disegno sta solo qui. Questo
 * permette due cose: cambiare l'aspetto di un'icona (o passare a un set
 * diverso) senza toccare i dati dell'utente, e non salvare mai un R.drawable,
 * che cambierebbe numero a ogni build.
 *
 * Aggiungere una voce qui la rende automaticamente disponibile nel selettore.
 */
val ICONE: Map<String, ImageVector> = mapOf(
    "carrello" to Icons.Filled.ShoppingCart,
    "casa" to Icons.Filled.Home,
    "auto" to Icons.Filled.DirectionsCar,
    "bicchiere" to Icons.Filled.LocalBar,
    "salute" to Icons.Filled.Favorite,
    "ristorante" to Icons.Filled.Restaurant,
    "caffe" to Icons.Filled.LocalCafe,
    "carburante" to Icons.Filled.LocalGasStation,
    "lavoro" to Icons.Filled.Work,
    "regalo" to Icons.Filled.CardGiftcard,
    "viaggio" to Icons.Filled.Flight,
    "sport" to Icons.Filled.FitnessCenter,
    "animale" to Icons.Filled.Pets,
    "scuola" to Icons.Filled.School,
    "telefono" to Icons.Filled.Smartphone,
    "vestiti" to Icons.Filled.Checkroom,
    "risparmio" to Icons.Filled.Savings,
    "altro" to Icons.Filled.MoreHoriz
)

/**
 * Come si chiama ogni icona, per chi non la vede.
 *
 * Le chiavi qui sopra sono tecniche e non tradotte: nel selettore darebbero
 * diciotto pulsanti muti e indistinguibili a un lettore di schermo. Il nome
 * leggibile sta in strings.xml come ogni altro testo visibile.
 *
 * Deve avere ESATTAMENTE le stesse chiavi di ICONE. Non e' garantito dal
 * compilatore, quindi lo garantisce un test (in `CategorieViewModelTest`):
 * aggiungere un'icona e scordarsi il nome fa fallire la build, non l'app in
 * mano all'utente.
 */
val NOMI_ICONE: Map<String, Int> = mapOf(
    "carrello" to R.string.icona_carrello,
    "casa" to R.string.icona_casa,
    "auto" to R.string.icona_auto,
    "bicchiere" to R.string.icona_bicchiere,
    "salute" to R.string.icona_salute,
    "ristorante" to R.string.icona_ristorante,
    "caffe" to R.string.icona_caffe,
    "carburante" to R.string.icona_carburante,
    "lavoro" to R.string.icona_lavoro,
    "regalo" to R.string.icona_regalo,
    "viaggio" to R.string.icona_viaggio,
    "sport" to R.string.icona_sport,
    "animale" to R.string.icona_animale,
    "scuola" to R.string.icona_scuola,
    "telefono" to R.string.icona_telefono,
    "vestiti" to R.string.icona_vestiti,
    "risparmio" to R.string.icona_risparmio,
    "altro" to R.string.icona_altro
)

/**
 * Traduce una chiave salvata nel database nel disegno da mostrare.
 * Il fallback non e' pigrizia: se un domani togli una voce dal catalogo, le
 * categorie che la usavano continuano a esistere nel database dell'utente. Con
 * un'eccezione l'app morirebbe all'avvio; cosi' mostra un'icona generica e
 * l'utente puo' rimediare cambiandola.
 */
fun iconaDi(chiave: String): ImageVector =
    ICONE[chiave] ?: Icons.Filled.MoreHoriz
