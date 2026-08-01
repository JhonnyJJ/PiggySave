package com.matteo.spese.ui

import androidx.compose.ui.graphics.Color
import com.matteo.spese.data.Categoria

/**
 * Colore associato a ogni categoria. Vive nel layer UI, non dentro l'enum,
 * cosi' il modello dati resta indipendente da Compose.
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
