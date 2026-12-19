"""Interruptor «Sincronizar con Alexa». Apagado, la integración no escribe nada en ningún lado."""

from __future__ import annotations

from typing import Any

from homeassistant.components.switch import SwitchEntity
from homeassistant.const import EntityCategory
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import HomeAssistantError
from homeassistant.helpers.dispatcher import async_dispatcher_connect
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from . import PalomarConfigEntry
from .const import senal_estado
from .entidad import info_dispositivo


async def async_setup_entry(
    hass: HomeAssistant,
    entry: PalomarConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    async_add_entities([InterruptorSincronizar(entry)])


class InterruptorSincronizar(SwitchEntity):
    """Enciende o apaga la sincronización. Sus atributos dicen cómo va."""

    _attr_has_entity_name = True
    _attr_translation_key = "sincronizar"
    _attr_entity_category = EntityCategory.CONFIG
    _attr_should_poll = False

    def __init__(self, entry: PalomarConfigEntry) -> None:
        self._entry = entry
        self._attr_unique_id = f"{entry.entry_id}_sincronizar"
        self._attr_device_info = info_dispositivo(entry)

    @property
    def _sinc(self):
        return self._entry.runtime_data.sincronizador

    async def async_added_to_hass(self) -> None:
        self.async_on_remove(
            async_dispatcher_connect(
                self.hass, senal_estado(self._entry.entry_id), self.async_write_ha_state
            )
        )

    @property
    def is_on(self) -> bool:
        return self._sinc.activa

    @property
    def extra_state_attributes(self) -> dict[str, Any]:
        s = self._sinc
        return {
            "lista_alexa": s.lista_alexa,
            "ultima_sincronizacion": s.ultima.isoformat() if s.ultima else None,
            "ultimo_error": s.ultimo_error,
            "emparejados": len(s.memoria.parejas),
            "esperando_en_alexa": len(s.memoria.enviados),
        }

    async def async_turn_on(self, **kwargs: Any) -> None:
        if not self._sinc.lista_alexa:
            raise HomeAssistantError("Falta elegir la lista de Alexa en la configuración de El Palomar")
        await self._sinc.poner_activa(True)

    async def async_turn_off(self, **kwargs: Any) -> None:
        await self._sinc.poner_activa(False)
