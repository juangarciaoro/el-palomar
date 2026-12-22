# Skill de Alexa «El Palomar»

Skill propia, en español de España y **en modo desarrollo** (solo la cuenta de Amazon de Juan). Lee y escribe Firestore directamente, sin pasar por Home Assistant.

- «Alexa, pregúntale a El Palomar **qué hay de cena**» (o de comida; también «mañana», «el jueves»…)
- «Alexa, pregúntale a El Palomar **cuándo le toca comer**»
- «Alexa, dile a El Palomar que **el Silve ha tomado**» / «que **se ha dormido**» / «que **se ha despertado**»
- «Alexa, dile a El Palomar que **deshaga lo último**»: solo lo apuntado por voz en las últimas 12 horas, y dice qué ha quitado.
- «Alexa, abre El Palomar» y luego la orden.

Lo apuntado sale en la app como «Alexa».

| Archivo | Qué es |
|---|---|
| `skill-package/` | Ficha de la skill y modelo de voz (intenciones y frases). |
| `lambda/skill.py` | Qué se responde a cada intención y quién puede usarla. |
| `lambda/preguntas.py`, `lambda/apuntes.py` | Preguntas, y acciones del bebé con su «deshacer». |
| `lambda/lambda_function.py` | Entrada de la Lambda: lee la configuración. |
| `empaquetar.py` | Crea `build/skill.zip`. Copia de `custom_components/el_palomar/` los módulos compartidos (`bebe.py`, `palomar.py`, `normalizacion.py`): en git solo hay uno de cada. |

## Desplegar

Una Lambda en la cuenta de AWS de Juan, región **eu-west-1 (Irlanda)**.

1. **Skill**: en [developer.amazon.com/alexa/console/ask](https://developer.amazon.com/alexa/console/ask), crear una skill «El Palomar», idioma Español (ES), modelo *Custom* y alojamiento propio (*Provision your own*). En el editor JSON del modelo, pegar `skill-package/interactionModels/custom/es-ES.json` y compilar. Copiar el identificador de la skill (`amzn1.ask.skill.…`).
2. **Paquete**: `python alexa/empaquetar.py` (también en Windows).
3. **Lambda**: crear la función `el-palomar-alexa` con Python 3.13, x86_64, 512 MB y 7 segundos de tiempo máximo (Alexa espera 8). Subir `alexa/build/skill.zip`. Controlador: `lambda_function.lambda_handler`.
4. **Variables de entorno** de la Lambda:

   | Variable | Valor |
   |---|---|
   | `CLAVE_GOOGLE` | Contenido entero del JSON de la cuenta de servicio `alexa-skill@el-palomar-abed2` (rol Cloud Datastore User). **Lo pega Juan.** |
   | `HOGAR_ID` | Id del documento de El Palomar en `hogares/`. |
   | `SKILL_ID` | El del paso 1. |
   | `USUARIOS_ALEXA` | Vacío al principio (ver paso 6). |

5. **Unirlas**: en la Lambda, añadir el desencadenador *Alexa Skills Kit* con el identificador de la skill. En la skill, *Endpoint* → *AWS Lambda ARN* → el ARN de la función.
6. **Dar de alta a Juan**: activar las pruebas de la skill en *Development* y decir «Alexa, abre El Palomar». Responde «No te conozco» y deja en el registro (CloudWatch) «Usuario de Alexa no autorizado: amzn1.ask.account.…». Ese valor va en `USUARIOS_ALEXA` (varios, separados por comas). Cambia si se desactiva y se vuelve a activar la skill.

Para actualizar el código: volver a empaquetar y subir el zip. Las variables se conservan.

## Cambiar la clave de Google

La clave **nunca va en git** (el repo es público): solo en la variable `CLAVE_GOOGLE`.

1. Google Cloud → IAM → Cuentas de servicio → `alexa-skill` → Claves → crear una nueva (JSON).
2. Pegarla en `CLAVE_GOOGLE` y comprobar una pregunta.
3. Borrar la clave antigua en Google Cloud y el archivo descargado.

## Pruebas

```bash
pip install -r alexa/lambda/requirements.txt
python -m unittest discover -s scripts/pruebas-alexa
```

Simulan las peticiones de Alexa con un Firestore en memoria: no tocan datos reales. En GitHub: `.github/workflows/alexa.yml`.
