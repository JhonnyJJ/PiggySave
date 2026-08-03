package com.matteo.spese.ui

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.matteo.spese.data.TemaScelto

/**
 * I nomi delle schermate.
 *
 * Sono stringhe e non oggetti serializzabili (la navigazione "type-safe" che
 * Navigation offre da qualche versione) perche' qui non si passa nessun
 * argomento fra una schermata e l'altra: il valore di quel meccanismo e'
 * proprio controllare i tipi degli argomenti, e senza argomenti resterebbe solo
 * il suo costo, cioe' il plugin di serializzazione. Il giorno in cui servira'
 * aprire "la categoria numero 3" si cambia.
 */
private const val ROTTA_PRINCIPALE = "principale"
private const val ROTTA_IMPOSTAZIONI = "impostazioni"
private const val ROTTA_CATEGORIE = "categorie"
private const val ROTTA_RICORRENZE = "ricorrenze"

/**
 * L'app vera e propria: decide quale schermata e' a schermo.
 *
 * Navigation Compose per due sole schermate sembra troppo, e infatti oggi un
 * semplice `var schermata by remember` basterebbe. Vale comunque la pena
 * introdurlo adesso: e' lui che fa funzionare da solo il gesto "indietro" del
 * sistema, e alla prossima schermata sarebbe da rifare tutto daccapo.
 *
 * Il tema arriva da fuori invece di essere letto qui perche' MainActivity lo
 * conosce gia': lo ha dovuto leggere prima di disegnare qualunque cosa.
 */
@Composable
fun AppSpese(
    tema: TemaScelto,
    onTema: (TemaScelto) -> Unit
) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = ROTTA_PRINCIPALE) {

        composable(ROTTA_PRINCIPALE) {
            SpeseScreen(
                onImpostazioni = { navController.navigate(ROTTA_IMPOSTAZIONI) }
            )
        }

        composable(ROTTA_IMPOSTAZIONI) {
            ImpostazioniScreen(
                tema = tema,
                onTema = onTema,
                onCategorie = { navController.navigate(ROTTA_CATEGORIE) },
                onRicorrenze = { navController.navigate(ROTTA_RICORRENZE) },
                // popBackStack e non navigate(ROTTA_PRINCIPALE): tornare
                // indietro deve togliere una schermata dalla pila, non
                // impilarne una terza sopra le altre due.
                onIndietro = { navController.popBackStack() }
            )
        }

        composable(ROTTA_CATEGORIE) {
            CategorieScreen(onIndietro = { navController.popBackStack() })
        }

        composable(ROTTA_RICORRENZE) {
            RicorrenzeScreen(onIndietro = { navController.popBackStack() })
        }
    }
}
