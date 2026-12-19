# El Palomar para Home Assistant

Integración personalizada que conecta Home Assistant con la lista de la compra de la app El Palomar (Firestore). Plan: [docs/PLAN-v2.2.md](../../docs/PLAN-v2.2.md), punto 13.

**Qué hace** (paso 4 del plan):
- **Sensor «Compra pendiente»**: número de cosas sin coger; atributos `pendientes` y `cogidos` con los nombres.
- **Lista de tareas «Compra»**: la compra de la app en Home Assistant. Añadir aquí es como añadir en la app (con el producto y la sección del catálogo), marcar es coger y borrar es quitar.
- **Interruptor «Sincronizar con Alexa»** (apagado al instalar): encendido, mantiene igual la compra de la app y la lista de Alexa elegida. Sus atributos dicen la última sincronización, el último error y cuántos elementos están emparejados.

Cómo sincroniza: ver `sincronizacion.py` y docs/PLAN-v2.2.md, punto 13. A Alexa solo va el nombre; lo de Alexa entra con 1 unidad y en la sección de su producto del catálogo, o en «Varios».

## Instalar

1. **Cuenta de servicio** (una vez), en Google Cloud Console, proyecto `el-palomar-abed2`:
   1. IAM y administración → Cuentas de servicio → Crear. Nombre: `home-assistant`.
   2. Rol: **Cloud Datastore User**.
   3. En la cuenta creada: Claves → Agregar clave → JSON. Se descarga un archivo. Guárdalo fuera del repo y no lo compartas.
2. **HACS** (Marketplace) → ⋮ → Repositorios personalizados → `https://github.com/juangarciaoro/el-palomar`, tipo **Integración**. Luego busca «El Palomar», descárgalo y reinicia Home Assistant. (El Marketplace abre la configuración nada más instalar: mejor cerrarla, reiniciar y configurar después.)
3. Ajustes → Dispositivos y servicios → Añadir integración → **El Palomar**:
   1. pega el contenido del archivo JSON;
   2. elige el hogar y la lista de la compra de Alexa (`todo.…_lista_de_la_compra` de Alexa Devices).

4. Enciende el interruptor **«Sincronizar con Alexa»**. En unos segundos, lo pendiente de cada lado aparece en el otro.

La primera vez, Home Assistant instala la librería `google-cloud-firestore` y tarda un poco más.

**Actualizar**: HACS → El Palomar → actualizar y reiniciar. Si no ofrece la versión nueva, usa ⋮ → «Actualizar información». La memoria de parejas y el interruptor se conservan.

**Si algo va mal**: apaga el interruptor y la integración deja de tocar las dos listas al momento.

## Ver qué hace

- Atributos del interruptor «Sincronizar con Alexa».
- Registro: Ajustes → Sistema → Registros, buscando `el_palomar`. Cada acción sale como «Alexa → app: añadir «Leche»» o «App → Alexa: …» con nivel INFO; para verlas, activa en la integración «Habilitar el registro de depuración» (que además enseña cada cambio de la compra), o pon `custom_components.el_palomar: info` en `logger`.
- La memoria de parejas está en `/config/.storage/el_palomar.<id de la entrada>`.

## Desarrollo

- `normalizacion.py`, `sincronizacion.py` y `palomar.py` no dependen de Home Assistant.
- Pruebas de la lógica: `python -m unittest discover -s scripts/pruebas-ha`.
- Prueba de la integración entera en un Home Assistant de pruebas (Firestore simulado, Local To-do como Alexa): `scripts/pruebas-ha/ha`, con pytest y `pytest-homeassistant-custom-component`. Home Assistant no funciona en Windows: corre en CI (`.github/workflows/home-assistant.yml`).

## Publicar una versión nueva

HACS instala la **última release de GitHub**, no la rama `main`. Para cada cambio de la integración:
1. sube `version` en `manifest.json`;
2. haz commit y push;
3. publica una release desde `main` con la etiqueta `ha-vX.Y.Z` (la misma versión), marcada como «Latest».

Las releases de este repo son solo de la integración. La app se publica en Google Play, sin releases de GitHub. Si algún día se crea otra release, HACS intentará instalarla.
