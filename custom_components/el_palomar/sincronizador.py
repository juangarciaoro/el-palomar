"""Rondas de sincronización compra ⇄ Alexa dentro de Home Assistant.

Une la lógica pura (sincronizacion.py) con el mundo real:
- lee la lista de Alexa con la acción todo.get_items de la entidad de Alexa Devices;
- la compra y el catálogo le llegan de los listeners de Firestore (__init__.py);
- ejecuta las acciones: en Alexa con todo.add_item / update_item / remove_item, y en la
  app con las escrituras de palomar.py;
- guarda la memoria de parejas en .storage, así sobrevive a reinicios.

Solo hace algo con el interruptor «Sincronizar con Alexa» encendido.
"""

from __future__ import annotations

from collections.abc import Callable
from datetime import datetime, timedelta
import logging
import time
from typing import TYPE_CHECKING, Any

from homeassistant.const import STATE_UNAVAILABLE, STATE_UNKNOWN
from homeassistant.core import Event, HomeAssistant, callback
from homeassistant.helpers.dispatcher import async_dispatcher_send
from homeassistant.helpers.event import (
    async_call_later,
    async_track_state_change_event,
    async_track_time_interval,
)
from homeassistant.helpers.storage import Store
from homeassistant.util import dt as dt_util

from . import palomar
from .const import CONF_HOGAR, CONF_LISTA_ALEXA, DOMAIN, senal_estado
from .sincronizacion import (
    AnadirEnAlexa,
    AnadirEnApp,
    ElementoAlexa,
    MarcarEnAlexa,
    MarcarEnApp,
    Memoria,
    QuitarDeAlexa,
    QuitarDeApp,
    decidir,
    fallo,
)

if TYPE_CHECKING:
    from . import DatosPalomar, PalomarConfigEntry

_LOGGER = logging.getLogger(__name__)

ESPERA_RONDA = 2.0  # s: junta cambios seguidos en una sola ronda
CADA = timedelta(seconds=30)  # ronda periódica (las esperas tras escribir caducan con el tiempo)
VERSION_ALMACEN = 1


class Sincronizador:
    """Una instancia por hogar configurado."""

    def __init__(self, hass: HomeAssistant, entry: PalomarConfigEntry, datos: DatosPalomar) -> None:
        self.hass = hass
        self.entry = entry
        self.datos = datos
        self.lista_alexa: str | None = entry.data.get(CONF_LISTA_ALEXA)
        self.activa = False
        self.memoria = Memoria()
        self.ultima: datetime | None = None  # última ronda completa
        self.ultimo_error: str | None = None
        self._almacen: Store[dict[str, Any]] = Store(hass, VERSION_ALMACEN, f"{DOMAIN}.{entry.entry_id}")
        self._programada: Callable[[], None] | None = None
        self._en_marcha = False
        self._otra_vez = False
        self._quitar: list[Callable[[], None]] = []

    # ─── ciclo de vida ───

    async def iniciar(self) -> None:
        guardado = await self._almacen.async_load() or {}
        self.activa = bool(guardado.get("activa", False))
        self.memoria = Memoria.desde_dict(guardado.get("memoria"))
        self._quitar.append(async_track_time_interval(self.hass, self._cada_rato, CADA))
        if self.lista_alexa:
            self._quitar.append(
                async_track_state_change_event(self.hass, [self.lista_alexa], self._alexa_cambia)
            )
        _LOGGER.info(
            "Sincronización con Alexa %s (lista %s, %d parejas guardadas)",
            "ENCENDIDA" if self.activa else "apagada",
            self.lista_alexa or "sin elegir",
            len(self.memoria.parejas),
        )
        self.programar()

    async def parar(self) -> None:
        for quitar in self._quitar:
            quitar()
        self._quitar.clear()
        if self._programada is not None:
            self._programada()
            self._programada = None

    async def poner_activa(self, activa: bool) -> None:
        self.activa = activa
        await self._guardar()
        _LOGGER.info("Sincronización con Alexa %s", "ENCENDIDA" if activa else "apagada")
        self._avisar()
        self.programar()

    # ─── cuándo hay ronda ───

    @callback
    def programar(self) -> None:
        """Pide una ronda dentro de ESPERA_RONDA s (si ya había una pedida, no hace nada)."""
        if not self.activa or self._programada is not None:
            return
        self._programada = async_call_later(self.hass, ESPERA_RONDA, self._toca)

    @callback
    def _cada_rato(self, _ahora: datetime) -> None:
        self.programar()

    @callback
    def _alexa_cambia(self, _evento: Event) -> None:
        self.programar()

    async def _toca(self, _ahora: datetime) -> None:
        self._programada = None
        if self._en_marcha:  # ya hay una ronda: que repita al acabar
            self._otra_vez = True
            return
        self._en_marcha = True
        try:
            await self._ronda()
        except Exception as err:
            _LOGGER.exception("Error en la sincronización con Alexa")
            self.ultimo_error = str(err)
        finally:
            self._en_marcha = False
            self._avisar()
        if self._otra_vez:
            self._otra_vez = False
            self.programar()

    # ─── la ronda ───

    async def _ronda(self) -> None:
        if not self.activa:
            return
        if not self.lista_alexa:
            self.ultimo_error = "No hay lista de Alexa elegida en la configuración"
            return
        if not (self.datos.cargado and self.datos.catalogo_cargado):
            return  # aún no ha llegado la compra o el catálogo de Firestore
        alexa = await self._leer_alexa()
        if alexa is None:
            self.ultimo_error = f"La lista de Alexa ({self.lista_alexa}) no está disponible"
            return

        acciones, self.memoria = decidir(
            self.datos.items, alexa, self.memoria, time.time(), palomar.nuevo_id
        )
        errores = []
        for accion in acciones:
            try:
                await self._ejecutar(accion)
            except Exception as err:
                _LOGGER.warning("No se pudo hacer %s: %s", accion, err)
                fallo(self.memoria, accion)
                errores.append(f"{type(accion).__name__}: {err}")
        if acciones:
            await self._guardar()
        self.ultima = dt_util.utcnow()
        if self.memoria.aviso and self.memoria.aviso != self.ultimo_error:  # solo cuando cambia
            _LOGGER.warning(self.memoria.aviso)
        self.ultimo_error = "; ".join(errores) or self.memoria.aviso

    async def _leer_alexa(self) -> list[ElementoAlexa] | None:
        """Lista completa de Alexa, o None si la entidad no está disponible."""
        estado = self.hass.states.get(self.lista_alexa)
        if estado is None or estado.state in (STATE_UNAVAILABLE, STATE_UNKNOWN):
            return None
        respuesta = await self.hass.services.async_call(
            "todo",
            "get_items",
            {"status": ["needs_action", "completed"]},
            target={"entity_id": self.lista_alexa},
            blocking=True,
            return_response=True,
        )
        elementos = (respuesta or {}).get(self.lista_alexa, {}).get("items", [])
        return [
            ElementoAlexa(e["uid"], e.get("summary") or "", e.get("status") == "completed")
            for e in elementos
            if e.get("uid")
        ]

    async def _ejecutar(self, accion: Any) -> None:
        hogar = self.entry.data[CONF_HOGAR]
        cliente = self.datos.cliente
        hacer = self.hass.async_add_executor_job
        if isinstance(accion, AnadirEnApp):
            _LOGGER.info("Alexa → app: añadir «%s»", accion.nombre)
            await hacer(palomar.anadir, cliente, hogar, accion.app_id, accion.nombre, self.datos.catalogo)
        elif isinstance(accion, MarcarEnApp):
            _LOGGER.info("Alexa → app: %s %s", "coger" if accion.cogido else "descoger", self._nombre(accion.app_id))
            await hacer(palomar.marcar, cliente, hogar, accion.app_id, accion.cogido)
        elif isinstance(accion, QuitarDeApp):
            _LOGGER.info("Alexa → app: quitar %s", self._nombre(accion.app_id))
            await hacer(palomar.quitar, cliente, hogar, accion.app_id)
        elif isinstance(accion, AnadirEnAlexa):
            _LOGGER.info("App → Alexa: añadir «%s»", accion.nombre)
            await self._todo("add_item", {"item": accion.nombre})
        elif isinstance(accion, MarcarEnAlexa):
            _LOGGER.info("App → Alexa: %s %s", "completar" if accion.completado else "descompletar", accion.alexa_uid)
            estado = "completed" if accion.completado else "needs_action"
            await self._todo("update_item", {"item": accion.alexa_uid, "status": estado})
        elif isinstance(accion, QuitarDeAlexa):
            _LOGGER.info("App → Alexa: quitar %s", accion.alexa_uid)
            await self._todo("remove_item", {"item": [accion.alexa_uid]})

    async def _todo(self, servicio: str, datos: dict[str, Any]) -> None:
        await self.hass.services.async_call(
            "todo", servicio, datos, target={"entity_id": self.lista_alexa}, blocking=True
        )

    # ─── auxiliares ───

    def _nombre(self, app_id: str) -> str:
        item = next((i for i in self.datos.items if i.id == app_id), None)
        return f"«{item.nombre}»" if item else app_id

    async def _guardar(self) -> None:
        await self._almacen.async_save({"activa": self.activa, "memoria": self.memoria.a_dict()})

    @callback
    def _avisar(self) -> None:
        async_dispatcher_send(self.hass, senal_estado(self.entry.entry_id))
