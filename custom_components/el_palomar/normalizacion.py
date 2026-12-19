"""Normalización de nombres, igual que la app.

Copia de android/.../data/modelo/Normalizacion.kt (y de scripts/migracion-v2/normalizacion.js).
Las tres deben dar lo mismo: lo que entra por Alexa tiene que casar con lo que hay en la app.
Si cambias una, cambia las otras y sus pruebas (scripts/pruebas-ha/test_normalizacion.py).
"""

from __future__ import annotations

import re
import unicodedata

# Kotlin quita los caracteres de categoría So (símbolos: emojis) y Cs (sustitutos), más el
# selector de variación y los caracteres de ancho cero. Python no tiene \p{So}: se mira la categoría.
_SUELTOS = {"️", "​", "‌", "‍", "⁠"}
# \s de Java (sin modo Unicode): solo espacio, tabulador y saltos.
_ESPACIOS = re.compile(r"[ \t\n\x0b\f\r]+")
_NO_ALFANUM = re.compile(r"[^a-z0-9ñ ]")
_CONECTORES = {"de", "del"}


def _es_emoji(c: str) -> bool:
    return c in _SUELTOS or unicodedata.category(c) in ("So", "Cs")


def limpiar(s: str) -> str:
    """Quita emojis y espacios sobrantes."""
    sin_emojis = "".join(c for c in s if not _es_emoji(c))
    return _ESPACIOS.sub(" ", sin_emojis).strip()  # trim() de Kotlin: cualquier espacio Unicode


def capitalizar(s: str) -> str:
    """Primera letra en mayúscula, el resto tal cual."""
    return s[:1].title() + s[1:]


def normalizar(s: str) -> str:
    """Minúsculas, sin acentos ni signos: para buscar ("Brócoli" → "brocoli")."""
    descompuesto = unicodedata.normalize("NFD", limpiar(s).lower())
    sin_acentos = "".join(c for c in descompuesto if unicodedata.category(c) != "Mn")
    return _ESPACIOS.sub(" ", _NO_ALFANUM.sub(" ", sin_acentos)).strip()


def clave(s: str) -> str:
    """Clave para detectar duplicados: además ignora plurales simples y "de"/"del"."""
    return " ".join(_singular(w) for w in normalizar(s).split(" ") if w and w not in _CONECTORES)


def slug(s: str) -> str:
    """Id de documento a partir de un nombre ("Cebolla roja" → "cebolla-roja")."""
    return normalizar(s).replace(" ", "-")[:80] or "sin-nombre"


def distancia(a: str, b: str) -> int:
    """Distancia de edición (Levenshtein), como en normalizacion.js."""
    anterior = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        actual = [i]
        for j, cb in enumerate(b, 1):
            actual.append(min(anterior[j] + 1, actual[j - 1] + 1, anterior[j - 1] + (ca != cb)))
        anterior = actual
    return anterior[-1]


def _singular(w: str) -> str:
    if len(w) <= 3 or not w.endswith("s"):
        return w
    r = w[:-1]  # tomates → tomate, huevos → huevo
    if len(r) > 4 and r.endswith("e") and r[-2] in "lnrdz":
        r = r[:-1]  # limones → limon, panes → pan
    return r
