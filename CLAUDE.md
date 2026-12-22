# El Palomar — guía para Claude

App Android para gestionar un hogar compartido: **compra, menú semanal y recetas**. La usan Juan y Laura (y algunos usuarios de prueba) en beta cerrada de Google Play. Todo en español.

- Plan y decisiones de la v2: [docs/PLAN-v2.md](docs/PLAN-v2.md) (publicada). **Plan en curso: [docs/PLAN-v2.2.md](docs/PLAN-v2.2.md)**, que se va ampliando con lo que pide Juan. Léelos antes de proponer cambios de alcance.
- Diseño de referencia (dirección C · Azulejo y mercado): https://claude.ai/artifact/QEDT4botMbwMgrscZVADux
- El código Kotlin lo mantiene Claude; el usuario no programa en Kotlin. Prioriza código simple, explícito y comentado en español donde no sea obvio.

## Estado del repo

| Carpeta | Qué es |
|---|---|
| `android/` | **App v2** nativa (Kotlin + Jetpack Compose). Es lo que se desarrolla. |
| `www/privacy.html` | Política de privacidad. GitHub Pages publica `www/` al subir a `main` (https://juangarciaoro.github.io/el-palomar/privacy.html; Play la exige, y `#borrar-cuenta` es la URL de eliminación de cuentas). |
| `firestore.rules` | Reglas de la v2, desplegadas (última vez 19 dic 2026, con la sección Bebé). Probarlas con `scripts/pruebas/reglas.test.js` antes de cada despliegue. La v1 ya no funciona con ellas. |
| `scripts/migracion-v2/normalizacion.js` | Normalización de nombres en JS (+ test); debe coincidir con la de Kotlin. La migración v1 → v2 ya se hizo (16 dic 2026) y su script se retiró (está en el historial de git). |
| `scripts/pruebas/` | `entrar.js` (usuarios de prueba, que se mantienen) y `reglas.test.js` (reglas en el emulador). |
| `custom_components/el_palomar/` + `hacs.json` | Integración de Home Assistant (Python) para sincronizar la compra con Alexa (plan v2.2, punto 13). Se instala desde HACS como repositorio personalizado: HACS coge la **última release** de GitHub (etiquetas `ha-vX.Y.Z`), así que cada cambio necesita release nueva; ver su README. |
| `alexa/` | Skill propia de Alexa (Python, Lambda en el AWS de Juan) para preguntar el menú y apuntar tomas y sueños por voz. Usa `bebe.py` y `palomar.py` de la integración de Home Assistant: **si cambian, volver a empaquetar y subir la Lambda**. Ver su README. |
| `package.json` | Solo dependencias de los scripts Node (Admin SDK). Usan la service account local, fuera de git. |

## Compilar

```bash
cd android
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"   # JDK 21 de Android Studio
./gradlew assembleDebug        # APK de pruebas
./gradlew bundleRelease        # AAB firmado para Play (necesita android/keystore.properties)
```

- Versiones en `android/gradle/libs.versions.toml` (AGP 8.13, Kotlin 2.2, Compose BOM, Firebase BoM 34).
- **Publicar**: GitHub → Actions → «Publicar en Play» (`.github/workflows/publicar.yml`): pruebas, AAB firmado y subida al canal elegido (`internal` o `alpha` = prueba cerrada). El `versionCode` lo pone el workflow (8 + nº de ejecución); en local se queda en 8. Secretos en GitHub: clave de firma y cuenta de servicio de Play (lista en el propio workflow).
- **CI**: `.github/workflows/android.yml` pasa las pruebas y compila en cada push a `main` que toque `android/`, `scripts/` o las reglas.
- `applicationId` = `com.juangarciaoro.elpalomar` y la firma deben ser los de la v1 para que Play lo trate como actualización. No cambiarlos.
- Firma: `android/keystore.properties` (fuera de git) apunta al `.jks` fuera del repo.
- La huella SHA-1 de la clave debug ya está registrada en Firebase: el login con Google funciona en builds debug.

## Probar en el emulador

- AVD `Palomar_Pixel`. Lanzarlo **siempre con ventana** (el usuario quiere ver las pruebas):
  `emulator -avd Palomar_Pixel -no-audio -no-boot-anim -memory 4096` (con 2 GB Android mata la app).
  La pantalla del portátil es 1536×864 y la ventana suele abrirse fuera: moverla con `SetWindowPos` (user32) del proceso `qemu-system*` a x=30, y=10, 380×820.
- **Entrada sin Google (solo debug)**: `node scripts/pruebas/entrar.js` abre la app como «Pruebas» (admin de El Palomar); `… pruebas2` como «Pruebas 2» (sin hogar, para probar códigos); `… --quitar` borra ambos usuarios. Usa custom tokens de Firebase firmados con la service account; el código que los acepta está en `src/debug/.../AccesoPruebas.kt` (en release hay una versión vacía).
- Interacción: `adb shell input tap X Y` / `input text` / `exec-out screencap -p` (pantalla 1080×2400).

## Arquitectura (`android/app/src/main/java/com/juangarciaoro/elpalomar/`)

```
PalomarApp.kt        Application: crea el AppContainer
AppContainer.kt      DI manual: instancias de Firebase y repositorios
MainActivity.kt      Única Activity: splash, edge-to-edge, setContent
data/                Repositorios sobre Firebase (exponen Flow / suspend)
ui/AppViewModel.kt   Estado global: sesión + perfil (Cargando / SinSesion / ConSesion)
ui/PalomarRoot.kt    Elige login o app según el estado
ui/navigation/       NavHost, rutas, barra de pestañas, datos de cabecera
ui/<pantalla>/       Una carpeta por pantalla: XxxScreen.kt (+ XxxViewModel.kt cuando tenga estado)
ui/components/       Piezas reutilizables con la identidad visual (Cabecera, Botones, BarraPestanas…)
ui/theme/            PalomarColors, PalomarType, PalomarTheme
widget/              Widgets de inicio con Glance (compra, menú de hoy y bebé: tomas, sueño y combinado); abren la app con el extra `destino`
```

Convenciones:
- **Flujo de datos**: Firestore → repositorio (`Flow` con snapshot listeners) → ViewModel (`StateFlow`, `stateIn`) → Composable (`collectAsStateWithLifecycle`). Los Composables no llaman a Firebase.
- **Escrituras sin esperar** al servidor: usar `.sinEsperar("qué")` (data/firestore/Firestore.kt), nunca `await()` en escrituras de la UI; offline se bloquearía.
- **Datos del hogar**: `container.datosDe(hogarId)` → `DatosHogar` con `compra`, `recetas`, `menu`. Colecciones v2: `secciones`, `catalogo`, `lista`, `recetario`, `fotos`, `menu` (nombres distintos de la v1 a propósito: conviven hasta publicar).
- **Normalización** de nombres en `data/modelo/Normalizacion.kt`: debe dar lo mismo que `scripts/migracion-v2/normalizacion.js` y `custom_components/el_palomar/normalizacion.py` (los tests de los tres tienen los mismos casos).
- **Pruebas**: `./gradlew testDebugUnitTest` (JUnit, lógica pura en `data/modelo`), `node scripts/migracion-v2/normalizacion.test.js` y, para la integración de Home Assistant, `python -m unittest discover -s scripts/pruebas-ha` (CI: `.github/workflows/home-assistant.yml`); para la skill de Alexa, `python -m unittest discover -s scripts/pruebas-alexa` (CI: `alexa.yml`).
- **ViewModels** con `Factory` en su `companion object` que toma los repositorios de `PalomarApp.container` (ver `AppViewModel`). Sin Hilt.
- **Offline**: la caché persistente de Firestore está activa por defecto. Las escrituras no deben esperar a red para actualizar la UI (los listeners reflejan la escritura local al instante).
- **Nombres** de dominio en español (Receta, Compra, Menú…); código técnico estándar en inglés donde es convención (ViewModel, Repository, Screen).
- **Fechas** con `java.time` (desugaring activo, minSdk 24). Locale `DatosCabecera.ES`.
- **Sin dependencias nuevas** sin motivo claro; preguntar antes de añadir librerías grandes.
- **Plan Spark de Firebase** (gratis): nada que requiera Blaze (Storage, Functions…). Las fotos van en Firestore como base64 en documentos propios.

## Diseño (dirección C · Azulejo y mercado)

- Colores solo desde `PalomarColors`; tipografía solo desde `PalomarType` (Barlow Condensed para títulos/etiquetas/números, en mayúsculas con `.uppercase()`; Archivo para texto).
- Esquinas rectas, sin sombras ni tarjetas: jerarquía con tipo, espacio y separadores finos.
- Cada pantalla empieza con `Cabecera(...)` (cobalto + franja de azulejo). La barra inferior es `BarraPestanas`.
- **Sin emojis ni Material Icons**: iconos de trazo propios en `ui/components/Iconos.kt`.
- Zonas táctiles ≥ 48 dp. Acciones frecuentes abajo (zona del pulgar).
- **Modo noche** de 22:00 a 9:00 en toda la app (solo cambian los colores; `PalomarColors` devuelve la versión de noche según `PalomarColors.noche`). Al pintar texto sobre un fondo de color, usar el par que toca: sobre `Albero` → `SobreAlbero`; cabeceras y superficies grandes de marca → `Marca` con `SobreMarca`/`SobreMarcaSuave`; barras oscuras → `Barra` con `SobreMarca`. Los widgets usan `ColoresDia` (siempre de día).

## Dominio — reglas que no son obvias

- **Semana del menú configurable por hogar** (Ajustes → Semana del menú; campo `semana: {dia, franja}` del hogar, `InicioSemana` en `data/modelo/Semana.kt`). Solo se elige el inicio; el final es la franja anterior al siguiente inicio. Por defecto martes cena: 8 días, el primer martes solo cena y el último solo comida.
- Un hueco del menú puede ser receta, texto libre, "fuera de casa" o "sobras" (el puchero se repite muchas cenas seguidas).
- Lo cogido en la compra se marca y se tacha, no desaparece hasta limpiar.
- **Sección Bebé** (tomas, sueño, alimentos) activable por hogar en Ajustes (campo `bebe` del hogar; colecciones `bebeTomas`, `bebeSueno`, `bebeAlimentos`). Encendida solo en El Palomar. Lógica en `data/modelo/Bebe.kt`.
- Multi-hogar: cada usuario tiene `activeHogarId`; los datos cuelgan de `hogares/{hogarId}/...`.
- **Compra ⇄ Alexa** (solo El Palomar), sin tocar la app: la integración de Home Assistant de Juan escribe en `lista` y `catalogo` con su propia cuenta de servicio (`home-assistant@…`, rol Cloud Datastore User). Lo que llega de Alexa lleva `anadidoPor: "alexa"`, y lo añadido desde Home Assistant, `"homeassistant"`. **Si cambia cómo guarda la app la lista** (campos de `lista`, normalización, `anadir`), hay que cambiar también `custom_components/el_palomar/palomar.py` y `normalizacion.py`, y publicar una release `ha-vX.Y.Z`.
