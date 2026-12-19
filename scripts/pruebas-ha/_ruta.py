"""Deja importar los módulos puros de la integración (el_palomar.normalizacion…) sin cargar
Home Assistant: registra el paquete a mano para que no se ejecute su __init__.py."""

import pathlib
import sys
import types

CARPETA = pathlib.Path(__file__).resolve().parents[2] / "custom_components" / "el_palomar"

if "el_palomar" not in sys.modules:
    paquete = types.ModuleType("el_palomar")
    paquete.__path__ = [str(CARPETA)]
    sys.modules["el_palomar"] = paquete
