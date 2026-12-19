"""Pruebas de normalizacion.py. Mismos casos que NormalizacionTest.kt y normalizacion.test.js.

Ejecutar desde la raíz del repo: python -m unittest discover -s scripts/pruebas-ha
"""

import unittest

import _ruta  # noqa: F401
from el_palomar.normalizacion import capitalizar, clave, distancia, limpiar, normalizar, slug


class Normalizacion(unittest.TestCase):
    def test_emojis(self):
        self.assertEqual(limpiar("Lechuga 🥬"), "Lechuga")
        self.assertEqual(limpiar("Mayonesa 🫙⚪"), "Mayonesa")
        self.assertEqual(limpiar("🍶​ Bebida"), "Bebida")

    def test_acentos_y_plurales(self):
        self.assertEqual(clave("Brocoli"), clave("Brócoli"))
        self.assertEqual(clave("berenjena"), clave("Berenjenas"))
        self.assertEqual(clave("Huevo"), clave("Huevos"))
        self.assertEqual(clave("tomate"), clave("Tomates"))
        self.assertEqual(clave("Limón"), clave("Limones"))
        self.assertEqual(clave("Bollos pan pa mojar pil pil 🥖"), clave("Bollo pan pa mojar pil pil"))
        self.assertNotEqual(clave("Pasta"), clave("Pasas"))

    def test_conectores(self):
        self.assertEqual(clave("Caldo pescado"), clave("Caldo de pescado"))
        self.assertEqual(clave("Pimientos del piquillo"), clave("Pimientos de piquillo"))
        self.assertEqual(clave("Harina de repostería"), clave("Harina reposteria"))

    def test_slugs_como_en_la_migracion(self):
        self.assertEqual(slug("Cebolla roja"), "cebolla-roja")
        self.assertEqual(slug("Carnicería"), "carniceria")
        self.assertEqual(normalizar("Brócoli"), "brocoli")
        self.assertEqual(slug("🥬"), "sin-nombre")

    def test_como_lo_devuelve_alexa(self):
        # Alexa cambia las mayúsculas: «Prueba Palomar» vuelve como «Prueba palomar».
        self.assertEqual(clave("Prueba palomar"), clave("Prueba Palomar"))
        self.assertEqual(capitalizar("pan de prueba"), "Pan de prueba")
        self.assertEqual(capitalizar(""), "")

    def test_distancia(self):
        self.assertEqual(distancia("tortilla y tomate alilnado", "tortilla y tomate alinado"), 1)
        self.assertEqual(distancia("", "abc"), 3)


if __name__ == "__main__":
    unittest.main()
