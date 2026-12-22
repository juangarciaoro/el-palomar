"""Bebé y menú para el botón Zigbee y las preguntas a Alexa (docs/PLAN-v2.2.md, puntos 19 y 20).

No depende de Home Assistant (se prueba suelto en scripts/pruebas-ha/test_bebe.py):
- `FirestoreBebe`: lecturas y escrituras en Firestore, bloqueantes (Home Assistant las llama
  desde su executor). Escriben igual que la app (android/.../data/BebeRepository.kt).
- `Boton`: qué hace cada pulsación y cómo se deshace.
- `frase_toma` y `frase_menu`: lo que dice Alexa.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta, tzinfo
from typing import Any, Protocol

QUIEN_BOTON = "Guardia nocturno"  # sale en la app como quien apuntó la toma o el sueño
UID_BOTON = "homeassistant"  # la app solo pide que sea un texto
INTERVALO_MAXIMO = timedelta(hours=12)  # como la app: intervalos más largos no cuentan para la media
DIAS_MEDIA = 3  # la media entre tomas se calcula con los últimos 3 días
MAX_DESHACER = 20

# Franja de noche, como en la app.
EMPIEZA_NOCHE = time(22, 0)
ACABA_NOCHE = time(9, 0)

# Hasta qué hora se habla de la comida o la cena de hoy; después, de la de mañana.
FIN_COMIDA = time(16, 0)
FIN_CENA = time(22, 0)


@dataclass(frozen=True)
class Toma:
    id: str
    hora: datetime


@dataclass(frozen=True)
class Sueno:
    id: str
    inicio: datetime
    fin: datetime | None


# ─── Firestore ───


class Almacen(Protocol):
    """Lo que el botón necesita de Firestore (en las pruebas, un falso en memoria)."""

    def sueno_en_curso(self) -> Sueno | None: ...
    def anadir_toma(self, hora: datetime) -> str: ...
    def borrar_toma(self, ident: str) -> None: ...
    def dormir(self, inicio: datetime) -> str: ...
    def despertar(self, ident: str, fin: datetime) -> None: ...
    def reabrir_sueno(self, ident: str) -> None: ...
    def borrar_sueno(self, ident: str) -> None: ...


class FirestoreBebe:
    """Colecciones bebeTomas, bebeSueno y menu de un hogar."""

    def __init__(self, cliente: Any, hogar_id: str) -> None:
        self._cliente = cliente
        self._hogar_id = hogar_id

    @property
    def _hogar(self) -> Any:
        """El documento del hogar (se pide al usarlo: crear esto no toca Firestore)."""
        return self._cliente.collection("hogares").document(self._hogar_id)

    def _tomas(self) -> Any:
        return self._hogar.collection("bebeTomas")

    def _suenos(self) -> Any:
        return self._hogar.collection("bebeSueno")

    def tomas_desde(self, desde: datetime) -> list[Toma]:
        from google.cloud.firestore_v1.base_query import FieldFilter  # noqa: PLC0415

        docs = self._tomas().where(filter=FieldFilter("hora", ">=", desde)).stream()
        tomas = [Toma(d.id, (d.to_dict() or {}).get("hora")) for d in docs]
        return sorted((t for t in tomas if isinstance(t.hora, datetime)), key=lambda t: t.hora)

    def sueno_en_curso(self) -> Sueno | None:
        """El sueño más reciente sin fin (empezado en los últimos 2 días)."""
        from google.cloud.firestore_v1.base_query import FieldFilter  # noqa: PLC0415

        desde = datetime.now().astimezone() - timedelta(days=2)
        docs = self._suenos().where(filter=FieldFilter("inicio", ">=", desde)).stream()
        abiertos = []
        for d in docs:
            datos = d.to_dict() or {}
            if isinstance(datos.get("inicio"), datetime) and datos.get("fin") is None:
                abiertos.append(Sueno(d.id, datos["inicio"], None))
        return max(abiertos, key=lambda s: s.inicio, default=None)

    def anadir_toma(self, hora: datetime) -> str:
        ref = self._tomas().document()
        ref.set({"hora": hora, "uid": UID_BOTON, "quien": QUIEN_BOTON, "ml": None})
        return ref.id

    def borrar_toma(self, ident: str) -> None:
        self._tomas().document(ident).delete()

    def dormir(self, inicio: datetime) -> str:
        ref = self._suenos().document()
        ref.set({"inicio": inicio, "fin": None, "uid": UID_BOTON, "quien": QUIEN_BOTON})
        return ref.id

    def despertar(self, ident: str, fin: datetime) -> None:
        self._suenos().document(ident).update({"fin": fin})

    def reabrir_sueno(self, ident: str) -> None:
        self._suenos().document(ident).update({"fin": None})

    def borrar_sueno(self, ident: str) -> None:
        self._suenos().document(ident).delete()

    def menu_del_dia(self, fecha: date) -> dict[str, Any]:
        """Documento menu/{yyyy-MM-dd}: {"comida": {tipo, texto…} | None, "cena": …}."""
        doc = self._hogar.collection("menu").document(fecha.isoformat()).get()
        return (doc.to_dict() or {}) if doc.exists else {}


# ─── botón ───


@dataclass
class Boton:
    """Las tres pulsaciones. Cada una recuerda cómo deshacerse (la larga deshace la última).

    La memoria se pierde al reiniciar Home Assistant: entonces no hay nada que deshacer.
    """

    almacen: Almacen
    historial: list[list[tuple[str, str]]] = field(default_factory=list)

    def _recordar(self, pasos: list[tuple[str, str]]) -> None:
        self.historial.append(pasos)
        del self.historial[:-MAX_DESHACER]

    def toma(self, ahora: datetime) -> str:
        """Una pulsación: si estaba dormido, primero «se ha despertado»; luego la toma."""
        pasos = []
        dormido = self.almacen.sueno_en_curso()
        if dormido is not None:
            self.almacen.despertar(dormido.id, ahora)
            pasos.append(("reabrir_sueno", dormido.id))
        pasos.append(("borrar_toma", self.almacen.anadir_toma(ahora)))
        self._recordar(pasos)
        return "Se ha despertado y toma apuntada" if dormido else "Toma apuntada"

    def alternar_sueno(self, ahora: datetime) -> str:
        """Doble pulsación: dormido ↔ despierto."""
        dormido = self.almacen.sueno_en_curso()
        if dormido is not None:
            self.almacen.despertar(dormido.id, ahora)
            self._recordar([("reabrir_sueno", dormido.id)])
            return "Se ha despertado"
        self._recordar([("borrar_sueno", self.almacen.dormir(ahora))])
        return "Se ha dormido"

    def deshacer(self) -> str:
        """Pulsación larga: deshace lo último que apuntó el botón."""
        if not self.historial:
            return "Nada que deshacer"
        for accion, ident in reversed(self.historial.pop()):
            getattr(self.almacen, accion)(ident)
        return "Deshecho"


# ─── frases para Alexa ───


def duracion_hablada(d: timedelta) -> str:
    """«2 horas y 10 minutos», «1 hora», «45 minutos», «menos de un minuto»."""
    minutos = max(0, int(d.total_seconds() // 60))
    h, m = divmod(minutos, 60)
    partes = []
    if h:
        partes.append("1 hora" if h == 1 else f"{h} horas")
    if m:
        partes.append("1 minuto" if m == 1 else f"{m} minutos")
    return " y ".join(partes) or "menos de un minuto"


def hora_hablada(dt: datetime) -> str:
    """«las 16:55», «la 1:05»."""
    return f"{'la' if dt.hour in (1, 13) else 'las'} {dt.hour}:{dt.minute:02d}"


def _redondear(d: timedelta, minutos: int = 5) -> timedelta:
    paso = minutos * 60
    return timedelta(seconds=round(d.total_seconds() / paso) * paso)


def es_noche(dt: datetime) -> bool:
    """La franja de noche de la app: de 22:00 a 9:00 (EstadisticasSueno en Bebe.kt)."""
    return dt.time() >= EMPIEZA_NOCHE or dt.time() < ACABA_NOCHE


def media_entre_tomas(tomas: list[Toma], ahora: datetime, zona: tzinfo | None = None) -> tuple[timedelta, bool] | None:
    """Media de los intervalos entre tomas seguidas de los últimos días (sin los de más de 12 h).

    De noche aguanta más que de día: si hay intervalos que empiezan en la misma franja que ahora
    (día o noche), solo cuentan esos, y el segundo valor es True. Si no, cuentan todos (False).
    """
    zona = zona or ahora.tzinfo
    recientes = sorted((t for t in tomas if t.hora >= ahora - timedelta(days=DIAS_MEDIA)), key=lambda t: t.hora)
    pares = [(a, b.hora - a.hora) for a, b in zip(recientes, recientes[1:]) if b.hora - a.hora <= INTERVALO_MAXIMO]
    if not pares:
        return None
    noche = es_noche(ahora.astimezone(zona))
    misma_franja = [d for a, d in pares if es_noche(a.hora.astimezone(zona)) == noche]
    usados = misma_franja or [d for _, d in pares]
    return sum(usados, timedelta()) / len(usados), bool(misma_franja)


def frase_toma(tomas: list[Toma], dormido: Sueno | None, ahora: datetime, zona: tzinfo) -> str:
    """«La última toma fue a las 16:55, hace 2 horas y 10 minutos. Suele comer cada…»."""
    if not tomas:
        return "No hay ninguna toma apuntada en los últimos días."
    ultima = max(tomas, key=lambda t: t.hora)
    local = ultima.hora.astimezone(zona)
    frase = f"La última toma fue a {hora_hablada(local)}, hace {duracion_hablada(ahora - ultima.hora)}."
    media = media_entre_tomas(tomas, ahora, zona)
    if media is not None:
        cada = _redondear(media[0])
        siguiente = local + cada
        franja = ("De noche" if es_noche(ahora.astimezone(zona)) else "De día") + " suele" if media[1] else "Suele"
        frase += f" {franja} comer cada {duracion_hablada(cada)}, así que "
        if siguiente > ahora:
            frase += f"la siguiente sería sobre {hora_hablada(siguiente)}, dentro de {duracion_hablada(_redondear(siguiente - ahora))}."
        else:
            frase += f"ya le tocaría: la siguiente era sobre {hora_hablada(siguiente)}."
    if dormido is not None:
        frase += f" Ahora está dormido desde {hora_hablada(dormido.inicio.astimezone(zona))}."
    return frase


def dia_de(franja: str, ahora: datetime) -> tuple[date, str]:
    """De qué día se habla: el de hoy hasta las 16:00 (comida) o las 22:00 (cena); luego, mañana."""
    fin = FIN_COMIDA if franja == "comida" else FIN_CENA
    if ahora.time() < fin:
        return ahora.date(), "hoy"
    return ahora.date() + timedelta(days=1), "mañana"


def _minuscula(texto: str) -> str:
    """«Lomo y ensalada» → «lomo y ensalada» (sin tocar siglas como «BBQ»)."""
    if len(texto) > 1 and texto[1].isupper():
        return texto
    return texto[:1].lower() + texto[1:]


def frase_menu(franja: str, hueco: Any, cuando: str) -> str:
    """Lo que dice Alexa de la comida o la cena. `hueco` es el mapa del documento del menú."""
    cuando_mayus = cuando.capitalize()
    nombre = "la comida" if franja == "comida" else "la cena"
    if not isinstance(hueco, dict):
        return f"{cuando_mayus} {nombre} aún no está en el menú."
    tipo = hueco.get("tipo") or "texto"
    texto = str(hueco.get("texto") or "").strip()
    if tipo == "fuera":
        return f"{cuando_mayus} {nombre} es fuera de casa" + (f": {texto}." if texto else ".")
    if tipo == "sobras":
        return f"{cuando_mayus} de {franja} hay sobras" + (f" de {_minuscula(texto)}." if texto else ".")
    if not texto:
        return f"{cuando_mayus} {nombre} aún no está en el menú."
    return f"{cuando_mayus} de {franja} hay {_minuscula(texto)}."
