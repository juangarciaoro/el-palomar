"""Configuración desde la interfaz: clave de la cuenta de servicio → hogar y lista de Alexa."""

from __future__ import annotations

import logging
from typing import Any

import voluptuous as vol

from homeassistant.config_entries import ConfigFlow, ConfigFlowResult
from homeassistant.helpers.selector import (
    EntitySelector,
    EntitySelectorConfig,
    SelectOptionDict,
    SelectSelector,
    SelectSelectorConfig,
    SelectSelectorMode,
    TextSelector,
    TextSelectorConfig,
)

from . import palomar
from .const import CONF_CLAVE, CONF_HOGAR, CONF_LISTA_ALEXA, CONF_NOMBRE_HOGAR, DOMAIN

_LOGGER = logging.getLogger(__name__)


class PalomarConfigFlow(ConfigFlow, domain=DOMAIN):
    """Dos pantallas: pegar la clave y elegir el hogar."""

    VERSION = 1

    def __init__(self) -> None:
        self._info: dict[str, Any] | None = None
        self._hogares: dict[str, str] = {}

    async def async_step_user(self, user_input: dict[str, Any] | None = None) -> ConfigFlowResult:
        """Pantalla 1: pegar la clave JSON. Se prueba leyendo los hogares."""
        errores: dict[str, str] = {}
        if user_input is not None:
            try:
                info = palomar.leer_clave(user_input[CONF_CLAVE])
            except ValueError:
                errores[CONF_CLAVE] = "clave_no_valida"
            else:
                try:
                    self._hogares = await self.hass.async_add_executor_job(palomar.listar_hogares, info)
                except Exception:
                    _LOGGER.exception("No se pudieron leer los hogares con esa clave")
                    errores["base"] = "sin_conexion"
                else:
                    if not self._hogares:
                        errores["base"] = "sin_hogares"
                    else:
                        self._info = info
                        return await self.async_step_hogar()

        esquema = vol.Schema({vol.Required(CONF_CLAVE): TextSelector(TextSelectorConfig(multiline=True))})
        return self.async_show_form(step_id="user", data_schema=esquema, errors=errores)

    async def async_step_hogar(self, user_input: dict[str, Any] | None = None) -> ConfigFlowResult:
        """Pantalla 2: elegir el hogar y la lista de Alexa con la que se sincronizará."""
        if user_input is not None:
            hogar = user_input[CONF_HOGAR]
            await self.async_set_unique_id(hogar)
            self._abort_if_unique_id_configured()
            return self.async_create_entry(
                title=self._hogares[hogar],
                data={
                    CONF_CLAVE: self._info,
                    CONF_HOGAR: hogar,
                    CONF_NOMBRE_HOGAR: self._hogares[hogar],
                    CONF_LISTA_ALEXA: user_input.get(CONF_LISTA_ALEXA),
                },
            )

        # Hay hogares con el mismo nombre («Mi Hogar»…): a esos se les añade el principio del id.
        nombres = list(self._hogares.values())
        opciones = [
            SelectOptionDict(
                value=hogar_id,
                label=nombre if nombres.count(nombre) == 1 else f"{nombre} ({hogar_id[:6]})",
            )
            for hogar_id, nombre in sorted(self._hogares.items(), key=lambda h: h[1].lower())
        ]
        esquema = vol.Schema(
            {
                vol.Required(CONF_HOGAR): SelectSelector(
                    SelectSelectorConfig(options=opciones, mode=SelectSelectorMode.DROPDOWN)
                ),
                vol.Optional(CONF_LISTA_ALEXA): EntitySelector(EntitySelectorConfig(domain="todo")),
            }
        )
        return self.async_show_form(step_id="hogar", data_schema=esquema)
