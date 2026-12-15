package com.juangarciaoro.elpalomar

import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * SOLO EN DEBUG: entrada de pruebas sin cuenta de Google.
 *
 * `scripts/pruebas/entrar.js` genera un custom token de Firebase para un usuario de prueba y abre
 * la app con `--es tokenPruebas <token>`. Aquí se inicia sesión con él.
 * La versión release de esta clase (src/release) no hace nada.
 */
object AccesoPruebas {
    private const val EXTRA = "tokenPruebas"

    fun procesar(intent: Intent?, activity: MainActivity) {
        val token = intent?.getStringExtra(EXTRA) ?: return
        intent.removeExtra(EXTRA)
        val auth = Firebase.auth
        auth.signOut()
        auth.signInWithCustomToken(token)
            .addOnSuccessListener { Toast.makeText(activity, "Entrada de pruebas: ${it.user?.uid}", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener {
                Log.w("AccesoPruebas", "Token de pruebas no válido", it)
                Toast.makeText(activity, "Token de pruebas no válido: ${it.message}", Toast.LENGTH_LONG).show()
            }
    }
}
