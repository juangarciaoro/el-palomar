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
  menu/{YYYY-MM-DD}         comida, cena: { tipo: receta|texto|fuera|sobras, recetaId?, texto, notas } | null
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
3. ✅ **Menú** semanal (receta / texto / fuera / sobras; añadir ingredientes a la compra; recetas ordenadas por uso en esa franja; «repite» si es la misma receta que el día anterior). Cada día es una tarjeta grande con comida y cena lado a lado y **foto grande** (se carga la foto de `fotos/`, con la miniatura mientras llega), como en la v1. Probado en emulador y aprobado por Juan. Pendiente: las notas de cada hueco se conservan pero aún no se muestran ni editan.
4. ✅ **Recetas**: rejilla con foto, buscador (nombre o ingrediente) y filtro almuerzo/cena; detalle con ingredientes → compra; alta/edición/borrado con foto (cámara o galería), aviso al salir sin guardar; **compartir** un enlace desde TikTok, Instagram… abre «Nueva receta» con el enlace puesto (también con la app cerrada). Probado en emulador (4dd4de0 · fe4534d · 7af0d56 · 0e2bafe).
5. ✅ **Catálogo, secciones y temporada**: desde Compra, «De temporada» (por mes y tipo, con barra del año y «+» para apuntar a la compra; marca EN SU PUNTO / DE TEMPORADA en el autocompletado); desde Ajustes → Compra, «Catálogo» (es mantenimiento; productos: buscar, renombrar —también en la lista—, cambiar de sección, borrar; secciones: reordenar, renombrar, icono, crear, borrar pasando sus productos a Varios). Probado en emulador (52232f2 · 75dfd90 · dd7c090).
6. ✅ **Inicio**: hoy y mañana con comida y cena y su foto grande (las mismas tarjetas que el Menú, con «REPITE»); pulsar una receta la abre y un hueco que no es receta lleva al Menú. Debajo, «Compra» con lo que queda por coger (número y primeros productos), que lleva a Compra. Probado en emulador.
7. ✅ **Ajustes**: tu nombre y correo, hogar y miembros, invitar con código, Catálogo, otros hogares, versión de la app y política de privacidad; salir del hogar y cerrar sesión con confirmación. Probado en emulador (cambiar nombre, privacidad, cerrar sesión, salir del hogar; datos restaurados).

**Fase 3 terminada.** Huecos conocidos para más adelante: las notas de cada hueco del menú no se ven ni se editan; «Quitar lo cogido» y renombrar una sección no se han probado de punta a punta.

#### ▶ Siguiente paso: Fase 4
- Probar la app entera con tu cuenta real en el emulador o en el móvil antes de publicar.

### Fase 4 · Publicación y limpieza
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
