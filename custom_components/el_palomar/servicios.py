"""Acciones de la integración para el botón Zigbee del bebé y las preguntas a Alexa
(docs/PLAN-v2.2.md, puntos 19 y 20). La lógica está en bebe.py; aquí solo se conectan a
Home Assistant. Las llamadas a Firestore van al executor (son bloqueantes).

- el_palomar.toma / alternar_sueno / deshacer: las tres pulsaciones del botón.
- el_palomar.preguntar (comida, cena o toma): devuelve {"frase": "..."} para que una
  automatización se la haga decir a Alexa.
"""

from __future__ import annotations

from datetime import timedelta
import logging
from typing import Any

import voluptuous as vol

from homeassistant.config_entries import ConfigEntryState
from homeassistant.core import HomeAssistant, ServiceCall, ServiceResponse, SupportsResponse
from homeassistant.exceptions import HomeAssistantError
from homeassistant.util import dt as dt_util

from . import bebe
from .const import DOMAIN

_LOGGER = logging.getLogger(__name__)

PREGUNTAS = ["comida", "cena", "toma"]


def _datos(hass: HomeAssistant) -> Any:
    """Los datos del hogar configurado (el primero, si hubiera varios)."""
    for entry in hass.config_entries.async_entries(DOMAIN):
        if entry.state is ConfigEntryState.LOADED:
            return entry.runtime_data
    raise HomeAssistantError("El Palomar no está configurado o no ha arrancado")


def registrar(hass: HomeAssistant) -> None:
    """Registra las acciones una vez (aunque se recargue la integración)."""
    if hass.services.has_service(DOMAIN, "toma"):
        return

    async def pulsacion(call: ServiceCall) -> ServiceResponse:
        datos = _datos(hass)
        accion = call.service  # toma, alternar_sueno o deshacer
        # De una en una: dos pulsaciones seguidas no deben leer el mismo «está dormido».
        async with datos.cerrojo:
            try:
                if accion == "deshacer":
                    frase = await hass.async_add_executor_job(datos.boton.deshacer)
                else:
                    frase = await hass.async_add_executor_job(getattr(datos.boton, accion), dt_util.now())
            except Exception as err:
                raise HomeAssistantError(f"No se pudo apuntar en El Palomar: {err}") from err
        _LOGGER.info("Botón del bebé (%s): %s", accion, frase)
        return {"frase": frase}

    async def preguntar(call: ServiceCall) -> ServiceResponse:
        datos = _datos(hass)
        pregunta = call.data["pregunta"]
        ahora = dt_util.now()
        zona = dt_util.get_default_time_zone()

        def leer() -> str:
            if pregunta == "toma":
                tomas = datos.bebe.tomas_desde(ahora - timedelta(days=bebe.DIAS_MEDIA + 1))
                return bebe.frase_toma(tomas, datos.bebe.sueno_en_curso(), ahora, zona)
            fecha, cuando = bebe.dia_de(pregunta, ahora)
            return bebe.frase_menu(pregunta, datos.bebe.menu_del_dia(fecha).get(pregunta), cuando)

        try:
            frase = await hass.async_add_executor_job(leer)
        except Exception as err:
            raise HomeAssistantError(f"No se pudo leer El Palomar: {err}") from err
        _LOGGER.debug("Pregunta «%s»: %s", pregunta, frase)
        return {"frase": frase}

    for accion in ("toma", "alternar_sueno", "deshacer"):
        hass.services.async_register(DOMAIN, accion, pulsacion, supports_response=SupportsResponse.OPTIONAL)
    hass.services.async_register(
        DOMAIN,
        "preguntar",
        preguntar,
        schema=vol.Schema({vol.Required("pregunta"): vol.In(PREGUNTAS)}),
        supports_response=SupportsResponse.ONLY,
    )
