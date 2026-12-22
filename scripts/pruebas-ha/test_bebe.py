"""Pruebas de bebe.py: el botón Zigbee y las frases de Alexa.

Ejecutar desde la raíz del repo: python -m unittest discover -s scripts/pruebas-ha
"""

from datetime import date, datetime, timedelta, timezone
import itertools
import unittest


import _ruta  # noqa: F401
from el_palomar.bebe import (
    Boton,
    Sueno,
    Toma,
    dia_de,
    duracion_hablada,
    frase_menu,
    frase_toma,
    media_entre_tomas,
)

MADRID = timezone(timedelta(hours=1), "Madrid")  # hora de invierno (Windows no trae zoneinfo)


def hora(h, m=0, dia=22):
    return datetime(2026, 12, dia, h, m, tzinfo=MADRID)


class AlmacenFalso:
    """Tomas y sueños en memoria, con las mismas operaciones que FirestoreBebe."""

    def __init__(self):
        self.tomas: dict[str, datetime] = {}
        self.suenos: dict[str, list] = {}  # id → [inicio, fin]
        self._ids = (f"id{n}" for n in itertools.count())

    def sueno_en_curso(self):
        abiertos = [Sueno(i, s[0], None) for i, s in self.suenos.items() if s[1] is None]
        return max(abiertos, key=lambda s: s.inicio, default=None)

    def anadir_toma(self, h):
        ident = next(self._ids)
        self.tomas[ident] = h
        return ident

    def borrar_toma(self, ident):
        del self.tomas[ident]

    def dormir(self, inicio):
        ident = next(self._ids)
        self.suenos[ident] = [inicio, None]
        return ident

    def despertar(self, ident, fin):
        self.suenos[ident][1] = fin

    def reabrir_sueno(self, ident):
        self.suenos[ident][1] = None

    def borrar_sueno(self, ident):
        del self.suenos[ident]


class BotonTest(unittest.TestCase):
    def setUp(self):
        self.almacen = AlmacenFalso()
        self.boton = Boton(self.almacen)

    def test_toma_despierto(self):
        self.assertEqual(self.boton.toma(hora(3)), "Toma apuntada")
        self.assertEqual(list(self.almacen.tomas.values()), [hora(3)])

    def test_toma_dormido_primero_despierta(self):
        self.almacen.dormir(hora(1))
        self.assertEqual(self.boton.toma(hora(3)), "Se ha despertado y toma apuntada")
        self.assertIsNone(self.almacen.sueno_en_curso())
        self.assertEqual(len(self.almacen.tomas), 1)
        # Deshacer quita la toma y le vuelve a dormir.
        self.assertEqual(self.boton.deshacer(), "Deshecho")
        self.assertEqual(self.almacen.tomas, {})
        self.assertIsNotNone(self.almacen.sueno_en_curso())

    def test_doble_alterna(self):
        self.assertEqual(self.boton.alternar_sueno(hora(20)), "Se ha dormido")
        self.assertEqual(self.boton.alternar_sueno(hora(23)), "Se ha despertado")
        self.assertEqual(list(self.almacen.suenos.values()), [[hora(20), hora(23)]])
        self.boton.deshacer()  # vuelve a estar dormido
        self.assertIsNotNone(self.almacen.sueno_en_curso())
        self.boton.deshacer()  # y el sueño desaparece
        self.assertEqual(self.almacen.suenos, {})
        self.assertEqual(self.boton.deshacer(), "Nada que deshacer")


class FrasesTest(unittest.TestCase):
    def test_duraciones(self):
        self.assertEqual(duracion_hablada(timedelta(minutes=130)), "2 horas y 10 minutos")
        self.assertEqual(duracion_hablada(timedelta(hours=1)), "1 hora")
        self.assertEqual(duracion_hablada(timedelta(minutes=1)), "1 minuto")
        self.assertEqual(duracion_hablada(timedelta(seconds=20)), "menos de un minuto")

    def test_media_sin_intervalos_largos(self):
        tomas = [Toma("a", hora(2, dia=21)), Toma("b", hora(6)), Toma("c", hora(9)), Toma("d", hora(13))]
        # 21 a las 2 → 22 a las 6 son 28 h: no cuenta. Quedan 6→9 (de noche) y 9→13 (de día).
        self.assertEqual(media_entre_tomas(tomas, hora(14)), (timedelta(hours=4), True))
        self.assertEqual(media_entre_tomas(tomas, hora(23)), (timedelta(hours=3), True))
        # Sin intervalos de la misma franja, todos.
        solo_dia = [Toma("x", hora(10)), Toma("y", hora(13))]
        self.assertEqual(media_entre_tomas(solo_dia, hora(23)), (timedelta(hours=3), False))

    def test_frase_toma(self):
        tomas = [Toma("a", hora(9, 5)), Toma("b", hora(12, 50)), Toma("c", hora(16, 55))]
        # Intervalos de 3 h 45 y 4 h 05: media 3 h 55; siguiente sobre las 20:50.
        frase = frase_toma(tomas, None, hora(19, 5), MADRID)
        self.assertEqual(
            frase,
            "La última toma fue a las 16:55, hace 2 horas y 10 minutos. De día suele comer cada 3 horas y 55 minutos, "
            "así que la siguiente sería sobre las 20:50, dentro de 1 hora y 45 minutos.",
        )
        tarde = frase_toma(tomas, Sueno("s", hora(19, 30), None), hora(21, 30), MADRID)
        self.assertIn("ya le tocaría: la siguiente era sobre las 20:50.", tarde)
        self.assertTrue(tarde.endswith("Ahora está dormido desde las 19:30."))

    def test_frase_toma_en_utc(self):
        # Firestore devuelve las horas en UTC: se dicen en la hora de casa.
        toma = Toma("a", datetime(2026, 12, 22, 0, 5, tzinfo=timezone.utc))
        self.assertTrue(frase_toma([toma], None, hora(2), MADRID).startswith("La última toma fue a la 1:05"))
        self.assertEqual(frase_toma([], None, hora(2), MADRID), "No hay ninguna toma apuntada en los últimos días.")

    def test_dia(self):
        self.assertEqual(dia_de("comida", hora(15, 59)), (date(2026, 12, 22), "hoy"))
        self.assertEqual(dia_de("comida", hora(16)), (date(2026, 12, 23), "mañana"))
        self.assertEqual(dia_de("cena", hora(21)), (date(2026, 12, 22), "hoy"))
        self.assertEqual(dia_de("cena", hora(22, 30)), (date(2026, 12, 23), "mañana"))

    def test_frase_menu(self):
        self.assertEqual(frase_menu("cena", {"tipo": "receta", "texto": "Lomo y ensalada"}, "hoy"), "Hoy de cena hay lomo y ensalada.")
        self.assertEqual(frase_menu("comida", {"tipo": "texto", "texto": "BBQ"}, "mañana"), "Mañana de comida hay BBQ.")
        self.assertEqual(frase_menu("cena", {"tipo": "fuera", "texto": "Casa de los abuelos"}, "hoy"), "Hoy la cena es fuera de casa: Casa de los abuelos.")
        self.assertEqual(frase_menu("cena", {"tipo": "sobras", "texto": "Puchero"}, "hoy"), "Hoy de cena hay sobras de puchero.")
        self.assertEqual(frase_menu("cena", {"tipo": "sobras", "texto": ""}, "hoy"), "Hoy de cena hay sobras.")
        self.assertEqual(frase_menu("comida", None, "mañana"), "Mañana la comida aún no está en el menú.")


if __name__ == "__main__":
    unittest.main()
