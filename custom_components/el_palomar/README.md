# El Palomar para Home Assistant

Integración personalizada que conecta Home Assistant con la lista de la compra de la app El Palomar (Firestore). Plan: [docs/PLAN-v2.2.md](../../docs/PLAN-v2.2.md), punto 13.

**Estado: paso 1.** Escucha la compra del hogar en tiempo real y la enseña en el sensor «Compra pendiente»: el valor es el número de cosas sin coger, y los atributos `pendientes` y `cogidos` llevan los nombres. Todavía no sincroniza con Alexa.

## Instalar

1. **Cuenta de servicio** (una vez), en Google Cloud Console, proyecto `el-palomar-abed2`:
   1. IAM y administración → Cuentas de servicio → Crear. Nombre: `home-assistant`.
   2. Rol: **Cloud Datastore User**.
   3. En la cuenta creada: Claves → Agregar clave → JSON. Se descarga un archivo. Guárdalo fuera del repo y no lo compartas.
2. **HACS** (Marketplace) → ⋮ → Repositorios personalizados → `https://github.com/juangarciaoro/el-palomar`, tipo **Integración**. Luego busca «El Palomar», descárgalo y reinicia Home Assistant.
3. Ajustes → Dispositivos y servicios → Añadir integración → **El Palomar**:
   1. pega el contenido del archivo JSON;
   2. elige el hogar y la lista de la compra de Alexa (`todo.…_lista_de_la_compra` de Alexa Devices).

La primera vez, Home Assistant instala la librería `google-cloud-firestore` y tarda un poco más.

## Ver qué hace

- Sensor `sensor.…_compra_pendiente`.
- Registro: Ajustes → Sistema → Registros, buscando `el_palomar`. Para ver cada cambio de la compra, activa en la integración «Habilitar el registro de depuración», o pon `custom_components.el_palomar: info` en `logger`.

## Desarrollo

`palomar.py` no depende de Home Assistant y se puede probar suelto con Python y `google-cloud-firestore`.

## Publicar una versión nueva

HACS instala la **última release de GitHub**, no la rama `main`. Para cada cambio de la integración:
1. sube `version` en `manifest.json`;
2. haz commit y push;
3. publica una release desde `main` con la etiqueta `ha-vX.Y.Z` (la misma versión), marcada como «Latest».

Las releases de este repo son solo de la integración. La app se publica en Google Play, sin releases de GitHub. Si algún día se crea otra release, HACS intentará instalarla.
