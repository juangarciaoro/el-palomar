# El Palomar v2 — Plan

Reescritura de la app como **Android nativa** (Kotlin + Jetpack Compose), a partir de varios meses de uso real de la v1 (Capacitor + JS) y del feedback de los usuarios de prueba.

Estado: plan acordado el 15/12/2026. Rama de trabajo: `v2` (se fusiona en `main` tras publicar).

---

## 1. Decisiones tomadas

| Tema | Decisión |
|---|---|
| Plataforma | Solo Android, nativo. iOS descartado (sin cuenta de Apple Developer). Sin versión web. |
| Distribución | Beta cerrada en Google Play, de forma permanente. |
| Publicación | Mismo `applicationId` (`com.juangarciaoro.elpalomar`) y misma clave de firma → llega como actualización de la v1. `versionName` 2.0, `versionCode` ≥ 8. |
| Backend | Firebase (mismo proyecto `el-palomar-abed2`): Auth con Google + Firestore. **Plan Spark (gratuito)**: nada que requiera Blaze. |
| Fotos de recetas | Se quedan en Firestore, **cada foto en su propio documento** (no en el de la receta). |
| Se elimina | Calendario + integración con Google Calendar · Tareas · Integración con Alexa · Versión web · Paletas de color por usuario. |
| Se mantiene | Inicio · Compra · Menú semanal · Recetas · Catálogo de productos y categorías · Productos de temporada · Hogares, miembros e invitaciones. |
| Diseño | Dirección **C · Azulejo y mercado** ([canvas](https://claude.ai/artifact/QEDT4botMbwMgrscZVADux)). Se afinará sobre pantallas reales. |
| Mantenimiento | El código Kotlin lo mantiene Claude. Prioridad: arquitectura simple y documentada en `CLAUDE.md`. |

## 2. Dirección visual (C · Azulejo y mercado)

Referencia: Andalucía — cal, albero, azulejo, carteles de precio del mercado de abastos.

- **Color**: blanco cal `#FFFFFF` de fondo · azul cobalto `#1F3FAE` (marca, cabeceras, acciones) · amarillo albero `#F2B630` (destacado: hoy, unidades, pestaña activa) · rojo almagra `#A8361F` (marcado, "fuera de casa") · tinta `#14204A` · secundario `#5D6788` · líneas `#E6EAF6`.
- **Tipografía**: Barlow Condensed (títulos, etiquetas, números — estilo cartel) + Archivo (texto).
- **Forma**: esquinas rectas, sin sombras ni tarjetas; jerarquía con tipo y espacio. Franja de azulejo bajo la cabecera.
- **Sin emojis** como iconos. Iconos de trazo propios.
- **Reglas de uso**: zonas táctiles ≥ 48 dp; la caja de añadir abajo (zona del pulgar); lo cogido se marca pero no desaparece; las unidades como etiqueta de precio amarilla.

## 3. Arquitectura de la app

- Una sola Activity, **Navigation Compose**, 4 pestañas (Inicio · Compra · Menú · Recetas) + Ajustes.
- Capas: `ui/<pantalla>` (Composables + ViewModel con `StateFlow`) → `data/` (repositorios sobre Firestore) → modelos.
- Inyección de dependencias manual (un `AppContainer`), sin Hilt, para mantenerlo simple.
- **Offline**: caché persistente de Firestore (activa por defecto en Android). La compra debe funcionar sin cobertura.
- Login: Credential Manager + Firebase Auth (Google). Sin scopes extra.
- Extras nativos previstos: compartir enlace desde otras apps (TikTok, Instagram…) → nueva receta; widget de la compra (posterior).

## 4. Modelo de datos v2

```
users/{uid}                 displayName, email, photoURL, activeHogarId, hogarIds[]
invitaciones/{CODIGO}       hogarId, creadoPor, caduca          ← invitación con código corto (6 car.), válida 48 h
hogares/{hogarId}           nombre, ownerId, createdAt
  members/{uid}             role: admin|member, joinedAt, codigo?
  secciones/{id}            nombre, icono, orden                ← antes «categorias»; sin emoji, icono propio
  catalogo/{id}             nombre, nombreNorm, seccionId       ← antes «productos»; limpio y sin duplicados
  lista/{id}                nombre, productoId?, seccionId, unidades, cogido, anadidoPor(uid), creado
  recetario/{id}            nombre, enlace, momento: almuerzo|cena|ambos, ingredientes[{nombre, cantidad, productoId?}],
                            miniatura (base64 ~10 KB), tieneFoto, creadoPor, creado
  fotos/{recetaId}          datos (base64 JPEG < 1 MB), mime   ← se carga solo en el detalle
  menu/{YYYY-MM-DD}         comida, cena: { tipo: receta|texto|fuera|sobras, recetaId?, texto } | null   ← sin notas (las de la v1 no se migran)
productos-temporada/{id}    global, solo lectura (sin cambios)
```

**Convivencia con la v1**: las colecciones v2 tienen nombres distintos de las v1 (`categorias`, `productos`, `compra`, `recetas`, `comidas`), así que ambas versiones funcionan a la vez sin pisarse. La migración (`scripts/migracion-v2/migrar.js`) lee la v1 y reescribe la v2; es repetible y se vuelve a ejecutar justo antes de publicar para traer los datos más recientes.

Notas:
- La semana del menú va **de martes a martes** (8 días: el primero solo cena, el último solo comida). Se mantiene.
- `thumb` pequeño dentro de la receta para que las listas carguen rápido; la foto grande en `recetaFotos`, bajo demanda.
- Las referencias son por **id**, no por texto (categorías, recetas en el menú, autor por uid).

## 5. Fases

### Fase 1 · Base — ✅ hecha (15/12/2026)
- Proyecto Android nativo nuevo (sustituye al generado por Capacitor), mismo `applicationId`, firma y `google-services.json`.
- Tema Compose de la dirección C, navegación, login con Google, `CLAUDE.md` con las convenciones.
- Verificado: compila sin avisos, la firma de release valida, y el login con Google y las pantallas con sesión funcionan en el emulador (probado por Juan).

### Fase 2 · Datos — ✅ hecha (15/12/2026)
- ✅ Modelos y repositorios v2 en Kotlin (`data/`), con pruebas unitarias de la semana del menú y de la normalización.
- ✅ Reglas nuevas en `firestore.v2.rules` (incluye cerrar que cualquier usuario autenticado pueda unirse a un hogar sin invitación). **Sin probar todavía**: probarlas con el emulador de Firestore antes de desplegarlas en la Fase 4.
- ✅ Script de migración con simulación e informe; correcciones manuales en `scripts/migracion-v2/correcciones.json`.
- ✅ Migración ejecutada con `--escribir` (15/12/2026) en los 4 hogares. El Palomar: 10 secciones (nueva «Medicamentos», eliminada «Alvaro»), 244 productos (Papas = Patatas), 82 recetas, 64 fotos, 247 días de menú (21 huecos «fuera de casa»). La v1 sigue intacta.
- Script de migración v1 → v2 (Admin SDK), con limpieza:
  - fusionar productos duplicados (Brocoli/Brócoli…), quitar cantidades y emojis de los nombres, corregir categorías;
  - deduplicar categorías;
  - `comidas` → `menu` con tipos (detectar sobras repetidas y comidas fuera cuando sea posible);
  - fotos de `recetas.photoData` → `thumb` + `recetaFotos`.
- Backup completo antes de migrar.

### Fase 3 · Pantallas (en este orden)
1. ✅ Hogar: crear, unirse con **código corto**, miembros (probado en emulador con usuarios de prueba: crear código → unirse → quitar miembro → anular).
2. ✅ **Compra** (offline, catálogo con autocompletado, secciones con icono propio; probado en emulador también sin conexión). Pendiente para el punto 5: acceso a «De temporada» desde la cabecera y marca de temporada en el autocompletado.
3. ✅ **Menú** semanal (receta / texto / fuera / sobras; añadir ingredientes a la compra; recetas ordenadas por uso en esa franja; «repite» si es la misma receta que el día anterior). Cada día es una tarjeta grande con comida y cena lado a lado y **foto grande** (se carga la foto de `fotos/`, con la miniatura mientras llega), como en la v1. Probado en emulador y aprobado por Juan. Las notas de los huecos se eliminaron (decisión de Juan).
4. ✅ **Recetas**: rejilla con foto, buscador (nombre o ingrediente) y filtro almuerzo/cena; detalle con ingredientes → compra; alta/edición/borrado con foto (cámara o galería), aviso al salir sin guardar; **compartir** un enlace desde TikTok, Instagram… abre «Nueva receta» con el enlace puesto (también con la app cerrada). Probado en emulador (4dd4de0 · fe4534d · 7af0d56 · 0e2bafe).
5. ✅ **Catálogo, secciones y temporada**: desde Compra, «De temporada» (por mes y tipo, con barra del año y «+» para apuntar a la compra; marca EN SU PUNTO / DE TEMPORADA en el autocompletado); desde Ajustes → Compra, «Catálogo» (es mantenimiento; productos: buscar, renombrar —también en la lista—, cambiar de sección, borrar; secciones: reordenar, renombrar, icono, crear, borrar pasando sus productos a Varios). Probado en emulador (52232f2 · 75dfd90 · dd7c090).
6. ✅ **Inicio**: hoy y mañana con comida y cena y su foto grande (las mismas tarjetas que el Menú, con «REPITE»); pulsar una receta la abre y un hueco que no es receta lleva al Menú. Debajo, «Compra» con lo que queda por coger (número y primeros productos), que lleva a Compra. Probado en emulador.
7. ✅ **Ajustes**: tu nombre y correo, hogar y miembros, invitar con código, Catálogo, otros hogares, versión de la app y política de privacidad; salir del hogar y cerrar sesión con confirmación. Probado en emulador (cambiar nombre, privacidad, cerrar sesión, salir del hogar; datos restaurados).

**Fase 3 terminada.** «Quitar lo cogido» y renombrar una sección, probados de punta a punta en la Fase 4.

#### ▶ Siguiente paso: Fase 4 (publicar)

**Hecho y probado (16 dic 2026)**
- «Quitar lo cogido» y renombrar sección probados de punta a punta en el emulador.
- `firestore.v2.rules`: 55 pruebas en el emulador de Firestore (`scripts/pruebas/reglas.test.js`), todas bien. Los datos v2 actuales cumplen las validaciones (miniatura máx. 15 KB, foto máx. 143 KB).
- Migración en simulación: 10 secciones, 244 productos, 82 recetas, 247 días de menú.
- AAB firmado (`./gradlew bundleRelease`, versionCode 8) compila.
- `www/privacy.html` actualizada (sin Calendario ni Tareas; fotos de recetas; cómo borrar la cuenta, en `privacy.html#borrar-cuenta`: es la URL para «Eliminación de cuentas» en Play Console).
- **Borrar mi cuenta** en Ajustes (`CuentaRepository`): pide de nuevo la cuenta de Google, borra los hogares donde es el único miembro, traspasa los que tenga como dueño y borra perfil y cuenta. Probado de punta a punta en el emulador (también un segundo intento tras uno cortado a medias). Las reglas v2 permiten borrar el propio perfil y que el dueño traspase el hogar (66 pruebas). El traspaso de dueño solo está probado en las reglas, no en la app. **No probarlo con una cuenta real: la borra de verdad.**

**Orden de publicación** (cada paso depende del anterior)
1. Subir la rama `v2` a GitHub (copia de seguridad; hasta ahora solo existe en local).
2. Juan sube el AAB al canal de **pruebas internas** de Play y actualiza la ficha «Seguridad de los datos» (quitar Calendario; añadir fotos). Lo instala en su móvil y prueba con su cuenta real.
✅ **Pasos 1–3 hechos el 16 dic 2026**: v2 en pruebas internas y en beta cerrada («Prueba cerrada - Alpha», aprobada por Google); ficha de Seguridad de los datos y URL de borrado actualizadas (`privacy.html` llevada a `main` y publicada); migración escrita; reglas v2 desplegadas (con `firebase login` de Juan: la service account de Firebase no tiene permiso sobre las reglas) y comprobadas en la app (lee y escribe). Apareció un hogar «Mi Hogar» de una cuenta «Vern» (verncrow…, alta el 16 dic a las 14:06, 40 min después de publicar en pruebas internas): probablemente una cuenta de pruebas de Google; vacío, se deja.

3. Promocionar a **beta cerrada**. En cuanto esté disponible (la v1 pedirá actualizar):
   - `node scripts/migracion-v2/migrar.js --escribir` (trae los datos más recientes de la v1; reescribe las colecciones v2).
   - Desplegar las reglas v2 (antes `firestore.v2.rules`, ahora `firestore.rules`) (desde ese momento la v1 deja de funcionar).
✅ **Paso 4 (Firestore) hecho el 16 dic 2026**: borradas las colecciones v1 (raíz: categorias, comidas, compra, productos, recetas, tareas y las 2 invitaciones v1; en cada hogar: categorias, comidas, compra, productos, recetas, invitaciones) y el hogar Kabehouse (a Kb se le quitó el hogar del perfil). Copia completa antes de borrar (757 documentos + Kabehouse) en `C:\Users\juang\Documents\el-palomar-copia-v1-2026-12-16\`. **Los usuarios de prueba se mantienen** (decisión de Juan: habrá más cambios). Queda retirar Alexa: skill en la consola de Alexa, Lambda `el-palomar-alexa` en AWS y su clave de service account en Google Cloud (la que tenga la variable `FIREBASE_SERVICE_ACCOUNT` de la Lambda; no desactivar la `f2ea8d5793…`, que usan los scripts locales).

4. Con todos en la v2: `node scripts/pruebas/entrar.js --quitar`, borrar las colecciones v1, retirar Alexa (clave de la service account, Lambda, skill).
   - Borrar también el hogar **Kabehouse** (`k3lXT4TRLq761wiBe9Wc`, decisión de Juan): un solo miembro («Kb»), creado el 17 abr 2026, último acceso el 6 may 2026 y sin datos propios (solo las 8 categorías por defecto). Borrar el hogar con sus subcolecciones; su cuenta no se toca (si vuelve, verá «Tu hogar» y podrá crear uno).
✅ **Paso 5 hecho el 16 dic 2026**: Alexa retirada (Lambda, rol, logs y skill, por Juan con Claude Desktop); repo limpio (fuera la v1, Capacitor, Alexa, scripts v1 y `migrar.js`, que ya no debe ejecutarse porque la v1 no existe); `v2` fusionada en `main`. **La v2 queda publicada: Fase 4 terminada.**

5. Limpiar el repo (`www/` salvo `privacy.html`, que GitHub Pages publica desde `www/` al subir a `main`; Capacitor, `alexa-skill/`, `index.js`, `lambda-deploy.zip`, `EL_PALOMAR_HOGAR_ID.txt`) y fusionar `v2` en `main`.

### Fase 4 · Publicación y limpieza (lista original)
- Canal de pruebas internas → beta cerrada.
- Probar `firestore.v2.rules` con el emulador de Firestore y desplegarlas como `firestore.rules`.
- Ejecutar la migración justo al publicar (la v1 fuerza la actualización desde Play).
- Borrar las colecciones v1 (de cada hogar y las copias antiguas que quedan en la raíz: `compra`, `recetas`, `productos`…).
- Retirar Alexa: desactivar la clave de la service account, borrar la Lambda y la skill.
- Actualizar `privacy.html` (aún menciona Google Calendar, que la v2 ya no usa) y publicarla en la rama que sirve GitHub Pages.
- Limpiar el repo: `www/`, Capacitor, `alexa-skill/`, `index.js` raíz, `lambda-deploy.zip`, `EL_PALOMAR_HOGAR_ID.txt`. Mantener solo `privacy.html` en GitHub Pages (Play la exige).

## 6. Pendiente / más adelante
- Integración por voz o domótica, según el ecosistema que haya en casa.
- Widget de la compra en la pantalla de inicio.
- Notificaciones (p. ej. "Laura ha añadido 5 cosas").
