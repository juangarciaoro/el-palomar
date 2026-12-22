"""Lo que la skill apunta y deshace en la sección Bebé (docs/PLAN-v2.2.md, punto 21).

La lógica y las frases salen de custom_components/el_palomar/bebe.py, las mismas del botón Zigbee.
Aquí solo está lo que cambia en una Lambda, que no guarda memoria entre una orden y la siguiente:
- lo necesario para «deshaz lo último» se guarda en Firestore, en hogares/{h}/alexa/deshacer;
- cada orden se escribe en un solo lote, junto con su «deshacer»: o entra todo o no entra nada.
"""

from __future__ import annotations

from datetime import datetime, timedelta, tzinfo
from typing import Any

from el_palomar.bebe import MAX_DESHACER, Boton, FirestoreBebe, Sueno, hora_hablada

QUIEN = "Alexa"  # sale en la app como quien apuntó la toma o el sueño
UID = "alexa"
CADUCA_DESHACER = timedelta(hours=12)  # «lo último» de hace días ya no se deshace por accidente
ESPERA_ESCRITURA = 4  # segundos; Alexa solo espera 8 a la respuesta entera


class AlmacenLote(FirestoreBebe):
    """Como FirestoreBebe, pero las escrituras se juntan en un lote y no salen hasta `confirmar`.

    Guarda los mismos campos que la app: las reglas no admiten otros.
    """

    def __init__(self, cliente: Any, hogar_id: str) -> None:
        super().__init__(cliente, hogar_id)
        self._lote = cliente.batch()

    def anadir_toma(self, hora: datetime) -> str:
        ref = self._tomas().document()
        self._lote.set(ref, {"hora": hora, "uid": UID, "quien": QUIEN, "ml": None})
        return ref.id

    def borrar_toma(self, ident: str) -> None:
        self._lote.delete(self._tomas().document(ident))

    def dormir(self, inicio: datetime) -> str:
        ref = self._suenos().document()
        self._lote.set(ref, {"inicio": inicio, "fin": None, "uid": UID, "quien": QUIEN})
        return ref.id

    def despertar(self, ident: str, fin: datetime) -> None:
        self._lote.update(self._suenos().document(ident), {"fin": fin})

    def reabrir_sueno(self, ident: str) -> None:
        self._lote.update(self._suenos().document(ident), {"fin": None})

    def borrar_sueno(self, ident: str) -> None:
        self._lote.delete(self._suenos().document(ident))

    def hora_toma(self, ident: str) -> datetime | None:
        """Hora de una toma, o None si ya no existe (se borró desde la app)."""
        return (self._tomas().document(ident).get().to_dict() or {}).get("hora")

    def sueno(self, ident: str) -> Sueno | None:
        datos = self._suenos().document(ident).get().to_dict()
        return Sueno(ident, datos["inicio"], datos.get("fin")) if datos else None

    # ─── memoria de «deshacer» ───

    def _memoria(self) -> Any:
        return self._hogar.collection("alexa").document("deshacer")

    def leer_historial(self) -> list[dict[str, Any]]:
        return (self._memoria().get().to_dict() or {}).get("ordenes") or []

    def confirmar(self, historial: list[dict[str, Any]]) -> None:
        """Envía de una vez las escrituras pendientes y la memoria de «deshacer»."""
        self._lote.set(self._memoria(), {"ordenes": historial[-MAX_DESHACER:]})
        self._lote.commit(timeout=ESPERA_ESCRITURA)


class Apuntes:
    """Las acciones de voz. Cada una devuelve lo que dice Alexa."""

    def __init__(self, cliente: Any, hogar_id: str, zona: tzinfo) -> None:
        self._cliente = cliente
        self._hogar_id = hogar_id
        self._zona = zona

    def toma(self, ahora: datetime) -> str:
        """Igual que una pulsación del botón: si estaba dormido, antes «se ha despertado»."""
        almacen = self._almacen()
        boton = Boton(almacen)
        frase = boton.toma(ahora)
        self._guardar(almacen, ahora, boton.historial[-1])
        return f"{frase}."

    def dormido(self, ahora: datetime) -> str:
        almacen = self._almacen()
        en_curso = almacen.sueno_en_curso()
        if en_curso is not None:
            return f"Ya estaba dormido desde {self._hora(en_curso.inicio)}."
        self._guardar(almacen, ahora, [("borrar_sueno", almacen.dormir(ahora))])
        return "Se ha dormido."

    def despierto(self, ahora: datetime) -> str:
        almacen = self._almacen()
        en_curso = almacen.sueno_en_curso()
        if en_curso is None:
            return "Ya estaba despierto."
        almacen.despertar(en_curso.id, ahora)
        self._guardar(almacen, ahora, [("reabrir_sueno", en_curso.id)])
        return "Se ha despertado."

    def deshacer(self, ahora: datetime) -> str:
        """Deshace la última orden de voz (no lo apuntado con el botón o la app) y dice cuál era."""
        almacen = self._almacen()
        historial = almacen.leer_historial()
        if not historial or historial[-1]["hora"] < ahora - CADUCA_DESHACER:
            return "No tengo nada reciente que deshacer."
        orden = historial.pop()
        hecho = [self._deshacer_paso(almacen, p["accion"], p["id"]) for p in reversed(orden["pasos"])]
        almacen.confirmar(historial)
        frase = " y ".join(hecho)
        return f"{frase[0].upper()}{frase[1:]}."

    def _deshacer_paso(self, almacen: AlmacenLote, accion: str, ident: str) -> str:
        """Deshace un paso y lo cuenta. Si alguien lo cambió después en la app, no lo pisa."""
        if accion == "borrar_toma":
            hora = almacen.hora_toma(ident)
            if hora is None:
                return "esa toma ya no estaba"
            almacen.borrar_toma(ident)
            return f"he quitado la toma de {self._hora(hora)}"

        sueno = almacen.sueno(ident)
        if sueno is None:
            return "ese sueño ya no estaba"
        inicio = self._hora(sueno.inicio)
        if accion == "borrar_sueno":
            if sueno.fin is not None:
                return f"el sueño de {inicio} ya ha terminado, así que lo dejo como está"
            almacen.borrar_sueno(ident)
            return f"he quitado el sueño que empezó a {inicio}"
        # reabrir_sueno
        if almacen.sueno_en_curso() is not None:
            return "ya hay un sueño en marcha, así que lo dejo como está"
        almacen.reabrir_sueno(ident)
        return f"vuelve a estar dormido desde {inicio}"

    def _almacen(self) -> AlmacenLote:
        return AlmacenLote(self._cliente, self._hogar_id)

    def _guardar(self, almacen: AlmacenLote, ahora: datetime, pasos: list[tuple[str, str]]) -> None:
        # Firestore no admite listas dentro de listas: cada paso va como mapa.
        orden = {"hora": ahora, "pasos": [{"accion": accion, "id": ident} for accion, ident in pasos]}
        almacen.confirmar([*almacen.leer_historial(), orden])

    def _hora(self, dt: datetime) -> str:
        return hora_hablada(dt.astimezone(self._zona))
