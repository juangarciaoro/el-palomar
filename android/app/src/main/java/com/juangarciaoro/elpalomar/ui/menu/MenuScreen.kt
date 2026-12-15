package com.juangarciaoro.elpalomar.ui.menu

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.juangarciaoro.elpalomar.ui.components.Cabecera
import com.juangarciaoro.elpalomar.ui.components.CuerpoPendiente
import com.juangarciaoro.elpalomar.ui.navigation.DatosCabecera

@Composable
fun MenuScreen(cab: DatosCabecera) {
    Column {
        Cabecera(titulo = "Menú", subtitulo = cab.subtitulo)
        CuerpoPendiente(
            seccion = "Semana de martes a martes",
            descripcion = "Comida y cena de cada día: receta, texto libre, fuera de casa o sobras. Fase 3.",
        )
    }
}
