package com.juangarciaoro.elpalomar

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.juangarciaoro.elpalomar.data.PerfilRepository
import com.juangarciaoro.elpalomar.data.SesionRepository

/**
 * Inyección de dependencias manual: un único contenedor creado en PalomarApp.
 * Los ViewModels reciben de aquí sus repositorios (ver ui/AppViewModel.kt y su Factory).
 */
class AppContainer {
    private val auth = Firebase.auth
    private val db = Firebase.firestore // caché offline persistente activada por defecto en Android

    val sesion = SesionRepository(auth)
    val perfiles = PerfilRepository(db)
}
