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

## Sección Bebé (decidida por Juan el 19 dic 2026)
Maqueta con el estilo actual: https://claude.ai/artifact/545bK9mPxrVVaSGkvvw4fY

### 12. Sección Bebé ✅ hecho (publicada en la 2.3, 19 dic 2026)
Tomas de biberón, sueño y alimentos que va probando, compartidos al momento entre los miembros del hogar.

**Activación y ajustes** (Ajustes → Secciones del hogar, solo admins)
- Interruptor «Bebé»: **apagado por defecto en todos los hogares**. En El Palomar lo enciende Claude al desplegar. Apagarlo no borra nada.
- Encendida, aparece una 5.ª pestaña **«Bebé»** con tres apartados: **Tomas · Sueño · Alimentos**.
- **Nombre y fecha de nacimiento**, opcionales. Sin nombre, la cabecera dice «Bebé». Con fecha, el subtítulo muestra la edad («6 meses»).
- **Apuntar cantidad (ml)**: opcional, apagado por defecto. Encendido, tras «A comer» salen botones rápidos (90 · 120 · 150 ml y «otra»).

**Tomas**
- Botón grande **«A COMER»** fijo abajo: guarda la hora y quién la apuntó, con «Deshacer».
- Arriba, «Última toma hace 2 h 40 min · a las 14:00 · la dio Laura».
- Cifras del día: tomas de hoy, media entre tomas y la más larga. Lista de hoy con papelera en cada toma (con deshacer). Pulsación larga para **cambiar la hora**.
- **«La semana»**: barras de tomas por día y tabla día a día (tomas, media, más larga).
- Los días van **de medianoche a medianoche**. El intervalo de la primera toma del día se cuenta desde la última de la víspera.

**Sueño**
- Un botón que alterna **«SE HA DORMIDO» / «SE HA DESPERTADO»**. Mientras duerme: «Dormido desde las 15:10 · 1 h 30».
- Cifras del día: horas dormidas en total, número de siestas y el sueño más largo. Lista con borrar (con deshacer) y cambiar las horas de inicio y fin.
- Un sueño que cruza la medianoche se reparte entre los dos días.
- **«La semana» del sueño**, como la de las tomas: dormido al día, siestas al día y la mejor noche; barras de horas dormido por día; tabla día a día (dormido, siestas, noche). «Noche» es el sueño largo que acaba esa mañana, contado entero.

**Alimentos** (alimentación complementaria)
- «¿Qué ha probado?» + tres caras (**le gusta · ni fu ni fa · no le gusta**): un toque lo apunta.
- Se guarda **cada vez que lo prueba**. La lista enseña la última cara, cuántas veces y la fecha de la última.
- Marca de **alérgeno**, que viene puesta sola para huevo, leche, pescado, marisco, gluten/trigo, frutos secos, cacahuete, soja y sésamo, y se puede cambiar. Casilla **«le ha sentado mal»** con nota → etiqueta «vigilar».
- Filtros: todos · le gusta · no le gusta · a vigilar. Lista **«por probar»**: alimentos apuntados sin probar todavía.
- Ficha de cada alimento con su historial y «¿lo ha vuelto a probar hoy?». Se pueden borrar pruebas y alimentos.

**Widgets** (Glance, junto a los de compra y menú)
- Al tocarlo **registra la toma directamente**, sin abrir la app. Muestra la hora de la última toma y las de hoy, nunca «hace X min»: Android no refresca los widgets lo bastante a menudo.
- Tras tocar: «Apuntada 16:40 · DESHACER» durante 2 minutos. Un segundo toque en menos de 1 minuto se ignora, y «DESHACER» no hace caso a toques en el primer segundo y medio (sería un doble toque sin querer).
- Tomas y sueño son widgets de 2 × 2. Si la sección está apagada, el widget lo dice y abre Ajustes.
- **Widget del sueño**: «Duerme desde 15:10 · SE HA DESPERTADO» o «Despierto desde 16:40 · SE HA DORMIDO», con lo dormido hoy. Mismo deshacer de 2 minutos.
- **Widget combinado** (4 × 2): última toma con «A COMER» y sueño con su botón, uno al lado del otro.

**Datos**
- Campo `bebe` del hogar: `{activo, nombre?, nacimiento? (yyyy-MM-dd), ml}`. Lo cambian los admins (regla nueva `bebeValido`).
- Colecciones nuevas bajo `hogares/{id}`:
  - `bebeTomas`: `{hora, uid, quien, ml?}`;
  - `bebeSueno`: `{inicio, fin?, uid, quien}`;
  - `bebeAlimentos`: `{nombre, nombreNorm, alergeno, porProbar, pruebas: [{fecha, cara, reaccion, nota?}]}`.
- Las leen y escriben los miembros, con validación de tipos. Se prueban con `reglas.test.js`, y el **despliegue de reglas se hace con permiso de Juan**.
- Lógica pura en `data/modelo/Bebe.kt` (estadísticas por día, reparto del sueño a medianoche, intervalos, alérgenos), con pruebas JUnit.
- Política de privacidad (`www/privacy.html`): datos del bebé añadidos.

**Orden de trabajo** (commit y push tras cada parte):
1. Ajustes, modelo y reglas.
2. Tomas y la semana.
3. Widget de tomas.
4. Sueño y sus widgets (sueño y combinado).
5. Alimentos.
6. Privacidad.
7. Publicar: 2.3 en internal (versionCode 18) y alpha (versionCode 19), 19 dic 2026.

### 14. Bebé: días y semanas anteriores, y noche de 22:00 a 9:00 (decidido por Juan el 21 dic 2026)
**Vista del día (tomas y sueño)**
- Debajo de las cifras, una fila **‹ JUEVES 17 ›** con flechas de 48 dp, para ir hasta **6 días atrás** (los 7 días de «La semana»). La flecha › se apaga en hoy. El título de la lista pasa de «Hoy» al día elegido («Ayer», «Jueves 17»).
- Con el día cambian:
  - las cifras;
  - la franja de 0 a 24 h del sueño;
  - la lista, donde se puede seguir borrando y corrigiendo.
- No cambian:
  - el bloque de arriba («Última toma hace…», «Duerme desde…»);
  - los botones «A COMER» y «SE HA DORMIDO», que siempre apuntan ahora.
- Cada apartado recuerda su día mientras se está en la pantalla.
- En «La semana», tocar un día de la tabla de la semana actual abre ese día.
- Cifras del sueño: **Dormido · Siestas · Noche**. Noche es la suma de la noche que acabó esa mañana; sustituye a «El más largo».

**«La semana»**
- **‹ Del 15 al 21 ›** en la cabecera, para ir hasta **3 semanas atrás** (4 en total).
- Las semanas son bloques de 7 días que acaban hoy (la actual: hoy y los 6 anteriores).
- El color de «hoy» y la nota «hoy va en curso» solo salen en la semana actual.
- La app carga 29 días en lugar de 8 (unas 400 lecturas al abrir la sección).

**Noche y siestas**
- **Noche**: todo sueño que toque la franja de **22:00 a 9:00**, empiece y acabe cuando sea. Por ejemplo, de 20:30 a 23:00 o de 8:30 a 10:15. Tocarla «por poco» también cuenta: de 21:50 a 22:05 es noche.
- **Siesta**: lo que no toca la franja. Acabar justo a las 22:00 o empezar justo a las 9:00 no la toca.
- **La noche se apunta al día en que acaba por la mañana** (la del domingo al lunes va en el lunes).
- **Su duración es la suma de sus sueños enteros**, sin los ratos despierto: despertarse a las 3:00 y volver a dormirse es una sola noche. Si un sueño tocara dos franjas, cuenta en la primera.
- El sueño en curso ya cuenta, hasta ahora.
- Se quita la regla anterior (al menos 3 h y acabar antes de mediodía).
- «Mejor noche» es la de más suma.
- En la lista del día, cada sueño dice «Noche» o «Siesta».
- «Dormido» sigue contando de medianoche a medianoche.

**Orden de trabajo** (commit y push tras cada parte):
1. ✔ Regla de la noche en `Bebe.kt` y sus pruebas JUnit.
2. ✔ Días anteriores en la vista del día y abrir un día desde la tabla.
3. ✔ Semanas anteriores en «La semana».
4. ✔ Prueba en el emulador con 4 semanas de datos de prueba en un hogar temporal, ya borrado (22 dic 2026). Bien: selector de días con límites, cambio de día a medianoche, casos de 21:50–22:05 y 20:30–23:00, 4 semanas y abrir un día desde la tabla.
5. Publicar solo cuando lo pida Juan.

## Alexa ⇄ compra (planteado por Juan el 19 dic 2026)

### 13. Lista de la compra sincronizada con Alexa, a través de Home Assistant ✅ hecho (en marcha en casa desde el 20 dic 2026, versión 0.2.1)
Juan dice «Alexa, añade leche a la lista de la compra» y la leche aparece en la compra de la app. Lo que se apunta en la app aparece en la lista de Alexa. Lo cogido se marca en los dos sitios.

**Por qué así**
- Desde julio de 2024 Amazon ya no deja a otras apps leer ni escribir su lista de la compra.
- Una skill propia obligaría a decir «Alexa, dile a El Palomar…»: Juan la descarta porque es menos usable.
- Juan tiene **Home Assistant** en casa, y su integración oficial **Alexa Devices** ya expone la lista de Alexa como una lista de tareas. Lo comprobó Claude Desktop el 19 dic 2026:
  - Home Assistant OS 18.5 en una Raspberry Pi 5, Core 2026.12.3, Python 3.14.
  - Lista: `todo.juangarciaoro_gmail_com_lista_de_la_compra` (amazon.es). Se puede leer, añadir, completar y borrar desde Home Assistant, sin errores.
  - Retrasos: de Alexa a Home Assistant, menos de 30 s; de Home Assistant a la app de Alexa, menos de 1 min.
  - Cada elemento tiene `{summary, uid, status}`. Alexa cambia las mayúsculas («Prueba Palomar» vuelve como «Prueba palomar»), así que se compara por nombre normalizado y se identifica por `uid`.
  - Solo devuelve 100 elementos, y ahora hay 96 completados.
  - La lista de Alexa Media Player (HACS) no se usa: pasa todo a minúsculas y va más lenta.
- **Sin cantidades**: a Alexa solo va el nombre. Lo que llega de Alexa entra con 1 unidad.
- **Sin cambios en la app ni en las reglas.** Todo vive en Home Assistant, que escribe en Firestore con una cuenta de servicio. Las cuentas de servicio no pasan por las reglas.

**Qué se construye**: una integración personalizada de Home Assistant, «El Palomar»
- Está escrita en Python, en `custom_components/el_palomar/` en la raíz del repo, con `hacs.json`.
- Se instala y se actualiza desde HACS («Marketplace») como repositorio personalizado. Así no hay que copiar archivos con File editor en cada cambio.
- **Configuración desde la interfaz** de Home Assistant:
  - se pega la clave JSON de una **cuenta de servicio nueva y solo para esto**, con el rol «Cloud Datastore User», no la de administración;
  - se elige el hogar (El Palomar);
  - se elige la lista de Alexa.
  - La clave se guarda en Home Assistant y nunca en git. La crea y la pega Juan.
- **Lectura de la app en tiempo real**:
  - Usa un *listener* de Firestore sobre `hogares/{id}/lista` con la librería oficial `google-cloud-firestore`, la misma vía que usa la app.
  - Solo gasta lecturas cuando algo cambia, porque el plan Spark tiene 50 000 al día.
  - Si esa librería no se instala en la Raspberry, el plan B es consultar Firestore por REST cada 5 min. Eso supone unos 8 600 lecturas al día y hasta 5 min de retraso de la app a Alexa.
- **Lectura de Alexa**: el estado de la entidad de Alexa Devices, que ya consulta Amazon por su cuenta. No gasta nada.
- **Extra**: la compra de la app aparece también como lista de tareas en Home Assistant, para verla en sus paneles.

**Reglas de la sincronización**
- Home Assistant guarda una tabla de parejas (id del elemento en la app ⇄ `uid` en Alexa) y el último estado visto de cada uno. Con eso sabe qué ha cambiado y en qué lado, y no entra en bucle.
- **Nuevo en Alexa → app**:
  - el nombre se limpia y normaliza igual que en la app (se pasa a Python `Normalizacion`, con los mismos casos de prueba que Kotlin y JS);
  - si ya está pendiente en la app, solo se emparejan y no se duplica;
  - si no, se añade con la sección de su producto en el catálogo, o en «Varios» si es nuevo. Como en la app, el producto se da de alta en el catálogo y suma un uso para «lo de siempre»;
  - el campo `anadidoPor` se pone a `"alexa"`.
- **Nuevo en la app → Alexa**: se añade con su nombre y se empareja al verlo aparecer en la lista de Alexa, comparando el nombre normalizado.
- **Cogido ⇄ completado**, en los dos sentidos. Si cambia a la vez en los dos lados, gana «cogido».
- **Quitar** un elemento en la app, o **limpiar** lo cogido, lo borra también de Alexa. Lo borrado en la app de Alexa se quita de la app.
- Las unidades y los cambios de sección se quedan solo en la app.
- **Protección**: si desaparecen de Alexa de golpe 3 o más emparejados, y son más de la mitad, no se quitan de la app hasta que sigan sin aparecer 15 minutos. Podría ser un fallo al leer Alexa que la devuelve vacía. Mientras tanto, el interruptor lo avisa; si reaparecen, aunque sea con otro id, se vuelven a emparejar (versión 0.2.1).
- **Primera vez**:
  - los pendientes de Alexa (ahora 4) entran en la app;
  - los pendientes de la app van a Alexa, sin duplicar los que ya coincidan;
  - los completados viejos de Alexa no se importan.
  - Con permiso de Juan, se borran una sola vez los 96 completados de Alexa para no rozar el límite de 100. Después, «limpiar» en la app la mantiene ordenada.

**Pruebas**
- La lógica de emparejar y decidir acciones va en un módulo de Python puro, sin Home Assistant, con pruebas (pytest).
- Las pruebas de normalización comparten casos con las de Kotlin y JS. CI las pasa junto a las demás.
- Prueba real en casa con Juan: añadir por voz, desde la app, marcar, quitar y limpiar.
- Queda por confirmar que un borrado desde Home Assistant se ve en la app de Alexa.

**Orden de trabajo** (commit y push tras cada parte):
1. ✅ Prueba de conexión: integración mínima desde HACS, con la configuración, el listener y el sensor «Compra pendiente». Probada en casa el 19 dic 2026: cambios de la app en el sensor en unos segundos, sobrevive a reinicios, sin errores. `google-cloud-firestore` se instala bien, así que no hace falta el plan B. HACS instala la última release de GitHub: cada versión de la integración se publica con la etiqueta `ha-vX.Y.Z`.
2. ✅ Normalización en Python (`normalizacion.py`), con los casos de Kotlin y JS. Da lo mismo que JS en los 253 nombres reales del catálogo y la lista.
3. ✅ Lógica de sincronización (`sincronizacion.py`) y sus pruebas (`scripts/pruebas-ha`, en CI con `home-assistant.yml`). Incluye una prueba con 300 historias al azar en los dos lados, con Alexa retrasada y fallos: siempre acaban iguales y quietas. Se empareja solo por nombre normalizado exacto: una búsqueda «parecida» confundiría «pasas» con «pasta».
4. ✅ Conectado (`sincronizador.py`, versión 0.2.0): rondas al cambiar la compra o Alexa y cada 30 s; memoria de parejas en `.storage`; escrituras como la app (producto, sección y usos, comprobadas en un hogar temporal); interruptor «Sincronizar con Alexa», apagado al instalar; lista de tareas «Compra». Prueba de la integración entera en un Home Assistant de pruebas, en CI.
5. ✅ Primera sincronización con Juan (20 dic 2026, versión 0.2.1). La lista de Alexa ya estaba vacía, así que no hizo falta limpiarla. Los 4 pendientes de la app se emparejaron en 4,5 s. Retrasos medidos: de voz a la app, 1–2 s; de la app a Alexa, unos 4 s; al marcar, quitar y limpiar, de 3 a 5 s en los dos sentidos. Sin errores. La sincronización queda encendida.
6. ✅ Guía de instalación y actualización en `custom_components/el_palomar/README.md`, y `CLAUDE.md` al día.

## Ideas nuevas (elegidas por Juan el 22 dic 2026)
Descartadas: ventana de sueño en la app, equilibrio del menú, «¿se acaba?» en la compra, avisos (notificaciones) y alérgenos.

### 15. Modo noche ✅ hecho
- **De 22:00 a 9:00 en toda la app**, solo por la hora (sin interruptor). Al pasar la hora cambia sin reabrir.
- **Solo cambian los colores**: mismos textos, tamaños y botones. Maqueta privada de Juan: https://claude.ai/artifact/AMdvBgKLPFnRuxhvMvKxys
- Paleta de noche (fondo azul casi negro, texto crema, ámbar apagado en vez de albero); los widgets se quedan como están.
- Técnica: `PalomarColors` pasa a depender del modo (día/noche) en vez de ser constantes, para que todas las pantallas cambien sin tocarlas una a una; barras del sistema a juego.

### 16. Modo «en el súper» ✅ hecho
- «En el súper», junto a «De temporada», lo **enciende**; la tira amarilla «EN EL SÚPER · SALIR», en el mismo sitio, lo **apaga** (no se apaga solo; se recuerda en el móvil aunque se cierre la app).
- Encendido: letra más grande y casillas mayores, sin la caja de añadir; arriba solo lo que falta, por secciones, y **lo cogido se va al final de toda la lista** en un bloque «Cogido» (lo cogido al final de su sección ya pasaba siempre). La pantalla encendida ya existe (punto 2).

### 17. Recetas desde un enlace con los ingredientes ✅ hecho
- Al compartir un enlace de una web de recetas a la app, «Nueva receta» se rellena sola; con un enlace pegado (o al editar), botón **«Rellenar desde el enlace»**. Lee el formato estándar schema.org `Recipe` de la página.
- Solo rellena lo vacío: el nombre (sin coletillas: «Bacalao al ajoarriero. Receta tradicional…» → «Bacalao al ajoarriero»), los ingredientes que falten (cantidad aparte: «200 g» · «Garbanzos»; lo que va tras una coma o entre paréntesis se quita; casados con el catálogo como al añadirlos a mano) y la foto si no hay (cuadrado centrado; se cambia con Galería o Cámara). Aviso con lo rellenado: «Revísalo antes de guardar».
- TikTok, Instagram, YouTube, Facebook y Pinterest no se intentan; páginas sin ese formato: aviso y a mano.
- Código: `data/modelo/RecetaWeb.kt` (lectura, con pruebas) y `data/DescargaRecetaWeb.kt` (descarga). Sin librerías nuevas en la app (`org.json` viene con Android; se añade solo para las pruebas en el ordenador).

### 18. Informe del bebé en PDF ✅ hecho
- En Bebé (Tomas o Sueño), **«Informe en PDF»**: se elige desde cuándo (2 semanas, 1 mes, 3 meses u otra fecha en el calendario) y hasta hoy; se crea y se abre «Compartir» (WhatsApp, correo, Drive, imprimir…).
- Página 1: cifras (tomas al día, media entre tomas, ml al día si se apuntan, sueño al día, la noche, siestas al día) y gráficas de tomas al día, media entre tomas y horas de sueño (noche y siestas apiladas). Después: la franja de 24 h de cada día (dormido y tomas) y los alimentos nuevos y reacciones del periodo.
- Si al principio del periodo no hay nada apuntado, empieza en el primer día con datos. Las medias solo cuentan los días con algo apuntado.
- **Despertares nocturnos** (pedido por Juan el 27 dic 2026): veces que se despierta en la noche de 22:00 a 9:00 = huecos entre los sueños de esa noche (el despertar de la mañana no cuenta). Salen en Sueño (cifra del día; en la semana, media por noche y columna «Desp.») y en el informe (cifra «Despertares», media de las noches con algo apuntado, y «N desp.» junto a cada día en «Cada día»).
- Dibujado por la app con `PdfDocument` (sin librerías), siempre con colores de día. Lee las tomas y sueños del periodo de una vez (pueden ser más que el mes que tiene cargado la pantalla). Código: `data/modelo/InformeBebe.kt` (cálculo, con pruebas) y `ui/bebe/InformePdf.kt` + `DialogoInforme.kt`.

### 19. Botón Zigbee del bebé (Home Assistant) ✅ hecho
- ✅ En marcha (22 dic 2026, integración 0.3.0): botón «botón maestro» del salón (Sonoff SNZB-01P por ZHA) con la automatización «El Silve · botón» (`automation.el_silve_boton`, en cola): `remote_button_short_press` → toma, `double_press` → alternar sueño, `long_press` → deshacer. Probado con el botón de verdad (toma + deshacer, dormir + deshacer): menos de 1 s del botón a Firestore, todo deshecho. El otro SNZB-01P (dormitorio) sigue encendiendo su luz.
Juan ya tiene Zigbee y el botón.
- **Una pulsación**: toma (sin ml: el hogar no tiene una cantidad por defecto; se pueden poner luego en la app); si estaba dormido, antes «se ha despertado».
- **Doble**: alterna dormido ↔ despierto.
- **Larga**: deshace lo último que apuntó el botón.
- Lo apuntado lleva como quien **«Guardia nocturno»**.
- La integración ofrece acciones (`el_palomar.toma`, `el_palomar.alternar_sueno`, `el_palomar.deshacer`); una automatización las une al botón (orden para Claude Desktop). «Deshacer» recuerda las últimas 20 pulsaciones y se olvida al reiniciar Home Assistant. Código: `custom_components/el_palomar/bebe.py` (con pruebas en `scripts/pruebas-ha/test_bebe.py`) y `servicios.py`.
- Los widgets del móvil no se enteran al momento de lo que apunta el botón (se refrescan al abrir la app o cada media hora); la app, sí.

### 20. Preguntar a Alexa (Home Assistant) — integración 0.3.0 hecha; falta configurarlo en Home Assistant y Alexa
Solo cuando se pregunta, nunca avisos solos.
- «Alexa, ¿qué hay de cena?» (y de comida) → «Hoy de cena hay lentejas.» (la de hoy hasta las 16:00 para la comida y las 22:00 para la cena; después, la de mañana). También «fuera de casa», «sobras de…» o «aún no está en el menú».
- «Alexa, ¿cuándo toca la toma?» → «La última toma fue a las 16:55, hace 2 horas y 10 minutos. De día suele comer cada 3 horas y 55 minutos, así que la siguiente sería sobre las 20:50, dentro de 1 hora y 45 minutos.» (media de los últimos 3 días con los intervalos de la misma franja, día o noche; redondeado a 5 min). Si está dormido, lo dice.
- La integración da `el_palomar.preguntar` (`comida`, `cena` o `toma`), que devuelve la frase; un script la manda al Echo con `notify.send_message`.
- Cómo: una rutina de Alexa enciende un aparato «de mentira» que expone Home Assistant; Home Assistant lo apaga y hace hablar al Echo (Alexa Devices). Primero se prueba **Emulated Hue** (local, sin cuentas); si el Echo no lo encuentra, una skill propia en la capa gratuita de AWS.

### 21. App para el reloj (Wear OS) — ✅ funcionando en el Galaxy Watch 4 de Juan (26 dic 2026)
Juan y Laura tienen un **Galaxy Watch 4** (Wear OS). Decidido (26 dic 2026):
- **App del reloj** con dos pantallas:
  - **Compra**: lo pendiente por secciones, letra grande; tocar = cogido (tachado, como en la app). Sin añadir (escribir en el reloj es incómodo).
  - **Bebé**: «Última toma hace 2 h 10» y dos botones grandes: «A comer» y «Se ha dormido» / «Se ha despertado». Solo si el hogar tiene la sección Bebé.
- **Tile del bebé** (deslizando desde la esfera): última toma y si duerme, con los dos botones; apuntar con dos toques sin abrir la app.
- **Tile de la compra**: cuántas cosas quedan y las primeras; al tocarlo se abre la Compra en el reloj.
- **A través del móvil**: el reloj no habla con Firebase. Pide los datos al móvil por Bluetooth (Wearable Data Layer: `MessageClient`) y el móvil lee y escribe en Firestore con la sesión de quien lo usa, como la app. No hay que iniciar sesión en el reloj; necesita el móvil cerca (la app no tiene que estar abierta). Lo apuntado firma con el nombre de quien usa el móvil.

Cómo se hace:
- Módulo nuevo `android/wear` (Compose para Wear OS y Tiles), mismo `applicationId` y misma firma que la app del móvil (Wear OS solo deja hablar a apps con el mismo paquete y la misma firma). minSdk 30 (Wear OS 3).
- En la app del móvil: un `WearableListenerService` que responde a las peticiones del reloj («dame la compra», «marca esto», «a comer», «dormido/despierto», «estado del bebé») usando los repositorios de siempre. Respuestas en JSON.
- El reloj pide los datos al abrir cada pantalla, tras cada acción y al pintar un tile (sin escuchar en tiempo real: el móvil no siempre está despierto).
- Diseño: misma identidad (cobalto, albero, Barlow), adaptada a pantalla redonda y oscura.
- Dependencias nuevas (motivo: no hay otra forma): `play-services-wearable` (móvil y reloj), Compose para Wear OS, Tiles/ProtoLayout.

Pasos:
1. ✔ Lógica común con pruebas (mensajes reloj ⇄ móvil en JSON, módulo `android/comun`) y el servicio en la app del móvil (`reloj/ServicioReloj.kt`).
2. ✔ App del reloj: Compra y Bebé. Sin móvil enseña lo último que supo («Sin móvil · datos de las 16:11») y, si se toca algo, avisa «No se ha apuntado» sin cambiar nada.
3. ✔ Tiles del bebé y de la compra. Cada pintado da ids nuevos a los botones del tile del bebé, para que un refresco nunca repita una toma.
4. ✔ Probado de punta a punta (26 dic 2026) con el hogar temporal «Reloj prueba» de «Pruebas 2»: marcar en la compra, «A comer», dormido/despierto desde la app y desde el tile, y que se ve al momento en el móvil. Emuladores: `Palomar_Reloj` (Wear OS 5) emparejado con `Palomar_Movil14` (Android 14 con Play Store; la app Wear OS de Google no funciona en el de Android 17). Para emparejar: app Wear OS en el móvil → ⋮ → «Pair with emulator», con `adb -s <móvil> forward tcp:5601 tcp:5601` y reiniciando el reloj.
5. ✔ (interno) Publicado el 26 dic 2026 en `internal` (móvil, versión 24) y `wear:internal` (reloj, 1000024) con el workflow, que ahora sube los dos. Wear OS añadido en Play Console con la lista de testers del móvil. Capturas del reloj y descripción nueva en la ficha (en revisión) y política de Wear OS aceptada. Wear OS no tiene prueba cerrada (solo interno, abierta y producción): el reloj se queda en `wear:internal`, que tiene la misma lista que la beta; cada tester acepta una vez el enlace de Wear OS (https://play.google.com/apps/internaltest/4699605309059863444). El móvil 2.5.0 (26) está en la beta cerrada desde el 26 dic 2026. En el reloj de Juan se instaló desde la web de Play (play.google.com → Instalar → el reloj): en su Play Store no aparecía. En móviles Xiaomi, si el reloj no recibe respuesta, activar «Inicio automático» y batería «Sin restricciones» para El Palomar. Plan original: activar Wear OS en Play Console (orden para Claude Desktop), y el workflow sube también el reloj. Play revisa aparte las apps de reloj. Para probar en el reloj de Juan antes de que la revise, hace falta la app del móvil nueva en el canal interno (el reloj y el móvil deben tener la misma firma).
6. ✔ Arreglo de los botones del tile (27 dic 2026, 2.5.1): en el reloj real, al pulsar «Comer»/«Dormir» la toma llegaba al móvil pero el tile no cambiaba. Causa: Android congela la app (la del reloj en cuanto el tile está pintado, y la del móvil en cuanto devuelve la petición), y lo que quedaba a medias no acababa. Ahora: el tile se pinta al momento con la acción hecha («APUNTANDO…»); la orden va en un trabajo de JobScheduler (`TrabajoReloj`, mientras dura la app no se congela) y al contestar el móvil se repinta con «TOMA APUNTADA»/«APUNTADO» o «NO SE HA APUNTADO», que se quita solo a los 30 s (dos entradas con horario en el tile). El móvil (`ServicioReloj`) atiende entero antes de devolver la respuesta, con las lecturas en paralelo (unos 0,5 s; 2 s con la app recién arrancada). Los tiles ya no esperan al móvil: pintan lo guardado y se ponen al día por detrás si tiene más de un minuto. Probado en emuladores con la app del móvil congelada. Ojo al probar: tras reiniciar el emulador del reloj, a veces llegan las peticiones al móvil pero no vuelven las respuestas; se arregla reiniciando el reloj otra vez.

1. ✔ Modo noche (15). Probado en el emulador (cambiando su zona horaria): todas las pestañas, Ajustes y el paso de noche a día con la app abierta.
2. ✔ Modo súper (16). Probado en el emulador (encender, cerrar la app y volver, salir); el bloque «Cogido», con pruebas JUnit para no marcar nada de la lista real.
3. ✔ Recetas desde un enlace (17). Probado en el emulador compartiendo una receta de Recetas de Rechupete (nombre, 9 ingredientes y foto); descartada sin guardar.
4. ✔ Informe en PDF (18). Probado en el emulador con los datos de El Silve (2 semanas, otra fecha y 3 meses); solo lee, no escribe nada.
5. Home Assistant: botón (19) y preguntas a Alexa (20), en una misma versión de la integración, con sus órdenes para Claude Desktop.
