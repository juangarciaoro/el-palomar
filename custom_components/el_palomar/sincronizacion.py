"""Qué hay que hacer para que la compra de la app y la lista de Alexa digan lo mismo.

Lógica pura, sin Home Assistant ni Firestore: `decidir()` recibe lo que hay en cada lado y
la memoria de la última vez, y devuelve las acciones y la memoria nueva. Quien la llama
(__init__.py) ejecuta las acciones y guarda la memoria. Reglas en docs/PLAN-v2.2.md, punto 13.

Ideas clave:
- Cada elemento de la app se empareja con uno de Alexa (`Pareja`) y se recuerda el estado
  acordado (cogido o no). Comparando cada lado con ese estado se sabe quién ha cambiado,
  sin bucles.
- Alexa (y en menor medida Firestore) tarda en reflejar lo que le mandamos. Tras escribir en
  un lado, durante un rato (`GRACIA_*`) las diferencias de ese elemento en ese lado no se
  toman como un cambio del usuario; si no, se desharía lo que acaba de hacer.
- Alexa no devuelve el id al añadir: lo enviado se apunta en `enviados` y se empareja cuando
  aparece, comparando por nombre normalizado (Alexa cambia las mayúsculas).
- Solo va el nombre: las cantidades se quedan en la app.
"""

from __future__ import annotations

from collections.abc import Callable, Iterable
import copy
from dataclasses import asdict, dataclass, field
from typing import Any, Protocol

from .normalizacion import capitalizar, clave, limpiar

GRACIA_APP = 60.0  # s que se espera a ver reflejado en la app lo que escribimos en Firestore
GRACIA_ALEXA = 180.0  # s para Alexa (medido: menos de 1 min; se deja margen)
LIMITE_ALEXA = 100  # todo.get_items devuelve como mucho 100: con la lista llena no se deducen borrados
OLVIDAR_ENVIO = 600.0  # s tras los que se olvida un envío a Alexa de algo ya borrado de la app
# Si desaparecen de Alexa muchos emparejados a la vez (puede ser un fallo de lectura que la
# devuelve vacía), no se borran de la app hasta que sigan sin aparecer este tiempo.
ESPERA_DESAPARICION = 900.0
MINIMO_DESAPARICION = 3  # «muchos»: al menos 3 y más de la mitad de las parejas


# ─── lo que se lee de cada lado ───


class ElementoApp(Protocol):
    """Lo que hace falta de un elemento de la compra (palomar.ItemCompra lo cumple)."""

    id: str
    nombre: str
    cogido: bool


@dataclass(frozen=True)
class ElementoAlexa:
    """Un elemento de la lista de Alexa, como lo da todo.get_items."""

    uid: str
    nombre: str
    completado: bool


# ─── acciones ───


@dataclass(frozen=True)
class AnadirEnApp:
    app_id: str  # id elegido de antemano, para emparejarlo ya
    nombre: str
    alexa_uid: str


@dataclass(frozen=True)
class AnadirEnAlexa:
    app_id: str
    nombre: str


@dataclass(frozen=True)
class MarcarEnApp:
    app_id: str
    cogido: bool


@dataclass(frozen=True)
class MarcarEnAlexa:
    alexa_uid: str
    completado: bool


@dataclass(frozen=True)
class QuitarDeApp:
    app_id: str
    alexa_uid: str


@dataclass(frozen=True)
class QuitarDeAlexa:
    alexa_uid: str
    app_id: str | None = None  # None si no estaba emparejado (duplicado, envío de algo ya borrado)


Accion = AnadirEnApp | AnadirEnAlexa | MarcarEnApp | MarcarEnAlexa | QuitarDeApp | QuitarDeAlexa


# ─── memoria (se guarda en Home Assistant entre reinicios) ───


@dataclass
class Pareja:
    alexa_uid: str
    cogido: bool  # último estado acordado entre los dos lados
    espera_app: float = 0.0  # hasta cuándo no se hace caso a diferencias en la app
    espera_alexa: float = 0.0  # ídem en Alexa


@dataclass
class Enviado:
    """Algo de la app mandado a Alexa que aún no ha aparecido allí."""

    clave: str
    desde: float
    borrado: bool = False  # se quitó de la app antes de emparejarlo


@dataclass
class Memoria:
    parejas: dict[str, Pareja] = field(default_factory=dict)  # id de la app → pareja
    enviados: dict[str, Enviado] = field(default_factory=dict)  # id de la app → envío
    ignorar: dict[str, float] = field(default_factory=dict)  # "app:id" / "alexa:uid" → hasta cuándo
    desaparicion: float | None = None  # desde cuándo faltan de golpe muchos emparejados en Alexa
    aviso: str | None = None  # algo que conviene enseñar (lo enseña el interruptor)

    def a_dict(self) -> dict[str, Any]:
        return asdict(self)

    @staticmethod
    def desde_dict(datos: dict[str, Any] | None) -> Memoria:
        if not datos:
            return Memoria()
        return Memoria(
            parejas={k: Pareja(**v) for k, v in datos.get("parejas", {}).items()},
            enviados={k: Enviado(**v) for k, v in datos.get("enviados", {}).items()},
            ignorar=dict(datos.get("ignorar", {})),
            desaparicion=datos.get("desaparicion"),
            aviso=datos.get("aviso"),
        )


# ─── decisión ───


def decidir(
    app: Iterable[ElementoApp],
    alexa: Iterable[ElementoAlexa],
    memoria: Memoria,
    ahora: float,
    nuevo_id: Callable[[], str],
) -> tuple[list[Accion], Memoria]:
    """Devuelve las acciones para igualar los dos lados y la memoria tras hacerlas.

    `alexa` debe ser la lista completa (pendientes y completados). No llamar si la entidad
    de Alexa no está disponible: una lista vacía se tomaría como «lo han borrado todo».
    """
    m = copy.deepcopy(memoria)
    acciones: list[Accion] = []
    alexa = list(alexa)
    alexa_completa = len(alexa) < LIMITE_ALEXA  # si está llena, puede faltar algo sin estar borrado

    m.ignorar = {k: hasta for k, hasta in m.ignorar.items() if hasta > ahora}
    apps = {a.id: a for a in app if f"app:{a.id}" not in m.ignorar}
    alexas = {x.uid: x for x in alexa if f"alexa:{x.uid}" not in m.ignorar}

    def ignorar(lado: str, ident: str, segundos: float) -> None:
        """No hacer caso a ese elemento un rato (ya en esta misma ronda): acabamos de quitarlo."""
        m.ignorar[f"{lado}:{ident}"] = ahora + segundos
        (apps if lado == "app" else alexas).pop(ident, None)

    # 0. ¿Han desaparecido de Alexa muchos emparejados de golpe? Puede ser un fallo de lectura:
    #    entonces no se borra nada de la app hasta que pase ESPERA_DESAPARICION.
    faltan = [
        app_id
        for app_id, p in m.parejas.items()
        if app_id in apps and p.alexa_uid not in alexas and ahora >= p.espera_alexa
    ]
    m.aviso = None
    borrar_desaparecidos = True
    if len(faltan) >= MINIMO_DESAPARICION and len(faltan) * 2 > len(m.parejas):
        m.desaparicion = m.desaparicion or ahora
        if ahora - m.desaparicion < ESPERA_DESAPARICION:
            borrar_desaparecidos = False
            m.aviso = (
                f"Han desaparecido de Alexa {len(faltan)} elementos a la vez. No se quitan de la app "
                f"por si es un fallo al leer Alexa; si siguen sin aparecer, se quitarán a los "
                f"{int(ESPERA_DESAPARICION // 60)} minutos."
            )
    else:
        m.desaparicion = None

    # 1. Parejas conocidas: borrados y cambios de cogido.
    for app_id, p in list(m.parejas.items()):
        a = apps.get(app_id)
        x = alexas.get(p.alexa_uid)
        if a is None and x is None:
            del m.parejas[app_id]
        elif a is None:
            if ahora < p.espera_app:
                continue  # recién añadido a la app: aún no ha llegado
            acciones.append(QuitarDeAlexa(p.alexa_uid, app_id))
            ignorar("alexa", p.alexa_uid, GRACIA_ALEXA)
            del m.parejas[app_id]
        elif x is None:
            if ahora < p.espera_alexa or not alexa_completa or not borrar_desaparecidos:
                continue
            acciones.append(QuitarDeApp(app_id, p.alexa_uid))
            ignorar("app", app_id, GRACIA_APP)
            del m.parejas[app_id]
        else:
            _igualar_cogido(p, a, x, ahora, acciones, app_id)

    # 2. Lo mandado a Alexa que aparece ya allí.
    emparejados = {p.alexa_uid for p in m.parejas.values()}
    libres = [x for x in alexas.values() if x.uid not in emparejados and not x.completado]
    for app_id, e in list(m.enviados.items()):
        if app_id not in apps:
            e.borrado = True
        x = _buscar(libres, e.clave)
        if x is not None:
            libres.remove(x)
            del m.enviados[app_id]
            if e.borrado:
                acciones.append(QuitarDeAlexa(x.uid))
                ignorar("alexa", x.uid, GRACIA_ALEXA)
            else:
                p = m.parejas[app_id] = Pareja(x.uid, cogido=False)
                _igualar_cogido(p, apps[app_id], x, ahora, acciones, app_id)
        elif e.borrado and ahora - e.desde > OLVIDAR_ENVIO:
            del m.enviados[app_id]

    # 3. Lo pendiente en la app sin pareja: se empareja con lo que ya haya en Alexa o se manda.
    #    Lo ya cogido no se manda (está comprado; desaparecerá al limpiar).
    for a in apps.values():
        if a.cogido or a.id in m.parejas or a.id in m.enviados:
            continue
        k = clave(a.nombre)
        x = _buscar(libres, k)
        if x is not None:
            libres.remove(x)
            m.parejas[a.id] = Pareja(x.uid, cogido=False)
        else:
            acciones.append(AnadirEnAlexa(a.id, a.nombre))
            m.enviados[a.id] = Enviado(k, ahora)

    # 4. Lo pendiente en Alexa sin pareja: a la app. Si ya está pendiente en la app
    #    (lo han dicho dos veces), se quita de Alexa. Lo completado viejo de Alexa no se toca.
    #    Si su pareja en la app había perdido el elemento de Alexa (desaparecido, o Alexa lo
    #    ha vuelto a crear con otro id), se empareja con este en vez de tomarlo por duplicado.
    ya_pendiente = {clave(a.nombre) for a in apps.values() if not a.cogido}
    ya_pendiente |= {e.clave for e in m.enviados.values() if not e.borrado}
    huerfanos = {
        clave(apps[app_id].nombre): app_id
        for app_id, p in m.parejas.items()
        if app_id in apps and not apps[app_id].cogido and p.alexa_uid not in alexas
    }
    for x in libres:
        nombre = capitalizar(limpiar(x.nombre))
        k = clave(nombre)
        if not k:
            continue
        if k in huerfanos:
            p = m.parejas[huerfanos.pop(k)]
            p.alexa_uid, p.cogido, p.espera_app, p.espera_alexa = x.uid, False, 0.0, 0.0
            continue
        if k in ya_pendiente:
            acciones.append(QuitarDeAlexa(x.uid))
            ignorar("alexa", x.uid, GRACIA_ALEXA)
            continue
        nid = nuevo_id()
        acciones.append(AnadirEnApp(nid, nombre, x.uid))
        m.parejas[nid] = Pareja(x.uid, cogido=False, espera_app=ahora + GRACIA_APP)
        ya_pendiente.add(k)

    return acciones, m


def fallo(memoria: Memoria, accion: Accion) -> None:
    """Deja la memoria como si la acción no se hubiera decidido, para reintentarla luego.

    Se llama cuando ejecutar una acción lanza un error.
    """
    if isinstance(accion, AnadirEnAlexa):
        memoria.enviados.pop(accion.app_id, None)
    elif isinstance(accion, AnadirEnApp):
        memoria.parejas.pop(accion.app_id, None)
    elif isinstance(accion, MarcarEnAlexa):
        # Volver al estado anterior hace que la próxima vez se vea otra vez el cambio de la app.
        for p in memoria.parejas.values():
            if p.alexa_uid == accion.alexa_uid:
                p.cogido, p.espera_alexa = not accion.completado, 0.0
    elif isinstance(accion, MarcarEnApp):
        p = memoria.parejas.get(accion.app_id)
        if p is not None:
            p.cogido, p.espera_app = not accion.cogido, 0.0
    elif isinstance(accion, QuitarDeAlexa):
        memoria.ignorar.pop(f"alexa:{accion.alexa_uid}", None)
        if accion.app_id is not None:
            memoria.parejas[accion.app_id] = Pareja(accion.alexa_uid, cogido=False)
    elif isinstance(accion, QuitarDeApp):
        memoria.ignorar.pop(f"app:{accion.app_id}", None)
        memoria.parejas[accion.app_id] = Pareja(accion.alexa_uid, cogido=False)


# ─── privado ───


def _igualar_cogido(
    p: Pareja, a: ElementoApp, x: ElementoAlexa, ahora: float, acciones: list[Accion], app_id: str
) -> None:
    """Pasa al otro lado el cambio de cogido/completado de un lado."""
    cambia_app = a.cogido != p.cogido and ahora >= p.espera_app
    cambia_alexa = x.completado != p.cogido and ahora >= p.espera_alexa
    if cambia_app and cambia_alexa:
        p.cogido = a.cogido  # han cambiado los dos igual
    elif cambia_app:
        p.cogido = a.cogido
        if x.completado != p.cogido:
            acciones.append(MarcarEnAlexa(p.alexa_uid, p.cogido))
            p.espera_alexa = ahora + GRACIA_ALEXA
    elif cambia_alexa:
        p.cogido = x.completado
        if a.cogido != p.cogido:
            acciones.append(MarcarEnApp(app_id, p.cogido))
            p.espera_app = ahora + GRACIA_APP
    # Cuando un lado ya refleja lo acordado, deja de hacer falta esperarle.
    if a.cogido == p.cogido:
        p.espera_app = 0.0
    if x.completado == p.cogido:
        p.espera_alexa = 0.0


def _buscar(candidatos: list[ElementoAlexa], k: str) -> ElementoAlexa | None:
    """El elemento con esa clave. Solo exacta: una parecida podría tomar «pasas» por «pasta»
    y perder lo dicho por voz; es mejor un duplicado de vez en cuando."""
    return next((x for x in candidatos if clave(x.nombre) == k), None)
