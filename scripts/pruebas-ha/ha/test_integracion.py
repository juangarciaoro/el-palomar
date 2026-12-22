"""La integración entera dentro de Home Assistant, con Firestore simulado y Local To-do como «Alexa».

Local To-do es una integración oficial de Home Assistant con una lista de tareas que admite las
mismas acciones que la de Alexa Devices (todo.get_items, add_item, update_item, remove_item).
"""

from __future__ import annotations

from dataclasses import replace
from datetime import timedelta

import pytest
from pytest_homeassistant_custom_component.common import MockConfigEntry, async_fire_time_changed

from custom_components.el_palomar import palomar
from custom_components.el_palomar.const import DOMAIN
from homeassistant.config_entries import ConfigEntryState
from homeassistant.core import HomeAssistant
from homeassistant.helpers import entity_registry as er
from homeassistant.util import dt as dt_util

ALEXA = "todo.alexa"


class Vigilancia:
    def __init__(self, oyentes, cb):
        self._oyentes, self._cb = oyentes, cb

    def unsubscribe(self):
        self._oyentes.remove(self._cb)


class FalsaFirestore:
    """Hace de Firestore: guarda la compra y avisa a los oyentes como los listeners de verdad."""

    def __init__(self):
        self.lista: dict[str, palomar.ItemCompra] = {}
        self.catalogo = [palomar.Producto("pan", "Pan", "panaderia")]
        self.anadidos: list[tuple[str, str, str]] = []  # (nombre, sección, añadido por)
        self._oyentes_lista: list = []
        self._oyentes_catalogo: list = []

    def poner(self, ident, nombre, cogido=False):
        self.lista[ident] = palomar.ItemCompra(ident, nombre, cogido, "varios", 1)
        self._emitir()

    def nombres(self, cogido=False):
        return sorted(i.nombre for i in self.lista.values() if i.cogido == cogido)

    def _emitir(self):
        for cb in list(self._oyentes_lista):
            cb(list(self.lista.values()))

    # ─── sustituyen a las funciones de palomar.py ───
    def crear_cliente(self, _info):
        return self

    def cerrar(self, _cliente):
        pass

    def escuchar_lista(self, _cliente, _hogar, cb):
        self._oyentes_lista.append(cb)
        cb(list(self.lista.values()))
        return Vigilancia(self._oyentes_lista, cb)

    def escuchar_catalogo(self, _cliente, _hogar, cb):
        self._oyentes_catalogo.append(cb)
        cb(list(self.catalogo))
        return Vigilancia(self._oyentes_catalogo, cb)

    def anadir(self, _cliente, _hogar, app_id, nombre, catalogo, anadido_por="alexa"):
        producto = palomar.buscar_producto(catalogo, nombre)
        nombre_final = producto.nombre if producto else nombre
        seccion = producto.seccion_id if producto else "varios"
        self.lista[app_id] = palomar.ItemCompra(app_id, nombre_final, False, seccion, 1)
        self.anadidos.append((nombre_final, seccion, anadido_por))
        self._emitir()

    def marcar(self, _cliente, _hogar, app_id, cogido):
        self.lista[app_id] = replace(self.lista[app_id], cogido=cogido)  # KeyError si no existe
        self._emitir()

    def quitar(self, _cliente, _hogar, app_id):
        self.lista.pop(app_id, None)
        self._emitir()


@pytest.fixture
def firestore(monkeypatch):
    falsa = FalsaFirestore()
    for nombre in ("crear_cliente", "cerrar", "escuchar_lista", "escuchar_catalogo", "anadir", "marcar", "quitar"):
        monkeypatch.setattr(palomar, nombre, getattr(falsa, nombre))
    return falsa


class Reloj:
    """Adelanta el reloj de Home Assistant para que salten las rondas (esperan 2 s)."""

    def __init__(self, hass):
        self.hass, self.ahora = hass, dt_util.utcnow()

    async def rondas(self, n=4):
        for _ in range(n):
            self.ahora += timedelta(seconds=3)
            async_fire_time_changed(self.hass, self.ahora)
            await self.hass.async_block_till_done()


async def alexa(hass, completados=False):
    respuesta = await hass.services.async_call(
        "todo", "get_items", {"status": ["completed" if completados else "needs_action"]},
        target={"entity_id": ALEXA}, blocking=True, return_response=True,
    )
    return sorted(e["summary"].lower() for e in respuesta[ALEXA]["items"])


async def uid_alexa(hass, nombre):
    respuesta = await hass.services.async_call(
        "todo", "get_items", {}, target={"entity_id": ALEXA}, blocking=True, return_response=True
    )
    return next(e["uid"] for e in respuesta[ALEXA]["items"] if e["summary"].lower() == nombre)


async def todo(hass, servicio, entidad, **datos):
    await hass.services.async_call("todo", servicio, datos, target={"entity_id": entidad}, blocking=True)


async def test_sincronizacion_completa(
    hass: HomeAssistant, firestore: FalsaFirestore, hass_storage, tmp_path
) -> None:
    reloj = Reloj(hass)
    # Local To-do guarda su lista en un archivo: que sea en una carpeta temporal.
    hass.config.config_dir = str(tmp_path)
    (tmp_path / ".storage").mkdir()

    # «Alexa»: una lista de Local To-do con «pan» pendiente y algo viejo completado.
    entrada_alexa = MockConfigEntry(domain="local_todo", data={"todo_list_name": "Alexa", "storage_key": "alexa"})
    entrada_alexa.add_to_hass(hass)
    assert await hass.config_entries.async_setup(entrada_alexa.entry_id)
    await hass.async_block_till_done()
    await todo(hass, "add_item", ALEXA, item="pan")
    await todo(hass, "add_item", ALEXA, item="Viejo")
    await todo(hass, "update_item", ALEXA, item="Viejo", status="completed")

    # La app: Almejas pendiente y Leche ya cogida.
    firestore.poner("a1", "Almejas")
    firestore.poner("a2", "Leche", cogido=True)

    entrada = MockConfigEntry(
        domain=DOMAIN,
        unique_id="h1",
        data={"clave": {"project_id": "p"}, "hogar": "h1", "nombre_hogar": "El Palomar", "lista_alexa": ALEXA},
    )
    entrada.add_to_hass(hass)
    assert await hass.config_entries.async_setup(entrada.entry_id)
    await hass.async_block_till_done()
    assert entrada.state is ConfigEntryState.LOADED

    # Las entidades, por su unique_id (el entity_id depende del nombre traducido).
    registro = er.async_get(hass)
    SENSOR = registro.async_get_entity_id("sensor", DOMAIN, f"{entrada.entry_id}_compra_pendiente")
    COMPRA = registro.async_get_entity_id("todo", DOMAIN, f"{entrada.entry_id}_compra")
    INTERRUPTOR = registro.async_get_entity_id("switch", DOMAIN, f"{entrada.entry_id}_sincronizar")
    print("Entidades:", SENSOR, COMPRA, INTERRUPTOR)
    assert SENSOR and COMPRA and INTERRUPTOR

    # Entidades: sensor, lista «Compra» e interruptor (apagado).
    assert hass.states.get(SENSOR).state == "1"
    assert hass.states.get(SENSOR).attributes["pendientes"] == ["Almejas"]
    assert hass.states.get(COMPRA).state == "1"
    assert hass.states.get(INTERRUPTOR).state == "off"

    # Apagado no toca nada.
    await reloj.rondas()
    assert await alexa(hass) == ["pan"]
    assert firestore.nombres() == ["Almejas"]

    # Encender: se juntan las dos listas. «pan» entra en la app con el producto del catálogo.
    await hass.services.async_call("switch", "turn_on", {"entity_id": INTERRUPTOR}, blocking=True)
    await reloj.rondas()
    assert firestore.nombres() == ["Almejas", "Pan"]
    assert ("Pan", "panaderia", "alexa") in firestore.anadidos
    assert await alexa(hass) == ["almejas", "pan"]
    assert await alexa(hass, completados=True) == ["viejo"]  # lo viejo no se toca
    assert firestore.nombres(cogido=True) == ["Leche"]  # lo cogido no se manda
    estado = hass.states.get(INTERRUPTOR)
    assert estado.state == "on"
    assert estado.attributes["emparejados"] == 2
    assert estado.attributes["ultimo_error"] is None
    assert hass_storage[f"{DOMAIN}.{entrada.entry_id}"]["data"]["activa"] is True

    # Coger en la app → completado en Alexa.
    firestore.marcar(None, None, "a1", True)
    await reloj.rondas()
    assert await alexa(hass, completados=True) == ["almejas", "viejo"]

    # Completar en Alexa → cogido en la app.
    await todo(hass, "update_item", ALEXA, item=await uid_alexa(hass, "pan"), status="completed")
    await reloj.rondas()
    assert firestore.nombres(cogido=True) == ["Almejas", "Leche", "Pan"]

    # Limpiar lo cogido en la app → se quita de Alexa.
    for ident in [i.id for i in firestore.lista.values() if i.cogido]:
        firestore.quitar(None, None, ident)
    await reloj.rondas()
    assert await alexa(hass) == []
    assert await alexa(hass, completados=True) == ["viejo"]

    # Por voz → a la app, en «Varios» porque no está en el catálogo.
    await todo(hass, "add_item", ALEXA, item="papel de cocina")
    await reloj.rondas()
    assert firestore.nombres() == ["Papel de cocina"]
    assert ("Papel de cocina", "varios", "alexa") in firestore.anadidos

    # Añadir en la lista «Compra» de Home Assistant → a la app y de ahí a Alexa.
    await todo(hass, "add_item", COMPRA, item="huevos")
    await reloj.rondas()
    assert firestore.nombres() == ["Huevos", "Papel de cocina"]
    assert ("Huevos", "varios", "homeassistant") in firestore.anadidos
    assert await alexa(hass) == ["huevos", "papel de cocina"]
    assert hass.states.get(SENSOR).state == "2"

    # Borrar en Alexa → se quita de la app.
    await todo(hass, "remove_item", ALEXA, item=[await uid_alexa(hass, "huevos")])
    await reloj.rondas()
    assert firestore.nombres() == ["Papel de cocina"]

    # Apagar: lo nuevo ya no pasa a Alexa.
    await hass.services.async_call("switch", "turn_off", {"entity_id": INTERRUPTOR}, blocking=True)
    firestore.poner("a9", "Sal")
    await reloj.rondas()
    assert await alexa(hass) == ["papel de cocina"]

    # Descargar la integración deja todo limpio.
    assert await hass.config_entries.async_unload(entrada.entry_id)
    await hass.async_block_till_done()
    assert entrada.state is ConfigEntryState.NOT_LOADED


class BebeFalso:
    """Sustituye a bebe.FirestoreBebe: tomas, sueños y menú en memoria."""

    def __init__(self, _cliente, _hogar):
        self.tomas: dict[str, object] = {}
        self.suenos: dict[str, list] = {}
        self.menu = {"comida": {"tipo": "receta", "texto": "Lentejas"}, "cena": {"tipo": "sobras", "texto": "Puchero"}}
        self._n = 0
        BebeFalso.ultimo = self

    def _id(self):
        self._n += 1
        return f"id{self._n}"

    def tomas_desde(self, _desde):
        from custom_components.el_palomar.bebe import Toma

        return [Toma(i, h) for i, h in self.tomas.items()]

    def sueno_en_curso(self):
        from custom_components.el_palomar.bebe import Sueno

        abiertos = [Sueno(i, s[0], None) for i, s in self.suenos.items() if s[1] is None]
        return max(abiertos, key=lambda s: s.inicio, default=None)

    def anadir_toma(self, hora):
        i = self._id()
        self.tomas[i] = hora
        return i

    def borrar_toma(self, i):
        del self.tomas[i]

    def dormir(self, inicio):
        i = self._id()
        self.suenos[i] = [inicio, None]
        return i

    def despertar(self, i, fin):
        self.suenos[i][1] = fin

    def reabrir_sueno(self, i):
        self.suenos[i][1] = None

    def borrar_sueno(self, i):
        del self.suenos[i]

    def menu_del_dia(self, _fecha):
        return self.menu


async def test_boton_y_preguntas(hass: HomeAssistant, firestore: FalsaFirestore, monkeypatch) -> None:
    from custom_components.el_palomar import bebe

    monkeypatch.setattr(bebe, "FirestoreBebe", BebeFalso)
    entrada = MockConfigEntry(
        domain=DOMAIN, unique_id="h1",
        data={"clave": {"project_id": "p"}, "hogar": "h1", "nombre_hogar": "El Palomar", "lista_alexa": ALEXA},
    )
    entrada.add_to_hass(hass)
    assert await hass.config_entries.async_setup(entrada.entry_id)
    await hass.async_block_till_done()
    falso = BebeFalso.ultimo

    async def llamar(servicio, **datos):
        r = await hass.services.async_call(DOMAIN, servicio, datos, blocking=True, return_response=True)
        return r["frase"]

    # Doble: se duerme. Simple: se despierta y toma. Larga: deshace (vuelve a dormir, sin toma).
    assert await llamar("alternar_sueno") == "Se ha dormido"
    assert await llamar("toma") == "Se ha despertado y toma apuntada"
    assert len(falso.tomas) == 1 and falso.sueno_en_curso() is None
    assert await llamar("deshacer") == "Deshecho"
    assert falso.tomas == {} and falso.sueno_en_curso() is not None

    # Preguntas.
    assert (await llamar("preguntar", pregunta="cena")).endswith("de cena hay sobras de puchero.")
    assert (await llamar("preguntar", pregunta="comida")).endswith("de comida hay lentejas.")
    await llamar("toma")
    assert (await llamar("preguntar", pregunta="toma")).startswith("La última toma fue a ")
