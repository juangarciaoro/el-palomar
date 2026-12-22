"""Firestore en memoria con lo justo para la skill: documentos, consultas «>=» y lotes."""

import copy
import itertools


class Doc:
    def __init__(self, ref, datos):
        self.id, self._datos = ref.id, copy.deepcopy(datos)
        self.exists = datos is not None

    def to_dict(self):
        return self._datos


class Referencia:
    def __init__(self, cliente, ruta):
        self._cliente, self.ruta, self.id = cliente, ruta, ruta.rsplit("/", 1)[-1]

    def collection(self, nombre):
        return Coleccion(self._cliente, f"{self.ruta}/{nombre}")

    def get(self):
        return Doc(self, self._cliente.docs.get(self.ruta))


class Coleccion:
    def __init__(self, cliente, ruta, filtro=None):
        self._cliente, self._ruta, self._filtro = cliente, ruta, filtro

    def document(self, ident=None):
        return Referencia(self._cliente, f"{self._ruta}/{ident or next(self._cliente.ids)}")

    def where(self, filter):
        assert filter.op_string == ">="
        return Coleccion(self._cliente, self._ruta, filter)

    def stream(self):
        for ruta, datos in list(self._cliente.docs.items()):
            if ruta.rsplit("/", 1)[0] == self._ruta and (
                self._filtro is None or datos[self._filtro.field_path] >= self._filtro.value
            ):
                yield Doc(Referencia(self._cliente, ruta), datos)


class Lote:
    def __init__(self, cliente):
        self._cliente, self._ordenes = cliente, []

    def set(self, ref, datos):
        self._ordenes.append(lambda docs: docs.__setitem__(ref.ruta, copy.deepcopy(datos)))

    def update(self, ref, datos):
        # Como Firestore: falla (y con él todo el lote) si el documento no existe.
        self._ordenes.append(lambda docs: docs.__setitem__(ref.ruta, {**docs[ref.ruta], **datos}))

    def delete(self, ref):
        self._ordenes.append(lambda docs: docs.pop(ref.ruta, None))

    def commit(self, timeout=None):
        if self._cliente.sin_red:
            raise ConnectionError("sin red")
        docs = dict(self._cliente.docs)
        for orden in self._ordenes:
            orden(docs)
        self._cliente.docs = docs
        self._cliente.escrituras += 1


class FirestoreFalso:
    def __init__(self):
        self.docs = {}
        self.ids = (f"id{n}" for n in itertools.count())
        self.sin_red = False
        self.escrituras = 0

    def collection(self, nombre):
        return Coleccion(self, nombre)

    def batch(self):
        return Lote(self)
