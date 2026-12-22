"""Las preguntas de solo lectura: comida, cena y próxima toma. Las frases son las de bebe.py."""

from __future__ import annotations

from datetime import date, datetime, timedelta, tzinfo
import re
from typing import Any

from el_palomar import bebe

DIAS = ("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
MESES = (
    "enero", "febrero", "marzo", "abril", "mayo", "junio",
    "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
)  # fmt: skip

# AMAZON.DATE da «2026-12-24»; «esta noche» llega como «2026-12-24TNI». Semanas («2026-W52»),
# meses y años no son un día concreto.
_DIA = re.compile(r"(\d{4}-\d{2}-\d{2})(T[A-Z]{2})?")


def frase_toma(cliente: Any, hogar_id: str, ahora: datetime, zona: tzinfo) -> str:
    datos = bebe.FirestoreBebe(cliente, hogar_id)
    tomas = datos.tomas_desde(ahora - timedelta(days=bebe.DIAS_MEDIA + 1))
    return bebe.frase_toma(tomas, datos.sueno_en_curso(), ahora, zona)


def frase_menu(cliente: Any, hogar_id: str, franja: str, dia: str | None, ahora: datetime) -> str:
    """`franja` es «comida» o «cena»; `dia`, lo que Alexa entendió como fecha (o None si no se dijo)."""
    if dia is None:
        fecha, cuando = bebe.dia_de(franja, ahora)
    else:
        encaja = _DIA.fullmatch(dia)
        if encaja is None:
            return "Pregúntame por un día concreto, como mañana o el jueves."
        fecha = date.fromisoformat(encaja[1])
        if fecha < ahora.date():
            return "Solo puedo decirte el menú de hoy en adelante."
        cuando = nombre_dia(fecha, ahora.date())
    hueco = bebe.FirestoreBebe(cliente, hogar_id).menu_del_dia(fecha).get(franja)
    return bebe.frase_menu(franja, hueco, cuando)


def nombre_dia(fecha: date, hoy: date) -> str:
    """«hoy», «mañana», «el jueves» o, a partir de una semana, «el jueves 7 de enero»."""
    faltan = (fecha - hoy).days
    if faltan < 2:
        return ("hoy", "mañana")[faltan]
    nombre = f"el {DIAS[fecha.weekday()]}"
    return nombre if faltan < 7 else f"{nombre} {fecha.day} de {MESES[fecha.month - 1]}"
