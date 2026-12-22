"""Pruebas de la skill de Alexa (alexa/lambda): peticiones como las de Alexa, con Firestore en memoria.

Necesitan las librerías de alexa/lambda/requirements.txt. Desde la raíz del repo:
python -m unittest discover -s scripts/pruebas-alexa
"""

from datetime import datetime, timedelta, timezone
import json
import logging
import pathlib
import sys
import unittest

RAIZ = pathlib.Path(__file__).resolve().parents[2]
sys.path[:0] = [str(RAIZ / "alexa" / "lambda"), str(RAIZ / "scripts" / "pruebas-ha")]

import _ruta  # noqa: E402, F401  (deja importar el_palomar sin Home Assistant)
from ask_sdk_core.exceptions import AskSdkException  # noqa: E402
from firestore_falso import FirestoreFalso  # noqa: E402
from skill import ACCIONES, FRANJAS, ZONA, Config, crear_manejador  # noqa: E402

HOGAR = "hogares/casa"
JUAN = "amzn1.ask.account.JUAN"
MODELO = RAIZ / "alexa" / "skill-package" / "interactionModels" / "custom" / "es-ES.json"


def nuevo_cliente():
    return FirestoreFalso()


class SkillTest(unittest.TestCase):
    def setUp(self):
        logging.disable(logging.CRITICAL)
        self.addCleanup(logging.disable, logging.NOTSET)
        self.cliente = nuevo_cliente()
        # Ahora de verdad: `sueno_en_curso` mira los 2 últimos días desde el reloj del sistema.
        self.ahora = datetime.now(ZONA).replace(second=0, microsecond=0)
        config = Config("skill-1", "casa", frozenset({JUAN}))
        self.manejar = crear_manejador(config, self.cliente, lambda: self.ahora)

    # ─── ayudas ───

    def pedir(self, tipo, intent=None, usuario=JUAN, skill="skill-1", **huecos):
        peticion = {"type": tipo, "requestId": "r", "timestamp": "2026-12-22T12:00:00Z", "locale": "es-ES"}
        if intent:
            slots = {n: {"name": n, "value": v, "confirmationStatus": "NONE"} for n, v in huecos.items()}
            peticion["intent"] = {"name": intent, "confirmationStatus": "NONE", "slots": slots}
        sistema = {"application": {"applicationId": skill}, "user": {"userId": usuario}}
        sesion = {"new": True, "sessionId": "s", **sistema}
        evento = {"version": "1.0", "session": sesion, "context": {"System": sistema}, "request": peticion}
        return self.manejar(evento, None)["response"]

    def decir(self, intent, **huecos):
        """Lo que dice Alexa a una orden suelta; comprueba que la sesión se cierra."""
        respuesta = self.pedir("IntentRequest", intent, **huecos)
        self.assertTrue(respuesta["shouldEndSession"])
        return respuesta["outputSpeech"]["ssml"].removeprefix("<speak>").removesuffix("</speak>")

    def pasan(self, **tiempo):
        self.ahora += timedelta(**tiempo)

    def hora(self, dt):
        return f"{'la' if dt.hour in (1, 13) else 'las'} {dt.hour}:{dt.minute:02d}"

    def poner(self, coleccion, ident, datos):
        lote = self.cliente.batch()
        lote.set(self.cliente.collection("hogares").document("casa").collection(coleccion).document(ident), datos)
        lote.commit()

    def leer(self, coleccion):
        docs = self.cliente.collection("hogares").document("casa").collection(coleccion).stream()
        return {d.id: d.to_dict() for d in docs}

    # ─── quién puede ───

    def test_desconocido_no_hace_nada(self):
        for intent in (*ACCIONES, *FRANJAS, "PreguntaToma"):
            self.assertEqual(self.decir(intent, usuario="otro"), "No te conozco.")
        self.assertEqual(self.pedir("LaunchRequest", usuario="otro")["outputSpeech"]["ssml"], "<speak>No te conozco.</speak>")
        self.assertEqual(self.leer("bebeTomas"), {})
        self.assertEqual(self.leer("alexa"), {})

    def test_otra_skill_se_rechaza(self):
        with self.assertRaises(AskSdkException):
            self.pedir("LaunchRequest", skill="otra")

    # ─── conversación ───

    def test_abrir_y_ayuda_dejan_la_sesion_abierta(self):
        abrir = self.pedir("LaunchRequest")
        self.assertIn("¿Qué quieres saber o apuntar?", abrir["outputSpeech"]["ssml"])
        self.assertFalse(abrir["shouldEndSession"])
        for intent in ("AMAZON.HelpIntent", "AMAZON.FallbackIntent"):
            ayuda = self.pedir("IntentRequest", intent)
            self.assertIn("Puedo decirte la cena", ayuda["outputSpeech"]["ssml"])
            self.assertFalse(ayuda["shouldEndSession"])

    def test_parar_y_fin_de_sesion(self):
        for intent in ("AMAZON.StopIntent", "AMAZON.CancelIntent"):
            respuesta = self.pedir("IntentRequest", intent)
            self.assertTrue(respuesta["shouldEndSession"])
            self.assertNotIn("outputSpeech", respuesta)
        self.assertNotIn("outputSpeech", self.pedir("SessionEndedRequest"))

    # ─── preguntas ───

    def test_menu(self):
        self.ahora = datetime(2026, 12, 22, 15, 0, tzinfo=ZONA)  # martes
        self.poner("menu", "2026-12-22", {"cena": {"tipo": "receta", "texto": "Macarrones & queso"}, "comida": None})
        self.poner("menu", "2026-12-23", {"cena": {"tipo": "sobras", "texto": "Puchero"}})
        self.poner("menu", "2026-12-24", {"cena": {"tipo": "fuera", "texto": ""}})
        self.poner("menu", "2026-12-31", {"comida": {"tipo": "texto", "texto": "Lentejas"}})
        self.assertEqual(self.decir("PreguntaCena"), "Hoy de cena hay macarrones &amp; queso.")
        self.assertEqual(self.decir("PreguntaCena", dia="2026-12-22TNI"), "Hoy de cena hay macarrones &amp; queso.")
        self.assertEqual(self.decir("PreguntaComida"), "Hoy la comida aún no está en el menú.")
        self.assertEqual(self.decir("PreguntaCena", dia="2026-12-23"), "Mañana de cena hay sobras de puchero.")
        self.assertEqual(self.decir("PreguntaCena", dia="2026-12-24"), "El jueves la cena es fuera de casa.")
        self.assertEqual(self.decir("PreguntaComida", dia="2026-12-31"), "El jueves 31 de diciembre de comida hay lentejas.")
        self.assertEqual(self.decir("PreguntaCena", dia="2026-12-21"), "Solo puedo decirte el menú de hoy en adelante.")
        self.assertIn("un día concreto", self.decir("PreguntaCena", dia="2026-W52"))
        self.pasan(hours=8)  # a las 23:00 ya se habla de la cena de mañana
        self.assertEqual(self.decir("PreguntaCena"), "Mañana de cena hay sobras de puchero.")

    def test_toma(self):
        self.assertEqual(self.decir("PreguntaToma"), "No hay ninguna toma apuntada en los últimos días.")
        # Firestore devuelve las horas en UTC; se dicen en la de Madrid.
        ultima = self.ahora - timedelta(hours=2)
        self.poner("bebeTomas", "a", {"hora": ultima.astimezone(timezone.utc)})
        self.assertEqual(self.decir("PreguntaToma"), f"La última toma fue a {self.hora(ultima)}, hace 2 horas.")

    # ─── acciones ───

    def test_toma_y_deshacer(self):
        hora = self.ahora
        self.assertEqual(self.decir("ApuntarToma"), "Toma apuntada.")
        # Solo los campos que admiten las reglas: si no, la app no podría corregirla después.
        self.assertEqual(list(self.leer("bebeTomas").values()), [{"hora": hora, "uid": "alexa", "quien": "Alexa", "ml": None}])
        self.pasan(minutes=2)
        self.assertEqual(self.decir("Deshacer"), f"He quitado la toma de {self.hora(hora)}.")
        self.assertEqual(self.leer("bebeTomas"), {})
        self.assertEqual(self.decir("Deshacer"), "No tengo nada reciente que deshacer.")

    def test_toma_dormido_despierta_y_se_deshace_entero(self):
        inicio = self.ahora - timedelta(hours=1)
        self.poner("bebeSueno", "s", {"inicio": inicio, "fin": None, "uid": "u", "quien": "Laura"})
        hora = self.ahora
        self.assertEqual(self.decir("ApuntarToma"), "Se ha despertado y toma apuntada.")
        self.assertEqual(self.leer("bebeSueno")["s"]["fin"], hora)
        self.assertEqual(
            self.decir("Deshacer"),
            f"He quitado la toma de {self.hora(hora)} y vuelve a estar dormido desde {self.hora(inicio)}.",
        )
        self.assertEqual(self.leer("bebeTomas"), {})
        self.assertIsNone(self.leer("bebeSueno")["s"]["fin"])

    def test_dormido_y_despierto(self):
        inicio = self.ahora
        self.assertEqual(self.decir("Despierto"), "Ya estaba despierto.")
        self.assertEqual(self.decir("Dormido"), "Se ha dormido.")
        self.pasan(minutes=10)
        self.assertEqual(self.decir("Dormido"), f"Ya estaba dormido desde {self.hora(inicio)}.")
        self.assertEqual(self.decir("Despierto"), "Se ha despertado.")
        self.assertEqual(
            list(self.leer("bebeSueno").values()),
            [{"inicio": inicio, "fin": self.ahora, "uid": "alexa", "quien": "Alexa"}],
        )
        # Lo que no apuntó nada tampoco cuenta para deshacer.
        self.assertEqual(self.decir("Deshacer"), f"Vuelve a estar dormido desde {self.hora(inicio)}.")
        self.assertEqual(self.decir("Deshacer"), f"He quitado el sueño que empezó a {self.hora(inicio)}.")
        self.assertEqual(self.leer("bebeSueno"), {})

    def test_deshacer_no_pisa_lo_cambiado_en_la_app(self):
        # La toma ya se borró en la app.
        self.decir("ApuntarToma")
        lote = self.cliente.batch()
        (ident,) = self.leer("bebeTomas")
        lote.delete(self.cliente.collection("hogares").document("casa").collection("bebeTomas").document(ident))
        lote.commit()
        self.assertEqual(self.decir("Deshacer"), "Esa toma ya no estaba.")
        # El sueño ya terminó en la app: no se pierde.
        inicio = self.ahora
        self.decir("Dormido")
        (ident,) = self.leer("bebeSueno")
        self.poner("bebeSueno", ident, {"inicio": inicio, "fin": inicio + timedelta(minutes=5)})
        self.assertIn("ya ha terminado, así que lo dejo como está", self.decir("Deshacer"))
        self.assertEqual(len(self.leer("bebeSueno")), 1)

    def test_deshacer_no_deja_dos_suenos_en_marcha(self):
        self.poner("bebeSueno", "s1", {"inicio": self.ahora - timedelta(hours=1), "fin": None})
        self.decir("Despierto")
        self.poner("bebeSueno", "s2", {"inicio": self.ahora, "fin": None})
        self.assertEqual(self.decir("Deshacer"), "Ya hay un sueño en marcha, así que lo dejo como está.")
        self.assertIsNotNone(self.leer("bebeSueno")["s1"]["fin"])

    def test_deshacer_caduca(self):
        self.decir("ApuntarToma")
        self.pasan(hours=13)
        self.assertEqual(self.decir("Deshacer"), "No tengo nada reciente que deshacer.")
        self.assertEqual(len(self.leer("bebeTomas")), 1)

    def test_sin_red(self):
        if not isinstance(self.cliente, FirestoreFalso):
            self.skipTest("solo con Firestore en memoria")
        self.cliente.sin_red = True
        self.assertIn("Mira en la app", self.decir("ApuntarToma"))
        self.assertEqual(self.leer("bebeTomas"), {})


class ModeloTest(unittest.TestCase):
    """El modelo de voz y el código deben hablar de las mismas intenciones."""

    def setUp(self):
        self.idioma = json.loads(MODELO.read_text(encoding="utf-8"))["interactionModel"]["languageModel"]

    def test_intenciones(self):
        propias = {i["name"] for i in self.idioma["intents"] if not i["name"].startswith("AMAZON.")}
        self.assertEqual(propias, {*ACCIONES, *FRANJAS, "PreguntaToma"})

    def test_frases_sin_repetir(self):
        frases = [f for i in self.idioma["intents"] for f in i["samples"]]
        self.assertEqual(sorted(frases), sorted(set(frases)))
        for frase in frases:
            self.assertRegex(frase, r"^[a-záéíóúñü{} ]+$")


if __name__ == "__main__":
    unittest.main()
