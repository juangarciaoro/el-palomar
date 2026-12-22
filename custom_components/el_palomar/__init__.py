"""Integración El Palomar para Home Assistant.

Escucha en tiempo real la compra y el catálogo del hogar en Firestore y, con el interruptor
«Sincronizar con Alexa» encendido, mantiene igual la lista de la compra de Alexa (plan en
docs/PLAN-v2.2.md, punto 13). Entidades: sensor «Compra pendiente», lista de tareas «Compra»
e interruptor «Sincronizar con Alexa».

Además (puntos 19 y 20), acciones para el botón Zigbee del bebé y para preguntar a Alexa por el
menú o la próxima toma: ver servicios.py.
"""

from __future__ import annotations

import asyncio
from dataclasses import dataclass, field
import logging
from typing import Any

from homeassistant.config_entries import ConfigEntry
from homeassistant.const import Platform
from homeassistant.core import HomeAssistant, callback
from homeassistant.exceptions import ConfigEntryNotReady
from homeassistant.helpers.dispatcher import async_dispatcher_send

from . import bebe, palomar, servicios
from .const import CONF_CLAVE, CONF_HOGAR, senal_compra

_LOGGER = logging.getLogger(__name__)

PLATFORMS = [Platform.SENSOR, Platform.SWITCH, Platform.TODO]


@dataclass
class DatosPalomar:
    """Lo que la integración tiene en marcha para un hogar."""

    cliente: Any
    vigilancias: list[Any] = field(default_factory=list)
    items: list[palomar.ItemCompra] = field(default_factory=list)
    cargado: bool = False  # True cuando ha llegado la compra por primera vez
    catalogo: list[palomar.Producto] = field(default_factory=list)
    catalogo_cargado: bool = False
    sincronizador: Any = None  # sincronizador.Sincronizador
    bebe: Any = None  # bebe.FirestoreBebe: bebé y menú
    boton: Any = None  # bebe.Boton: pulsaciones del botón Zigbee y su «deshacer»
    cerrojo: asyncio.Lock = field(default_factory=asyncio.Lock)


type PalomarConfigEntry = ConfigEntry[DatosPalomar]


async def async_setup_entry(hass: HomeAssistant, entry: PalomarConfigEntry) -> bool:
    """Conecta con Firestore, empieza a escuchar y arranca la sincronización."""
    from .sincronizador import Sincronizador  # noqa: PLC0415  (evita un import circular)

    try:
        cliente = await hass.async_add_executor_job(palomar.crear_cliente, entry.data[CONF_CLAVE])
    except Exception as err:
        raise ConfigEntryNotReady(f"No se pudo conectar con Firestore: {err}") from err

    datos = DatosPalomar(cliente)
    datos.bebe = bebe.FirestoreBebe(cliente, entry.data[CONF_HOGAR])
    datos.boton = bebe.Boton(datos.bebe)
    entry.runtime_data = datos
    servicios.registrar(hass)
    datos.sincronizador = Sincronizador(hass, entry, datos)

    @callback
    def compra_recibida(items: list[palomar.ItemCompra]) -> None:
        """Ya en el bucle de Home Assistant: guarda la compra, avisa a las entidades y sincroniza."""
        if entry.runtime_data is not datos:  # llegó tarde, tras descargar la integración
            return
        datos.items = items
        datos.cargado = True
        pendientes = [i.nombre for i in items if not i.cogido]
        _LOGGER.debug(
            "Compra recibida: %d pendientes, %d cogidos. Pendientes: %s",
            len(pendientes),
            len(items) - len(pendientes),
            ", ".join(pendientes) or "(nada)",
        )
        async_dispatcher_send(hass, senal_compra(entry.entry_id))
        datos.sincronizador.programar()

    @callback
    def catalogo_recibido(productos: list[palomar.Producto]) -> None:
        if entry.runtime_data is not datos:
            return
        datos.catalogo = productos
        datos.catalogo_cargado = True
        datos.sincronizador.programar()

    # Firestore llama desde su propio hilo: se pasa al bucle de Home Assistant.
    def al_cambiar_compra(items: list[palomar.ItemCompra]) -> None:
        hass.loop.call_soon_threadsafe(compra_recibida, items)

    def al_cambiar_catalogo(productos: list[palomar.Producto]) -> None:
        hass.loop.call_soon_threadsafe(catalogo_recibido, productos)

    await datos.sincronizador.iniciar()
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    hogar = entry.data[CONF_HOGAR]
    datos.vigilancias.append(
        await hass.async_add_executor_job(palomar.escuchar_catalogo, cliente, hogar, al_cambiar_catalogo)
    )
    datos.vigilancias.append(
        await hass.async_add_executor_job(palomar.escuchar_lista, cliente, hogar, al_cambiar_compra)
    )
    return True


async def async_unload_entry(hass: HomeAssistant, entry: PalomarConfigEntry) -> bool:
    """Para la sincronización y la escucha, y cierra la conexión."""
    datos = entry.runtime_data
    await datos.sincronizador.parar()
    descargado = await hass.config_entries.async_unload_platforms(entry, PLATFORMS)
    for vigilancia in datos.vigilancias:
        await hass.async_add_executor_job(vigilancia.unsubscribe)
    await hass.async_add_executor_job(palomar.cerrar, datos.cliente)
    return descargado
