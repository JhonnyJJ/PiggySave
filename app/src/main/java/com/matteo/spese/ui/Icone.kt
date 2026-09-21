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
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.ChildFriendly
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
    "ristorante_veloce" to Icons.Filled.Fastfood,
    "borsa" to Icons.Filled.ShoppingBag,
    "torta" to Icons.Filled.Cake,
    "festa" to Icons.Filled.Celebration,
    "musica" to Icons.Filled.MusicNote,
    "cinema" to Icons.Filled.Movie,
    "videogiochi" to Icons.Filled.SportsEsports,
    "libri" to Icons.Filled.MenuBook,
    "elettronica" to Icons.Filled.Devices,
    "internet" to Icons.Filled.Wifi,
    "luce" to Icons.Filled.Bolt,
    "acqua" to Icons.Filled.WaterDrop,
    "bollette" to Icons.Filled.Receipt,
    "banca" to Icons.Filled.AccountBalance,
    "carta" to Icons.Filled.CreditCard,
    // Queste due sono nate con i conti, ma stanno nello stesso catalogo: un
    // portafoglio o delle banconote possono servire anche a una categoria.
    "portafoglio" to Icons.Filled.AccountBalanceWallet,
    "contanti" to Icons.Filled.Payments,
    "autobus" to Icons.Filled.DirectionsBus,
    "treno" to Icons.Filled.Train,
    "albergo" to Icons.Filled.Hotel,
    "parcheggio" to Icons.Filled.LocalParking,
    "farmacia" to Icons.Filled.LocalPharmacy,
    "parrucchiere" to Icons.Filled.ContentCut,
    "riparazioni" to Icons.Filled.Build,
    "benessere" to Icons.Filled.Spa,
    "fiori" to Icons.Filled.LocalFlorist,
    "bambini" to Icons.Filled.ChildFriendly,
    "altro" to Icons.Filled.MoreHoriz
)

/**
 * L'icona che si da' a una categoria nata da sola, importando un file.
 *
 * Generica di proposito: importando da un'altra app arrivano nomi qualunque
 * ("Groceries", "Bollette", "Palestra") e indovinare l'icona giusta a partire
 * dal nome andrebbe storto abbastanza spesso da essere fastidioso. Meglio una
 * neutra, che l'utente cambia in due tocchi dalle Impostazioni.
 *
 * Deve esistere in ICONE: lo verifica lo stesso test della regola 16.
 */
const val ICONA_PREDEFINITA = "altro"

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
    "ristorante_veloce" to R.string.icona_ristorante_veloce,
    "borsa" to R.string.icona_borsa,
    "torta" to R.string.icona_torta,
    "festa" to R.string.icona_festa,
    "musica" to R.string.icona_musica,
    "cinema" to R.string.icona_cinema,
    "videogiochi" to R.string.icona_videogiochi,
    "libri" to R.string.icona_libri,
    "elettronica" to R.string.icona_elettronica,
    "internet" to R.string.icona_internet,
    "luce" to R.string.icona_luce,
    "acqua" to R.string.icona_acqua,
    "bollette" to R.string.icona_bollette,
    "banca" to R.string.icona_banca,
    "carta" to R.string.icona_carta,
    "portafoglio" to R.string.icona_portafoglio,
    "contanti" to R.string.icona_contanti,
    "autobus" to R.string.icona_autobus,
    "treno" to R.string.icona_treno,
    "albergo" to R.string.icona_albergo,
    "parcheggio" to R.string.icona_parcheggio,
    "farmacia" to R.string.icona_farmacia,
    "parrucchiere" to R.string.icona_parrucchiere,
    "riparazioni" to R.string.icona_riparazioni,
    "benessere" to R.string.icona_benessere,
    "fiori" to R.string.icona_fiori,
    "bambini" to R.string.icona_bambini,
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
