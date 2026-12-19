"""Sensor «Compra pendiente»: cuántas cosas quedan por coger, con los nombres como atributos."""

from __future__ import annotations

from homeassistant.components.sensor import SensorEntity
from homeassistant.core import HomeAssistant
from homeassistant.helpers.device_registry import DeviceEntryType, DeviceInfo
from homeassistant.helpers.dispatcher import async_dispatcher_connect
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from . import PalomarConfigEntry
from .const import CONF_NOMBRE_HOGAR, DOMAIN, senal_compra


async def async_setup_entry(
    hass: HomeAssistant,
    entry: PalomarConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    """Crea el sensor del hogar configurado."""
    async_add_entities([SensorCompraPendiente(entry)])


class SensorCompraPendiente(SensorEntity):
    """Número de elementos sin coger en la compra de la app."""

    _attr_has_entity_name = True
    _attr_translation_key = "compra_pendiente"
    _attr_should_poll = False  # se actualiza cuando Firestore avisa

    def __init__(self, entry: PalomarConfigEntry) -> None:
        self._entry = entry
        self._attr_unique_id = f"{entry.entry_id}_compra_pendiente"
        self._attr_device_info = DeviceInfo(
            identifiers={(DOMAIN, entry.entry_id)},
            name=entry.data.get(CONF_NOMBRE_HOGAR) or "El Palomar",  # el sensor añade «Compra pendiente»
            manufacturer="El Palomar",
            entry_type=DeviceEntryType.SERVICE,
        )

    async def async_added_to_hass(self) -> None:
        self.async_on_remove(
            async_dispatcher_connect(
                self.hass, senal_compra(self._entry.entry_id), self.async_write_ha_state
            )
        )

    @property
    def available(self) -> bool:
        return self._entry.runtime_data.cargado

    @property
    def native_value(self) -> int:
        return sum(1 for i in self._entry.runtime_data.items if not i.cogido)

    @property
    def extra_state_attributes(self) -> dict[str, list[str]]:
        items = self._entry.runtime_data.items
        return {
            "pendientes": [i.nombre for i in items if not i.cogido],
            "cogidos": [i.nombre for i in items if i.cogido],
        }
