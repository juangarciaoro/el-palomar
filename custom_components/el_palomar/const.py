"""Constantes de la integración El Palomar."""

DOMAIN = "el_palomar"

# Claves de los datos guardados en la configuración (config entry).
CONF_CLAVE = "clave"  # dict con la clave JSON de la cuenta de servicio
CONF_HOGAR = "hogar"  # id del hogar en Firestore
CONF_NOMBRE_HOGAR = "nombre_hogar"
CONF_LISTA_ALEXA = "lista_alexa"  # entity_id de la lista de Alexa (todo.*)


def senal_compra(entry_id: str) -> str:
    """Señal interna que avisa a las entidades de que la compra ha cambiado."""
    return f"{DOMAIN}_compra_{entry_id}"


def senal_estado(entry_id: str) -> str:
    """Señal interna que avisa al interruptor de que la sincronización ha cambiado de estado."""
    return f"{DOMAIN}_estado_{entry_id}"
