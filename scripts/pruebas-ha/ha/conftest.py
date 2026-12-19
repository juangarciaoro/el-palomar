"""Prueba de la integración dentro de un Home Assistant de pruebas (pytest-homeassistant-custom-component).

Va en CI (trabajo «integracion» de home-assistant.yml). Home Assistant no funciona en Windows; en Linux:
  pip install pytest-homeassistant-custom-component ical
  python -m pytest scripts/pruebas-ha/ha -q
"""

import pathlib
import sys

import pytest

# La raíz del repo, para que Home Assistant encuentre custom_components/el_palomar.
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[3]))

pytest_plugins = "pytest_homeassistant_custom_component"


@pytest.fixture(autouse=True)
def auto_enable_custom_integrations(enable_custom_integrations):
    yield
