package com.juangarciaoro.elpalomar.ui.recetas

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CuerpoPendiente
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera

@Composable
fun RecetasScreen(cab: DatosCabecera) {
    Column {
        Cabecera(titulo = "Recetas", subtitulo = cab.subtitulo)
        CuerpoPendiente(
            seccion = "Recetario",
            descripcion = "Recetas con foto, ingredientes y enlace; añadir desde TikTok o Instagram. Fase 3.",
        )
    }
}
