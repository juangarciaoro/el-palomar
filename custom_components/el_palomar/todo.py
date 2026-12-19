"""Lista de tareas «Compra»: la compra de la app vista (y editable) desde Home Assistant.

Añadir aquí es como añadir en la app (con el producto y la sección del catálogo); marcar es
coger, y borrar es quitar. Si la sincronización está encendida, todo pasa también a Alexa.
"""

from __future__ import annotations

from homeassistant.components.todo import (
    TodoItem,
    TodoItemStatus,
    TodoListEntity,
    TodoListEntityFeature,
)
from homeassistant.core import HomeAssistant
from homeassistant.helpers.dispatcher import async_dispatcher_connect
from homeassistant.helpers.entity_platform import AddConfigEntryEntitiesCallback

from . import PalomarConfigEntry, palomar
from .const import CONF_HOGAR, senal_compra
from .entidad import info_dispositivo
from .normalizacion import capitalizar, clave, limpiar


async def async_setup_entry(
    hass: HomeAssistant,
    entry: PalomarConfigEntry,
    async_add_entities: AddConfigEntryEntitiesCallback,
) -> None:
    async_add_entities([ListaCompra(entry)])


class ListaCompra(TodoListEntity):
    """La compra del hogar como lista de tareas."""

    _attr_has_entity_name = True
    _attr_translation_key = "compra"
    _attr_should_poll = False
    _attr_supported_features = (
        TodoListEntityFeature.CREATE_TODO_ITEM
        | TodoListEntityFeature.UPDATE_TODO_ITEM
        | TodoListEntityFeature.DELETE_TODO_ITEM
    )

    def __init__(self, entry: PalomarConfigEntry) -> None:
        self._entry = entry
        self._attr_unique_id = f"{entry.entry_id}_compra"
        self._attr_device_info = info_dispositivo(entry)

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
    def todo_items(self) -> list[TodoItem]:
        return [
            TodoItem(
                summary=i.nombre,
                uid=i.id,
                status=TodoItemStatus.COMPLETED if i.cogido else TodoItemStatus.NEEDS_ACTION,
            )
            for i in self._entry.runtime_data.items
        ]

    async def async_create_todo_item(self, item: TodoItem) -> None:
        datos = self._entry.runtime_data
        nombre = capitalizar(limpiar(item.summary or ""))
        if not nombre:
            return
        # Como la app: si ya está pendiente, no se apunta otra vez (aquí no hay unidades).
        if any(not i.cogido and clave(i.nombre) == clave(nombre) for i in datos.items):
            return
        await self.hass.async_add_executor_job(
            palomar.anadir,
            datos.cliente,
            self._entry.data[CONF_HOGAR],
            palomar.nuevo_id(),
            nombre,
            datos.catalogo,
            "homeassistant",
        )

    async def async_update_todo_item(self, item: TodoItem) -> None:
        # Solo se cambia cogido / no cogido; renombrar no existe en la app.
        if item.uid is None or item.status is None:
            return
        await self.hass.async_add_executor_job(
            palomar.marcar,
            self._entry.runtime_data.cliente,
            self._entry.data[CONF_HOGAR],
            item.uid,
            item.status == TodoItemStatus.COMPLETED,
        )

    async def async_delete_todo_items(self, uids: list[str]) -> None:
        for uid in uids:
            await self.hass.async_add_executor_job(
                palomar.quitar, self._entry.runtime_data.cliente, self._entry.data[CONF_HOGAR], uid
            )
