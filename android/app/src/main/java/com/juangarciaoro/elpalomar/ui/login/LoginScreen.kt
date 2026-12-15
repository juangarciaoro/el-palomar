package com.juangarciaoro.elpalomar.ui.login

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.juangarciaoro.elpalomar.ui.ResultadoLogin
import com.juangarciaoro.elpalomar.ui.components.BotonPrincipal
import com.juangarciaoro.elpalomar.ui.components.FranjaAzulejo
import com.juangarciaoro.elpalomar.ui.theme.Barlow
import com.juangarciaoro.elpalomar.ui.theme.PalomarColors
import com.juangarciaoro.elpalomar.ui.theme.PalomarTheme
import com.juangarciaoro.elpalomar.ui.theme.PalomarType
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(onEntrar: suspend (Context) -> ResultadoLogin) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(PalomarColors.Cobalto)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Text(
            "EL\nPALOMAR",
            style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.ExtraBold, fontSize = 88.sp, lineHeight = 80.sp),
            color = PalomarColors.Cal,
        )
        Spacer(Modifier.height(16.dp))
        FranjaAzulejo(color = PalomarColors.Cal, fondo = PalomarColors.Cobalto)
        Spacer(Modifier.height(16.dp))
        Text("Compra, menú y recetas de casa.", style = PalomarType.Cuerpo, color = PalomarColors.CobaltoClaro)
        Spacer(Modifier.weight(1.4f))

        if (error != null) {
            Text(error!!, style = PalomarType.Nota, color = PalomarColors.Cal)
            Spacer(Modifier.height(12.dp))
        }
        BotonPrincipal(
            texto = if (ocupado) "Entrando…" else "Entrar con Google",
            enabled = !ocupado,
            fondo = PalomarColors.Albero,
            contenido = PalomarColors.Tinta,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                ocupado = true
                error = null
                scope.launch {
                    when (val r = onEntrar(context)) {
                        is ResultadoLogin.Error -> error = "No se pudo entrar: ${r.mensaje}"
                        else -> Unit
                    }
                    ocupado = false
                }
            },
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun LoginPreview() {
    PalomarTheme { LoginScreen(onEntrar = { ResultadoLogin.Ok }) }
}
