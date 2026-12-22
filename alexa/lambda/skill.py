"""La skill «El Palomar»: qué se responde a cada intención del modelo de voz
(alexa/skill-package/interactionModels/custom/es-ES.json)."""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
from datetime import datetime
import logging
from typing import Any
from xml.sax.saxutils import escape
from zoneinfo import ZoneInfo

from ask_sdk_core.handler_input import HandlerInput
from ask_sdk_core.skill_builder import SkillBuilder
from ask_sdk_core.utils import is_intent_name, is_request_type

from apuntes import Apuntes
import preguntas

_LOGGER = logging.getLogger(__name__)

ZONA = ZoneInfo("Europe/Madrid")  # la Lambda corre en UTC

QUE_QUIERES = "¿Qué quieres saber o apuntar?"
AYUDA = "Puedo decirte la cena, la comida o cuándo le toca comer, y apuntar tomas y sueños."
NO_TE_CONOZCO = "No te conozco."
ERROR_PREGUNTA = "Ahora no puedo consultar El Palomar. Prueba otra vez en un momento."
ERROR_ACCION = "Ha fallado la conexión. Mira en la app si se ha apuntado antes de repetirlo."

ACCIONES = {
    "ApuntarToma": Apuntes.toma,
    "Dormido": Apuntes.dormido,
    "Despierto": Apuntes.despierto,
    "Deshacer": Apuntes.deshacer,
}
FRANJAS = {"PreguntaComida": "comida", "PreguntaCena": "cena"}


@dataclass(frozen=True)
class Config:
    skill_id: str
    hogar_id: str
    usuarios: frozenset[str]  # userId de Alexa que pueden usarla; vacío = nadie


def crear_manejador(
    config: Config, cliente: Any, reloj: Callable[[], datetime] = lambda: datetime.now(ZONA)
) -> Callable[[dict, Any], dict]:
    """Función para la Lambda. El SDK rechaza las peticiones de cualquier otra skill."""
    sb = SkillBuilder()
    sb.skill_id = config.skill_id
    apuntes = Apuntes(cliente, config.hogar_id, ZONA)

    # El SDK usa la primera función cuya condición se cumple: el orden importa.

    @sb.request_handler(can_handle_func=is_request_type("SessionEndedRequest"))
    def fin_sesion(entrada: HandlerInput) -> Any:
        return entrada.response_builder.response  # Alexa no admite voz aquí

    @sb.request_handler(can_handle_func=lambda entrada: _usuario(entrada) not in config.usuarios)
    def desconocido(entrada: HandlerInput) -> Any:
        # El identificador sale en el registro para poder darlo de alta (ver README).
        _LOGGER.warning("Usuario de Alexa no autorizado: %s", _usuario(entrada))
        return _decir(entrada, NO_TE_CONOZCO)

    @sb.request_handler(can_handle_func=is_request_type("LaunchRequest"))
    def abrir(entrada: HandlerInput) -> Any:
        return _preguntar(entrada, QUE_QUIERES)

    @sb.request_handler(can_handle_func=lambda entrada: _intencion(entrada) in FRANJAS)
    def menu(entrada: HandlerInput) -> Any:
        dia = (entrada.request_envelope.request.intent.slots or {}).get("dia")
        franja = FRANJAS[_intencion(entrada)]
        return _decir(entrada, preguntas.frase_menu(cliente, config.hogar_id, franja, dia and dia.value, reloj()))

    @sb.request_handler(can_handle_func=is_intent_name("PreguntaToma"))
    def proxima_toma(entrada: HandlerInput) -> Any:
        return _decir(entrada, preguntas.frase_toma(cliente, config.hogar_id, reloj(), ZONA))

    @sb.request_handler(can_handle_func=lambda entrada: _intencion(entrada) in ACCIONES)
    def accion(entrada: HandlerInput) -> Any:
        frase = ACCIONES[_intencion(entrada)](apuntes, reloj())
        _LOGGER.info("%s: %s", _intencion(entrada), frase)
        return _decir(entrada, frase)

    @sb.request_handler(
        can_handle_func=lambda entrada: _intencion(entrada) in ("AMAZON.StopIntent", "AMAZON.CancelIntent")
    )
    def parar(entrada: HandlerInput) -> Any:
        return entrada.response_builder.set_should_end_session(True).response

    # Ayuda, lo que no se entiende (Fallback) y cualquier otra intención.
    @sb.request_handler(can_handle_func=is_request_type("IntentRequest"))
    def ayuda(entrada: HandlerInput) -> Any:
        return _preguntar(entrada, f"{AYUDA} {QUE_QUIERES}")

    @sb.exception_handler(can_handle_func=lambda entrada, error: True)
    def fallo(entrada: HandlerInput, error: Exception) -> Any:
        _LOGGER.error("Fallo al responder", exc_info=error)
        return _decir(entrada, ERROR_ACCION if _intencion(entrada) in ACCIONES else ERROR_PREGUNTA)

    return sb.lambda_handler()


def _usuario(entrada: HandlerInput) -> str | None:
    return entrada.request_envelope.context.system.user.user_id


def _intencion(entrada: HandlerInput) -> str | None:
    intent = getattr(entrada.request_envelope.request, "intent", None)
    return intent.name if intent else None


def _decir(entrada: HandlerInput, frase: str) -> Any:
    """Responde y termina. La frase va dentro de SSML: un «&» sin escapar en un plato la rompería."""
    return entrada.response_builder.speak(escape(frase)).set_should_end_session(True).response


def _preguntar(entrada: HandlerInput, frase: str) -> Any:
    """Responde y deja el micrófono abierto para una orden."""
    return entrada.response_builder.speak(escape(frase)).ask(QUE_QUIERES).response
