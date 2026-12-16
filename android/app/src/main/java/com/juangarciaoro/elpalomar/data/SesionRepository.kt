package com.juangarciaoro.elpalomar.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.juangarciaoro.elpalomar.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

/** Usuario autenticado en Firebase. El uid es el mismo que en la v1 (mismo proyecto y proveedor). */
data class Usuario(
    val uid: String,
    val nombre: String?,
    val email: String?,
    val fotoUrl: String?,
)

/**
 * Sesión: login con Google (Credential Manager) + Firebase Auth.
 */
class SesionRepository(private val auth: FirebaseAuth) {

    /** Usuario actual; emite null cuando no hay sesión. Emite en cuanto se suscribe. */
    val usuario: Flow<Usuario?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { a ->
            trySend(a.currentUser?.let { Usuario(it.uid, it.displayName, it.email, it.photoUrl?.toString()) })
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    /**
     * Muestra el selector de cuentas de Google y devuelve el ID token.
     * Necesita un Context de Activity. Lanza GetCredentialCancellationException si el usuario cancela.
     */
    suspend fun pedirTokenGoogle(context: Context): String {
        val opcion = GetSignInWithGoogleOption.Builder(context.getString(R.string.default_web_client_id)).build()
        val peticion = GetCredentialRequest.Builder().addCredentialOption(opcion).build()
        val credencial = CredentialManager.create(context).getCredential(context, peticion).credential
        if (credencial is CustomCredential && credencial.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return GoogleIdTokenCredential.createFrom(credencial.data).idToken
        }
        error("Tipo de credencial inesperado: ${credencial.type}")
    }

    suspend fun entrarConTokenGoogle(idToken: String) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    suspend fun salir(context: Context) {
        auth.signOut()
        // Olvida la cuenta elegida para que el próximo login vuelva a mostrar el selector.
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }
}
