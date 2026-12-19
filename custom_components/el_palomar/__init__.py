"""Integración El Palomar para Home Assistant.

Paso 1 del plan (docs/PLAN-v2.2.md, punto 13): se conecta a la compra del hogar en
Firestore, la escucha en tiempo real y la enseña en un sensor. La sincronización con
la lista de Alexa llega en los pasos siguientes.
"""

from __future__ import annotations

from dataclasses import dataclass, field
import logging
from typing import Any

from homeassistant.config_entries import ConfigEntry
from homeassistant.const import Platform
from homeassistant.core import HomeAssistant, callback
from homeassistant.exceptions import ConfigEntryNotReady
from homeassistant.helpers.dispatcher import async_dispatcher_send

from . import palomar
from .const import CONF_CLAVE, CONF_HOGAR, senal_compra

_LOGGER = logging.getLogger(__name__)

PLATFORMS = [Platform.SENSOR]


@dataclass
class DatosPalomar:
    """Lo que la integración tiene en marcha para un hogar."""

    cliente: Any
    vigilancia: Any = None
    items: list[palomar.ItemCompra] = field(default_factory=list)
    cargado: bool = False  # True cuando ha llegado la compra por primera vez


type PalomarConfigEntry = ConfigEntry[DatosPalomar]


async def async_setup_entry(hass: HomeAssistant, entry: PalomarConfigEntry) -> bool:
    """Conecta con Firestore y empieza a escuchar la compra."""
    try:
        cliente = await hass.async_add_executor_job(palomar.crear_cliente, entry.data[CONF_CLAVE])
    except Exception as err:
        raise ConfigEntryNotReady(f"No se pudo conectar con Firestore: {err}") from err

    datos = DatosPalomar(cliente)
    entry.runtime_data = datos

    @callback
    def actualizar(items: list[palomar.ItemCompra]) -> None:
        """Ya en el bucle de Home Assistant: guarda la compra y avisa al sensor."""
        if entry.runtime_data is not datos:  # llegó tarde, tras descargar la integración
            return
        datos.items = items
        datos.cargado = True
        pendientes = [i.nombre for i in items if not i.cogido]
        _LOGGER.info(
            "Compra recibida: %d pendientes, %d cogidos. Pendientes: %s",
            len(pendientes),
            len(items) - len(pendientes),
            ", ".join(pendientes) or "(nada)",
        )
        async_dispatcher_send(hass, senal_compra(entry.entry_id))

    def al_cambiar(items: list[palomar.ItemCompra]) -> None:
        # Firestore llama desde su propio hilo: se pasa al bucle de Home Assistant.
        hass.loop.call_soon_threadsafe(actualizar, items)

    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    datos.vigilancia = await hass.async_add_executor_job(
        palomar.escuchar_lista, cliente, entry.data[CONF_HOGAR], al_cambiar
    )
    return True


async def async_unload_entry(hass: HomeAssistant, entry: PalomarConfigEntry) -> bool:
    """Para la escucha y cierra la conexión."""
    descargado = await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
    datos = entry.runtime_data
    if datos.vigilancia is not None:
        await hass.async_add_executor_job(datos.vigilancia.unsubscribe)
    await hass.async_add_executor_job(palomar.cerrar, datos.cliente)
    return descargado
