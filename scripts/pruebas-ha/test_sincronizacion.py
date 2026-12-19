"""Pruebas de sincronizacion.py con un simulador de los dos lados.

Ejecutar desde la raíz del repo: python -m unittest discover -s scripts/pruebas-ha
"""

from dataclasses import dataclass
import itertools
import unittest

import _ruta  # noqa: F401
from el_palomar.sincronizacion import (
    ESPERA_DESAPARICION,
    GRACIA_ALEXA,
    LIMITE_ALEXA,
    AnadirEnAlexa,
    AnadirEnApp,
    ElementoAlexa,
    MarcarEnAlexa,
    MarcarEnApp,
    Memoria,
    QuitarDeAlexa,
    QuitarDeApp,
    decidir,
    fallo,
)


@dataclass(frozen=True)
class App:
    id: str
    nombre: str
    cogido: bool = False


class Mundo:
    """Los dos lados y la memoria. `paso()` decide y aplica las acciones.

    Con `alexa_retrasada=True` lo que se manda a Alexa no se ve hasta llamar a `alexa_al_dia()`,
    como pasa de verdad (Home Assistant la consulta cada poco).
    """

    def __init__(self, app=(), alexa=()):
        self.app = {a.id: a for a in app}
        self.alexa = {x.uid: x for x in alexa}
        self.memoria = Memoria()
        self.ahora = 1000.0
        self.alexa_retrasada = False
        self._alexa_pendiente = []
        self.fallar_alexa = None  # función que dice si esta acción en Alexa falla (pruebas de fallos)
        self._ids = (f"nuevo{i}" for i in itertools.count(1))
        self._uids = (f"uid{i}" for i in itertools.count(1))

    def paso(self, avanzar=1.0):
        self.ahora += avanzar
        acciones, self.memoria = decidir(
            self.app.values(), self.alexa.values(), self.memoria, self.ahora, lambda: next(self._ids)
        )
        for a in acciones:
            self._aplicar(a)
        return acciones

    def _fallo_si_no_esta(self, a, uid):
        """En Alexa, marcar algo que ya no existe da error: se avisa a la lógica con fallo()."""
        if uid not in self.alexa:
            fallo(self.memoria, a)
            return True
        return False

    def alexa_al_dia(self):
        for cambio in self._alexa_pendiente:
            cambio()
        self._alexa_pendiente.clear()

    def _en_alexa(self, cambio):
        if self.alexa_retrasada:
            self._alexa_pendiente.append(cambio)
        else:
            cambio()

    def _aplicar(self, a):
        if isinstance(a, (AnadirEnAlexa, MarcarEnAlexa, QuitarDeAlexa)) and self.fallar_alexa and self.fallar_alexa():
            fallo(self.memoria, a)  # Home Assistant devolvió un error
            return
        if isinstance(a, AnadirEnApp):
            self.app[a.app_id] = App(a.app_id, a.nombre)
        elif isinstance(a, MarcarEnApp):
            self.app[a.app_id] = App(a.app_id, self.app[a.app_id].nombre, a.cogido)
        elif isinstance(a, QuitarDeApp):
            self.app.pop(a.app_id, None)
        elif isinstance(a, AnadirEnAlexa):
            uid = next(self._uids)
            # Alexa cambia las mayúsculas: solo la primera letra en mayúscula.
            nombre = a.nombre[:1].upper() + a.nombre[1:].lower()
            self._en_alexa(lambda: self.alexa.__setitem__(uid, ElementoAlexa(uid, nombre, False)))
        elif isinstance(a, MarcarEnAlexa):
            def marcar(a=a):
                if self._fallo_si_no_esta(a, a.alexa_uid):
                    return
                x = self.alexa[a.alexa_uid]
                self.alexa[a.alexa_uid] = ElementoAlexa(x.uid, x.nombre, a.completado)
            self._en_alexa(marcar)
        elif isinstance(a, QuitarDeAlexa):
            self._en_alexa(lambda a=a: self.alexa.pop(a.alexa_uid, None))

    # Lo que hace la gente en cada lado:
    def app_anade(self, ident, nombre):
        from el_palomar.normalizacion import clave

        # Como la app: si ya está pendiente, solo suma unidades (no crea otro elemento).
        if any(not a.cogido and clave(a.nombre) == clave(nombre) for a in self.app.values()):
            return
        self.app[ident] = App(ident, nombre)

    def app_marca(self, ident, cogido=True):
        self.app[ident] = App(ident, self.app[ident].nombre, cogido)

    def app_quita(self, ident):
        del self.app[ident]

    def voz(self, uid, nombre):
        self.alexa[uid] = ElementoAlexa(uid, nombre, False)

    def alexa_completa(self, uid, completado=True):
        x = self.alexa[uid]
        self.alexa[uid] = ElementoAlexa(uid, x.nombre, completado)

    def pendientes_app(self):
        return sorted(a.nombre for a in self.app.values() if not a.cogido)

    def pendientes_alexa(self):
        return sorted(x.nombre.lower() for x in self.alexa.values() if not x.completado)


def tipos(acciones):
    return [type(a).__name__ for a in acciones]


class PrimeraVez(unittest.TestCase):
    def test_junta_las_dos_listas_sin_tocar_lo_viejo(self):
        m = Mundo(
            app=[App("a1", "Almejas"), App("a2", "Leche", cogido=True)],
            alexa=[ElementoAlexa("x1", "pan", False), ElementoAlexa("x2", "Viejo", True)],
        )
        acciones = m.paso()
        self.assertEqual(sorted(tipos(acciones)), ["AnadirEnAlexa", "AnadirEnApp"])
        self.assertEqual(m.pendientes_app(), ["Almejas", "Pan"])  # «pan» entra capitalizado
        self.assertEqual(m.pendientes_alexa(), ["almejas", "pan"])
        self.assertEqual(m.paso(), [])  # y luego ya está estable
        self.assertEqual(m.paso(), [])

    def test_lo_que_ya_coincide_se_empareja_sin_duplicar(self):
        m = Mundo(app=[App("a1", "Prueba Palomar")], alexa=[ElementoAlexa("x1", "Prueba palomar", False)])
        self.assertEqual(m.paso(), [])
        self.assertEqual(m.memoria.parejas["a1"].alexa_uid, "x1")

    def test_coincide_aunque_cambien_plurales_y_acentos(self):
        m = Mundo(app=[App("a1", "Limones")], alexa=[ElementoAlexa("x1", "limón", False)])
        self.assertEqual(m.paso(), [])


class DeLaAppAAlexa(unittest.TestCase):
    def test_lo_mandado_se_empareja_al_aparecer_y_no_vuelve_a_la_app(self):
        m = Mundo()
        m.alexa_retrasada = True
        m.app_anade("a1", "Pasta de dientes")
        self.assertEqual(m.paso(), [AnadirEnAlexa("a1", "Pasta de dientes")])
        self.assertEqual(m.paso(), [])  # mientras no aparece, no se reenvía
        m.alexa_al_dia()
        self.assertEqual(m.paso(), [])
        self.assertIn("a1", m.memoria.parejas)
        self.assertEqual(m.pendientes_app(), ["Pasta de dientes"])

    def test_marcar_en_la_app_no_se_deshace_aunque_alexa_tarde(self):
        m = Mundo(app=[App("a1", "Huevos")], alexa=[ElementoAlexa("x1", "huevos", False)])
        m.paso()
        m.alexa_retrasada = True
        m.app_marca("a1")
        self.assertEqual(m.paso(), [MarcarEnAlexa("x1", True)])
        for _ in range(5):  # Alexa aún dice «sin completar»: no se toca la app
            self.assertEqual(m.paso(avanzar=10), [])
        self.assertTrue(m.app["a1"].cogido)
        m.alexa_al_dia()
        self.assertEqual(m.paso(), [])
        self.assertEqual(m.memoria.parejas["a1"].espera_alexa, 0.0)

    def test_quitar_en_la_app_lo_quita_de_alexa_y_no_vuelve(self):
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        m.alexa_retrasada = True
        m.app_quita("a1")
        self.assertEqual(m.paso(), [QuitarDeAlexa("x1", "a1")])
        self.assertEqual(m.paso(avanzar=10), [])  # sigue en Alexa un rato: no se reimporta
        m.alexa_al_dia()
        self.assertEqual(m.paso(avanzar=GRACIA_ALEXA), [])
        self.assertEqual(m.pendientes_app(), [])

    def test_limpiar_lo_cogido_lo_quita_de_alexa(self):
        m = Mundo(app=[App("a1", "Pan"), App("a2", "Sal")])
        m.paso()
        m.app_marca("a1")
        m.app_marca("a2")
        m.paso()
        m.app_quita("a1")
        m.app_quita("a2")
        self.assertEqual(sorted(tipos(m.paso())), ["QuitarDeAlexa", "QuitarDeAlexa"])
        self.assertEqual(m.alexa, {})

    def test_lo_cogido_sin_pareja_no_se_manda(self):
        m = Mundo(app=[App("a1", "Pan", cogido=True)])
        self.assertEqual(m.paso(), [])

    def test_si_se_quita_antes_de_aparecer_en_alexa_se_borra_al_aparecer(self):
        m = Mundo()
        m.alexa_retrasada = True
        m.app_anade("a1", "Sal")
        m.paso()
        m.app_quita("a1")
        self.assertEqual(m.paso(), [])
        m.alexa_al_dia()
        acciones = m.paso()
        self.assertEqual(tipos(acciones), ["QuitarDeAlexa"])
        m.alexa_al_dia()
        self.assertEqual(m.pendientes_app(), [])


class DeAlexaALaApp(unittest.TestCase):
    def test_por_voz_entra_en_la_app_y_se_empareja(self):
        m = Mundo()
        m.voz("x1", "leche")
        acciones = m.paso()
        self.assertEqual(acciones, [AnadirEnApp("nuevo1", "Leche", "x1")])
        self.assertEqual(m.paso(), [])

    def test_lo_nuevo_en_la_app_no_se_borra_si_el_listener_aun_no_lo_trae(self):
        m = Mundo()
        m.voz("x1", "leche")
        acciones, m.memoria = decidir([], m.alexa.values(), m.memoria, 1001.0, lambda: "nuevo1")
        self.assertEqual(tipos(acciones), ["AnadirEnApp"])
        # La app aún no lo tiene (Firestore no ha avisado): no se quita de Alexa.
        acciones, m.memoria = decidir([], m.alexa.values(), m.memoria, 1010.0, lambda: "otro")
        self.assertEqual(acciones, [])

    def test_completar_en_alexa_lo_marca_en_la_app(self):
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        m.alexa_completa("x1")
        self.assertEqual(m.paso(), [MarcarEnApp("a1", True)])
        self.assertTrue(m.app["a1"].cogido)
        m.alexa_completa("x1", False)
        self.assertEqual(m.paso(), [MarcarEnApp("a1", False)])

    def test_borrar_en_alexa_lo_quita_de_la_app(self):
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        del m.alexa["x1"]
        self.assertEqual(m.paso(), [QuitarDeApp("a1", "x1")])
        self.assertEqual(m.app, {})

    def test_con_la_lista_de_alexa_llena_no_se_deducen_borrados(self):
        viejos = [ElementoAlexa(f"v{i}", f"viejo {i}", True) for i in range(LIMITE_ALEXA - 1)]
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False), *viejos])
        m.paso()
        del m.alexa["x1"]
        m.alexa["v100"] = ElementoAlexa("v100", "otro viejo", True)  # sigue habiendo 100
        self.assertEqual(m.paso(), [])
        self.assertIn("a1", m.app)

    def test_dicho_dos_veces_no_se_duplica(self):
        m = Mundo(app=[App("a1", "Leche")], alexa=[ElementoAlexa("x1", "leche", False)])
        m.paso()
        m.voz("x2", "Leche")
        self.assertEqual(m.paso(), [QuitarDeAlexa("x2")])
        self.assertEqual(m.pendientes_app(), ["Leche"])

    def test_dos_iguales_nuevos_a_la_vez_entran_una_vez(self):
        m = Mundo()
        m.voz("x1", "pan")
        m.voz("x2", "Pan")
        self.assertEqual(sorted(tipos(m.paso())), ["AnadirEnApp", "QuitarDeAlexa"])
        self.assertEqual(m.pendientes_app(), ["Pan"])

    def test_volver_a_pedir_algo_ya_cogido_lo_apunta_otra_vez(self):
        m = Mundo(app=[App("a1", "Leche", cogido=True)], alexa=[ElementoAlexa("x1", "leche", True)])
        m.voz("x2", "leche")
        self.assertEqual(tipos(m.paso()), ["AnadirEnApp"])
        self.assertEqual(m.pendientes_app(), ["Leche"])

    def test_parecidos_no_se_confunden(self):
        m = Mundo()
        m.alexa_retrasada = True
        m.app_anade("a1", "Pasta")
        m.paso()
        m.voz("x9", "pasas")
        acciones = m.paso()
        self.assertEqual(acciones, [AnadirEnApp("nuevo1", "Pasas", "x9")])


class AlexaVaciaDeGolpe(unittest.TestCase):
    """Si la lista de Alexa llega vacía por un fallo, no se vacía la compra de la app."""

    def mundo_emparejado(self):
        m = Mundo(app=[App(f"a{i}", n) for i, n in enumerate(["Pan", "Sal", "Leche", "Huevos"])])
        m.paso()  # se mandan a Alexa
        m.paso()  # aparecen allí y se emparejan
        self.assertEqual(len(m.memoria.parejas), 4)
        return m

    def test_no_se_borra_nada_y_se_avisa(self):
        m = self.mundo_emparejado()
        guardada = dict(m.alexa)
        m.alexa.clear()
        self.assertEqual(m.paso(), [])
        self.assertIn("Han desaparecido de Alexa 4", m.memoria.aviso)
        self.assertEqual(len(m.app), 4)
        # Vuelve (era un fallo de lectura): todo sigue como estaba, sin aviso.
        m.alexa.update(guardada)
        self.assertEqual(m.paso(), [])
        self.assertIsNone(m.memoria.aviso)
        self.assertIsNone(m.memoria.desaparicion)

    def test_si_sigue_vacia_se_borra_pasado_el_tiempo(self):
        m = self.mundo_emparejado()
        m.alexa.clear()
        m.paso()
        self.assertEqual(m.paso(avanzar=ESPERA_DESAPARICION / 2), [])
        acciones = m.paso(avanzar=ESPERA_DESAPARICION)
        self.assertEqual(sorted(tipos(acciones)), ["QuitarDeApp"] * 4)
        self.assertEqual(m.app, {})

    def test_si_alexa_los_vuelve_a_crear_con_otro_id_se_reemparejan(self):
        m = self.mundo_emparejado()
        nombres = [x.nombre for x in m.alexa.values()]
        m.alexa.clear()
        m.paso()
        for i, n in enumerate(nombres):
            m.voz(f"nuevo-uid{i}", n)
        self.assertEqual(m.paso(), [])  # ni duplicados en la app ni borrados en Alexa
        self.assertEqual(sorted(p.alexa_uid for p in m.memoria.parejas.values()), [f"nuevo-uid{i}" for i in range(4)])
        m.alexa_completa("nuevo-uid0")
        self.assertEqual(tipos(m.paso()), ["MarcarEnApp"])

    def test_borrar_uno_o_dos_en_alexa_sigue_siendo_inmediato(self):
        m = self.mundo_emparejado()
        for uid in list(m.alexa)[:2]:
            del m.alexa[uid]
        self.assertEqual(sorted(tipos(m.paso())), ["QuitarDeApp", "QuitarDeApp"])


class Fallos(unittest.TestCase):
    def test_si_falla_marcar_en_alexa_se_reintenta(self):
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        m.app_marca("a1")
        acciones, memoria = decidir(m.app.values(), m.alexa.values(), m.memoria, 2000.0, lambda: "n")
        self.assertEqual(acciones, [MarcarEnAlexa("x1", True)])
        fallo(memoria, acciones[0])
        acciones, _ = decidir(m.app.values(), m.alexa.values(), memoria, 2001.0, lambda: "n")
        self.assertEqual(acciones, [MarcarEnAlexa("x1", True)])
        self.assertTrue(m.app["a1"].cogido)

    def test_si_falla_anadir_en_alexa_se_reintenta(self):
        m = Mundo(app=[App("a1", "Pan")])
        acciones, memoria = decidir(m.app.values(), [], m.memoria, 2000.0, lambda: "n")
        fallo(memoria, acciones[0])
        acciones, _ = decidir(m.app.values(), [], memoria, 2001.0, lambda: "n")
        self.assertEqual(acciones, [AnadirEnAlexa("a1", "Pan")])

    def test_si_falla_quitar_de_alexa_se_reintenta(self):
        m = Mundo(app=[App("a1", "Pan")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        m.app_quita("a1")
        acciones, memoria = decidir(m.app.values(), m.alexa.values(), m.memoria, 2000.0, lambda: "n")
        fallo(memoria, acciones[0])
        acciones, _ = decidir(m.app.values(), m.alexa.values(), memoria, 2001.0, lambda: "n")
        self.assertEqual(acciones, [QuitarDeAlexa("x1", "a1")])


class MemoriaGuardada(unittest.TestCase):
    def test_ida_y_vuelta(self):
        m = Mundo(app=[App("a1", "Pan"), App("a2", "Sal")], alexa=[ElementoAlexa("x1", "pan", False)])
        m.paso()
        copia = Memoria.desde_dict(m.memoria.a_dict())
        self.assertEqual(copia, m.memoria)
        self.assertEqual(Memoria.desde_dict(None), Memoria())

    def test_decidir_no_cambia_la_memoria_recibida(self):
        m = Mundo(app=[App("a1", "Pan")])
        antes = Memoria.desde_dict(m.memoria.a_dict())
        decidir(m.app.values(), [], m.memoria, 2000.0, lambda: "n")
        self.assertEqual(m.memoria, antes)


class Aleatoria(unittest.TestCase):
    """Historias al azar en los dos lados, con Alexa retrasada: al final deben coincidir y parar."""

    NOMBRES = ["Pan", "Leche", "Huevos", "Sal", "Pasta", "Pasas", "Limones", "Tomate"]

    def test_siempre_acaba_igual_en_los_dos_lados(self):
        import random

        from el_palomar.normalizacion import clave

        for semilla in range(300):
            azar = random.Random(semilla)
            m = Mundo()
            m.alexa_retrasada = True
            m.fallar_alexa = lambda azar=azar: azar.random() < 0.1  # 1 de cada 10 llamadas a Alexa falla
            ids = itertools.count(1)
            for _ in range(40):
                quien = azar.random()
                if quien < 0.2:
                    m.app_anade(f"a{next(ids)}", azar.choice(self.NOMBRES))
                elif quien < 0.35 and m.app:
                    ident = azar.choice(list(m.app))
                    m.app_marca(ident, not m.app[ident].cogido)
                elif quien < 0.45 and m.app:
                    m.app_quita(azar.choice(list(m.app)))
                elif quien < 0.6:
                    m.voz(f"v{next(ids)}", azar.choice(self.NOMBRES).lower())
                elif quien < 0.7 and m.alexa:
                    uid = azar.choice(list(m.alexa))
                    m.alexa_completa(uid, not m.alexa[uid].completado)
                elif quien < 0.75 and m.alexa:
                    del m.alexa[azar.choice(list(m.alexa))]
                if azar.random() < 0.4:
                    m.alexa_al_dia()
                m.paso(avanzar=azar.choice([1, 5, 30, 90]))
            # Ya nadie toca nada y Alexa deja de fallar: tras unas rondas, quieto y coincidiendo.
            m.fallar_alexa = None
            for _ in range(10):
                m.alexa_al_dia()
                m.paso(avanzar=GRACIA_ALEXA + 1)
            m.alexa_al_dia()
            with self.subTest(semilla=semilla):
                self.assertEqual(m.paso(avanzar=GRACIA_ALEXA + 1), [])
                pend_app = sorted(clave(n) for n in m.pendientes_app())
                pend_alexa = sorted(clave(n) for n in m.pendientes_alexa())
                # Mismos elementos y mismas repeticiones. Puede haber dos iguales si alguien desmarca
                # algo cogido habiendo ya otro pendiente (la app lo permite): queda igual en los dos lados.
                self.assertEqual(pend_app, pend_alexa)


if __name__ == "__main__":
    unittest.main()
