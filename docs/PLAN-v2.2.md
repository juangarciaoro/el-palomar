# Plan v2.2

Plan vivo: se va ampliando con lo que Juan quiera hacer. Cada punto pasa por **Decidido → Hecho**.
Publicación: GitHub → Actions → «Publicar en Play» (`internal` para probar, `alpha` para la beta de casa).

## Ya publicado en la 2.1 (versionCode 10, 16 dic 2026)
- Engranaje en Inicio para abrir Ajustes.
- Semana del menú configurable por hogar (día y franja de inicio; el final se calcula).
- CI/CD: pruebas en cada push y publicación en Play desde GitHub.

---

## Decidido

### 1. Sugerencias al elegir plato
Al pulsar un hueco del menú, sin escribir nada, la lista de recetas empieza con **SUGERENCIAS** (unas 5) y debajo **TODAS** como ahora. Al escribir en el buscador se comporta como buscador normal.

**Orden de las sugerencias** (de más a menos peso):
1. **Franja**: solo recetas que encajan con comida/cena (como hoy).
2. **No repetir**: baja si ya está en esta semana o se comió hace menos de **2 semanas**. «Repite» y «sobras» siguen igual (el puchero no se ve afectado).
3. **Temporada** del mes del hueco (no del mes actual: planificar la semana que viene en otro mes cuenta):
   - +2 por ingrediente en su mejor momento (`optimo`), +1 si solo está en temporada (`meses`).
   - −2 por ingrediente del catálogo de temporada que esté **fuera** de temporada (p. ej. el gazpacho en diciembre).
   - Los productos que están casi todo el año (10 meses o más: cebolla, patata, plátano, zanahoria) no cuentan.
4. **Costumbre**: más hechas en esa franja (`usosComida` / `usosCena`).

**Cada sugerencia explica por qué sale**, en una línea: «de temporada: alcachofas» · «hace 6 semanas» · «la hacéis a menudo en comida». Las recetas fuera de temporada lo avisan («fuera de temporada: tomate, pepino») y bajan, pero se pueden elegir igual.

**Datos y detalles técnicos**
- Historial: leer el menú de las últimas ~8 semanas (además de la semana visible) para calcular «hace X días».
- Casar ingredientes con `productos-temporada` usando `Normalizacion.clave` (ya junta plurales: «Puerros» = «Puerro»).
- Alias para lo que no casa: Col → Repollo (revisar más al implementarlo). Almejas y bacalao no están en el catálogo de temporada: valorar añadirlos con el script de temporada.
- Lógica pura en `data/modelo` (p. ej. `Sugerencias.kt`) con pruebas JUnit: puntuación, desempates, «hace poco», fuera de temporada.
- Comprobado con los datos reales (dic 2026): sin contar los productos de todo el año, 33 de 82 recetas tienen algo de temporada en diciembre, 27 en abril y 53 en julio (44 en su mejor momento).

### 2. Pantalla siempre encendida en la Compra
Mientras la pestaña Compra está a la vista, el móvil no se apaga solo (para tener la lista abierta en el súper).
- Solo en la Compra: al cambiar de pestaña, salir de la app o bloquear con el botón, vuelve a apagarse como siempre.
- Sin interruptor en Ajustes de momento; si gasta demasiada batería o molesta, se añade.
- Técnica: `keepScreenOn` de la vista en un `DisposableEffect` de `CompraScreen` (sin permisos ni librerías).

### 3. Widgets: lista de la compra y menú de hoy
**Pendiente: visto bueno de Juan a la librería Glance** (`androidx.glance:glance-appwidget`, oficial de Google; trae WorkManager). Sin ella habría que usar RemoteViews a mano.

**Widget de la compra**
- Lo que queda por coger, agrupado por sección, con el contador arriba; más o menos productos según el tamaño del widget.
- Tocar un producto lo marca como cogido sin abrir la app (offline: se guarda y se envía después).
- Botón «+» que abre la app en «¿Qué falta?» (o en el micrófono si se hace el punto 4).

**Widget del menú de hoy**
- Comida y cena de hoy, con su miniatura si la receta tiene foto.
- Desde las **22:00** muestra el menú de mañana.
- Tocar un plato abre la receta (o el Menú si no es receta).

**Común**
- Hogar activo del usuario; sin sesión: «Abre El Palomar para empezar».
- Actualización: al instante con lo que haces tú en la app; lo que hace otro miembro se ve al refrescar (al abrir la app, cada ~15–30 min con WorkManager, o tocando el widget). No hay avisos al momento: necesitarían servidor (plan Blaze).
- Estilo: colores, esquinas rectas y separadores de la app; la tipografía será la del sistema (los widgets no admiten nuestras fuentes).
- Los datos se leen de Firestore desde el widget (caché local primero), sin pasar por la UI.

---

## Propuesto, pendiente de que Juan confirme

### 4. Añadir a la compra por voz
- Botón de micrófono junto a «¿Qué falta?»: «arroz, leche y dos de tomate» → tres productos con su cantidad y sección. Reconocimiento de voz del propio Android (sin librerías ni servidor).
- Acceso directo «Añadir por voz» al mantener pulsado el icono de la app (se puede arrastrar a la pantalla de inicio).
- «Ok Google, añade arroz» de verdad no es posible aún: Gemini solo abre AppFunctions a apps de terceros en vista previa privada (y exige Android 16). Revisar cuando se abra.

---

## Ideas sin decidir (de la revisión del 16 dic 2026)

**Planificar y comprar**
- Comprar para la semana: juntar los ingredientes de todas las recetas del menú, sin los ya apuntados, con resumen antes de añadir.
- Copiar una semana anterior.
- «La última vez: hace X» también en la ficha de la receta (sale gratis con el historial del punto 1).

**Uso rápido**
- Recordatorios locales («mañana empieza la semana y quedan 4 huecos»), sin servidor. Avisos de lo que hace otro miembro no: necesitan servidor (plan Blaze).

**Mantenimiento**
- Crashlytics (gratis en Spark) para ver los fallos de la beta.
- Rotar la clave `f2ea8d5793…` de la service account de Firebase (estuvo 8 meses en AWS).
- Copia de seguridad local de los hogares (no en GitHub: el repo es público).
- Borrar hogares de prueba («prueba», «Hogar de prueba», «Mi Hogar») y probar en la app el traspaso de dueño al borrar la cuenta.
