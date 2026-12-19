"""Piezas comunes de las entidades."""

from __future__ import annotations

from homeassistant.config_entries import ConfigEntry
from homeassistant.helpers.device_registry import DeviceEntryType, DeviceInfo

from .const import CONF_NOMBRE_HOGAR, DOMAIN


def info_dispositivo(entry: ConfigEntry) -> DeviceInfo:
    """Un dispositivo por hogar, con el nombre del hogar («El Palomar»)."""
    return DeviceInfo(
        identifiers={(DOMAIN, entry.entry_id)},
        name=entry.data.get(CONF_NOMBRE_HOGAR) or "El Palomar",
        manufacturer="El Palomar",
        entry_type=DeviceEntryType.SERVICE,
    )
