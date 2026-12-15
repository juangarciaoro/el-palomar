package com.juangarciaoro.elpalomar.ui.compra

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CuerpoPendiente
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera

@Composable
fun CompraScreen(cab: DatosCabecera) {
    Column {
        Cabecera(titulo = "Compra", subtitulo = cab.subtitulo)
        CuerpoPendiente(
            seccion = "Lista de la compra",
            descripcion = "La lista por categorías, con el catálogo y modo sin conexión. Fase 3.",
        )
    }
}
