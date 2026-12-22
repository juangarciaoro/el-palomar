"""Punto de entrada de la Lambda (AWS, eu-west-1). Controlador: lambda_function.lambda_handler.

Toda la configuración va en variables de entorno de la Lambda, nunca en git (ver ../README.md):
CLAVE_GOOGLE, HOGAR_ID, SKILL_ID y USUARIOS_ALEXA (separados por comas).
"""

import logging
import os

from el_palomar import palomar
from skill import Config, crear_manejador

logging.getLogger().setLevel(logging.INFO)

# Fuera de la función: se hace una vez por arranque en frío y se reutiliza después.
lambda_handler = crear_manejador(
    Config(
        skill_id=os.environ["SKILL_ID"],
        hogar_id=os.environ["HOGAR_ID"],
        usuarios=frozenset(u.strip() for u in os.environ.get("USUARIOS_ALEXA", "").split(",") if u.strip()),
    ),
    palomar.crear_cliente(palomar.leer_clave(os.environ["CLAVE_GOOGLE"])),
)
