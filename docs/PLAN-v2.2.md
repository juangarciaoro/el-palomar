# Plan v2.2

Plan vivo: se va ampliando con lo que Juan quiera hacer (descartado: las ideas de la revisión del 16 dic que no están aquí y añadir a la compra por voz). Cada punto pasa por **Decidido → Hecho**.
Publicación: GitHub → Actions → «Publicar en Play» (`internal` para probar, `alpha` para la beta de casa).

## Ya publicado en la 2.1 (versionCode 10, 16 dic 2026)
- Engranaje en Inicio para abrir Ajustes.
- Semana del menú configurable por hogar (día y franja de inicio; el final se calcula).
- CI/CD: pruebas en cada push y publicación en Play desde GitHub.

---

## Decidido

### 1. Sugerencias al elegir plato ✅ hecho
Al pulsar un hueco del menú, sin escribir nada, la lista de recetas empieza con **SUGERENCIAS** (unas 5) y debajo **TODAS** como ahora. Al escribir en el buscador se comporta como buscador normal.

**Orden de las sugerencias** (de más a menos peso):
1. **Franja**: solo recetas que encajan con comida/cena (como hoy).
2. **No repetir**: baja si ya está en esta semana o se comió hace menos de **2 semanas**. «Repite» y «sobras» siguen igual (el puchero no se ve afectado).
3. **Temporada** del mes del hueco (no del mes actual: planificar la semana que viene en otro mes cuenta):
   - +2 por ingrediente en su mejor momento (`optimo`), +1 si solo está en temporada (`meses`).
   - −2 por ingrediente del catálogo de temporada que esté **fuera** de temporada (p. ej. el gazpacho en diciembre).
   - No cuentan los productos que están casi todo el año (9 meses o más: cebolla, patata, plátano, zanahoria, lechuga) ni los que se usan para condimentar (ajo, limón).
4. **Costumbre**: más hechas en esa franja (`usosComida` / `usosCena`).

**Cada sugerencia explica por qué sale**, en una línea: «de temporada: alcachofas» · «hace 6 semanas» · «la hacéis a menudo en comida». Las recetas fuera de temporada lo avisan («fuera de temporada: tomate, pepino») y bajan, pero se pueden elegir igual.

**Datos y detalles técnicos**
- Historial: leer el menú de las últimas ~8 semanas (además de la semana visible) para calcular «hace X días».
- Casar ingredientes con `productos-temporada` usando `Normalizacion.clave` (ya junta plurales: «Puerros» = «Puerro»).
- Alias para lo que no casa: Col → Repollo (revisar más al implementarlo). Almejas y bacalao no están en el catálogo de temporada: valorar añadirlos con el script de temporada.
- Lógica pura en `data/modelo` (p. ej. `Sugerencias.kt`) con pruebas JUnit: puntuación, desempates, «hace poco», fuera de temporada.
- Comprobado con los datos reales (dic 2026): sin contar los productos de todo el año, 33 de 82 recetas tienen algo de temporada en diciembre, 27 en abril y 53 en julio (44 en su mejor momento).

### 2. Pantalla siempre encendida en la Compra ✅ hecho
Mientras la pestaña Compra está a la vista, el móvil no se apaga solo (para tener la lista abierta en el súper).
- Solo en la Compra: al cambiar de pestaña, salir de la app o bloquear con el botón, vuelve a apagarse como siempre.
- Sin interruptor en Ajustes de momento; si gasta demasiada batería o molesta, se añade.
- Técnica: `keepScreenOn` de la vista en un `DisposableEffect` de `CompraScreen` (sin permisos ni librerías).

### 3. Widgets: lista de la compra y menú de hoy ✅ hecho
Con la librería Glance (`androidx.glance:glance-appwidget` 1.1.1, oficial de Google), aprobada por Juan. Código en `widget/`.

**Widget de la compra**
- Lo que queda por coger, agrupado por sección, con el contador arriba; más o menos productos según el tamaño del widget.
- Tocar un producto lo marca como cogido sin abrir la app (offline: se guarda y se envía después).
- Botón «+» que abre la app en «¿Qué falta?».

**Widget del menú de hoy**
- Comida y cena de hoy, con su miniatura si la receta tiene foto.
- Desde las **22:00** muestra el menú de mañana.
- Tocar un plato abre la receta (o el Menú si no es receta).

**Común**
- Hogar activo del usuario; sin sesión: «Abre El Palomar para empezar».
- Actualización: al salir de la app (se repintan con lo último), cada 30 min (el mínimo de Android) y al tocarlos; mientras el widget está activo escucha Firestore, así que lo marcado se ve al momento. Lo que hace otro miembro llega en esos refrescos: avisos al instante necesitarían servidor (plan Blaze).
- Estilo: colores y separadores de la app, con cabecera cobalto y franja albero; la tipografía es la condensada del sistema (los widgets no admiten nuestras fuentes). Las esquinas las redondea el lanzador de Android.
- Los datos se leen de Firestore desde el widget (servidor con 6 s de margen; si no hay red, la caché local), sin pasar por la UI.
- Al tocar, la app se abre en su sitio con un extra `destino` en el Intent (lo atiende `AppPrincipal`, como los enlaces compartidos).

### 4. En la compra, para qué platos es cada cosa ✅ hecho
Debajo de cada producto de la lista, una línea con los platos del menú que lo llevan y el día: *Cebolla* → «Lentejas (jue) · Arroz campero (sáb)».
- Menú que se mira: **de hoy al final de la semana del menú** (lo que se va a cocinar con esa compra; respeta el inicio de semana del hogar).
- Un plato repetido sale una vez con todos sus días: «Puchero (mié, jue, vie)».
- Solo huecos con receta (no texto libre, fuera de casa ni sobras).
- Casar ingrediente y producto de la lista: primero por `productoId` y, si no, por nombre normalizado (la misma regla que `CompraRepository.estaEnLista`).
- Lógica pura en `data/modelo` con pruebas JUnit; la Compra observa además el menú y las recetas.

### 5. Encuadrar la foto de una receta ✅ hecho
Al elegir foto (galería o cámara) se abre una pantalla para encuadrarla, como la foto de perfil de WhatsApp: marco cuadrado, la foto se mueve con el dedo y se acerca pellizcando (hasta ×5), y nunca deja huecos en el marco. Se guarda solo lo encuadrado.
- Sin librerías: `ui/recetas/EncuadreFoto.kt` (cálculos puros en `Encuadre`, con pruebas en `EncuadreTest`).
- Cuadrado porque las fotos se ven en proporciones entre 1:1 y 1,3:1; en las más apaisadas se recorta un poco arriba y abajo.
- Solo al poner una foto nueva; para reencuadrar una ya guardada, se vuelve a elegir.

### 6. Mover platos en el menú ✅ hecho
Pulsación larga sobre un plato (o «Mover a otro hueco» en su hoja) → el plato se marca en albero y abajo aparece «Moviendo «…» · toca dónde ponerlo». Al tocar otro hueco: si está vacío se mueve; si tiene plato, se intercambian. Se puede cambiar de semana mientras tanto. «Cancelar» o atrás lo anulan.
- Se eligió este «modo mover» en vez de arrastrar: arrastrar por una lista larga con desplazamiento automático es frágil y difícil con el pulgar.
- Se guarda en un único batch (`MenuRepository.mover`). Mover no cuenta como un uso nuevo de la receta.

## Calidad de vida (elegidas por Juan el 16 dic 2026)
Descartadas de la misma propuesta: varios productos de una vez, pasar la lista por WhatsApp y vibrar al marcar.

### 7. Deshacer ✅ hecho
Tras quitar un producto, quitar lo cogido, vaciar o cambiar un hueco del menú o mover un plato, aparece abajo durante unos segundos un aviso con «Deshacer». Marcar como cogido no lo necesita: el producto se queda tachado y se desmarca con otro toque.
- Con el deshacer, «Quitar lo cogido» ya no pide confirmación. Componente `ui/components/Deshacer.kt` (solo se guarda la última acción; el aviso dura 5 s).

### 8. Aviso «sin conexión» ✅ hecho
Franja discreta mientras el móvil no tiene red: «Sin conexión · se enviará todo al volver la red». La app ya funciona sin red; esto solo lo hace visible.
- `data/Conexion.kt` (aviso tras 2 s sin red, para no parpadear al cambiar de wifi a datos) y `ui/components/AvisoSinConexion.kt`, encima de la barra de pestañas. Permiso `ACCESS_NETWORK_STATE`.

### 9. «Lo de siempre» en la compra ✅ hecho
Con la caja «¿Qué falta?» vacía, accesos rápidos a los productos que más añadís y que no están ya pendientes; un toque los añade. Cada producto del catálogo cuenta sus veces (`usos`, sin cambiar las reglas).
- Salen al tocar la caja sin escribir: hasta 10 productos añadidos al menos 2 veces (`data/modelo/LoDeSiempre.kt`, con pruebas). Los contadores empiezan en cero con esta versión, así que los accesos irán apareciendo con el uso.

### 10. «Poner en el menú» desde la receta ✅ hecho
En la ficha de una receta, un botón que deja elegir día (de hoy a dos semanas) y comida o cena, enseñando lo que ya hay en cada hueco (se sustituye).
- Hoja `ui/recetas/HojaPonerEnMenu.kt`: borde azul en las franjas que encajan con el momento de la receta y amarillo donde ya está. Se puede deshacer, y al deshacer también se descuenta el uso de la receta (igual en el menú).

### 11. Aviso de versión nueva ✅ hecho
La v1 avisaba de las versiones nuevas de Play y la v2 lo había perdido. Vuelve con la actualización **flexible** de Google Play (`Actualizaciones.kt`, librería `play:app-update`): al abrir, Google pregunta si actualizar (una vez por versión), se descarga en segundo plano y al terminar sale la franja «Versión nueva descargada · REINICIAR». Funciona a partir de la 2.2.3 y solo con la app instalada desde Play.
