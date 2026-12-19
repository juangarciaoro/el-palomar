"""Acceso a Firestore de El Palomar.

No depende de Home Assistant, así que se puede probar suelto. Todo lo de aquí es
bloqueante (red, gRPC): Home Assistant lo llama desde su executor, nunca desde el
bucle de eventos. La librería de Firestore se importa dentro de las funciones
para que cargar la integración no bloquee el arranque.

Las escrituras imitan a la app (android/.../data/CompraRepository.kt) para que lo que
entra por Alexa quede igual que lo apuntado a mano.
"""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
import json
import logging
import secrets
import string
from typing import Any

from .normalizacion import clave, normalizar, slug

_LOGGER = logging.getLogger(__name__)

# Campos que debe tener la clave JSON de una cuenta de servicio de Google.
_CAMPOS_CLAVE = ("project_id", "private_key", "client_email")

SECCION_POR_DEFECTO = "varios"  # existe en todos los hogares (HogarRepository.SECCIONES_POR_DEFECTO)
ANADIDO_POR_ALEXA = "alexa"  # valor de `anadidoPor` para lo que llega de Alexa (la app no lo enseña)


@dataclass(frozen=True)
class ItemCompra:
    """Un elemento de hogares/{h}/lista, como lo guarda la app."""

    id: str
    nombre: str
    cogido: bool
    seccion_id: str
    unidades: int


@dataclass(frozen=True)
class Producto:
    """Un producto de hogares/{h}/catalogo."""

    id: str
    nombre: str
    seccion_id: str


# ─── conexión ───


def leer_clave(texto: str) -> dict[str, Any]:
    """Convierte el JSON pegado en un dict. Lanza ValueError si no es una clave de cuenta de servicio."""
    try:
        info = json.loads(texto)
    except json.JSONDecodeError as err:
        raise ValueError("no es JSON") from err
    if not isinstance(info, dict) or info.get("type") != "service_account":
        raise ValueError("no es una cuenta de servicio")
    if any(not info.get(campo) for campo in _CAMPOS_CLAVE):
        raise ValueError("faltan campos")
    return info


def crear_cliente(info: dict[str, Any]) -> Any:
    """Cliente de Firestore autenticado con la cuenta de servicio (no pasa por las reglas)."""
    from google.cloud import firestore  # noqa: PLC0415
    from google.oauth2 import service_account  # noqa: PLC0415

    credenciales = service_account.Credentials.from_service_account_info(info)
    return firestore.Client(project=info["project_id"], credentials=credenciales)


def cerrar(cliente: Any) -> None:
    """Cierra el cliente (las versiones antiguas de la librería no tienen close)."""
    cerrar_cliente = getattr(cliente, "close", None)
    if cerrar_cliente is not None:
        cerrar_cliente()


def listar_hogares(info: dict[str, Any]) -> dict[str, str]:
    """Prueba la clave y devuelve {id del hogar: nombre}. Lo usa la configuración."""
    cliente = crear_cliente(info)
    try:
        return {
            doc.id: (doc.to_dict() or {}).get("nombre") or doc.id
            for doc in cliente.collection("hogares").stream()
        }
    finally:
        cerrar(cliente)


def nuevo_id() -> str:
    """Id de documento al estilo de Firestore (20 letras y números al azar)."""
    letras = string.ascii_letters + string.digits
    return "".join(secrets.choice(letras) for _ in range(20))


# ─── lectura en tiempo real ───


def a_item(doc: Any) -> ItemCompra:
    """Documento de la lista → ItemCompra, con los mismos valores por defecto que la app."""
    datos = doc.to_dict() or {}
    return ItemCompra(
        id=doc.id,
        nombre=str(datos.get("nombre") or ""),
        cogido=bool(datos.get("cogido", False)),
        seccion_id=str(datos.get("seccionId") or SECCION_POR_DEFECTO),
        unidades=int(datos.get("unidades") or 1),
    )


def a_producto(doc: Any) -> Producto:
    datos = doc.to_dict() or {}
    return Producto(
        id=doc.id,
        nombre=str(datos.get("nombre") or ""),
        seccion_id=str(datos.get("seccionId") or SECCION_POR_DEFECTO),
    )


def escuchar_lista(
    cliente: Any, hogar_id: str, al_cambiar: Callable[[list[ItemCompra]], None]
) -> Any:
    """Escucha la compra del hogar: `al_cambiar` recibe la lista entera, ordenada como en la app."""
    return _escuchar(cliente, hogar_id, "lista", a_item, al_cambiar)


def escuchar_catalogo(
    cliente: Any, hogar_id: str, al_cambiar: Callable[[list[Producto]], None]
) -> Any:
    """Escucha el catálogo del hogar (para saber la sección de lo que llega de Alexa)."""
    return _escuchar(cliente, hogar_id, "catalogo", a_producto, al_cambiar)


def _escuchar(cliente: Any, hogar_id: str, coleccion: str, convertir: Callable, al_cambiar: Callable) -> Any:
    """Firestore llama a `al_cambiar` desde su propio hilo, la primera vez y cada vez que algo
    cambia. Solo cuentan como lecturas los documentos que cambian. Devuelve la vigilancia,
    que se para con `.unsubscribe()`."""
    ref = cliente.collection("hogares").document(hogar_id).collection(coleccion)

    def al_recibir(docs: list[Any], _cambios: Any, _hora: Any) -> None:
        try:
            ordenados = sorted(docs, key=_orden_creado)
            al_cambiar([convertir(doc) for doc in ordenados])
        except Exception:  # Si algo falla aquí, que se vea en el log y no mate la vigilancia.
            _LOGGER.exception("Error al procesar %s recibido de Firestore", coleccion)

    return ref.on_snapshot(al_recibir)


def _orden_creado(doc: Any) -> tuple[bool, Any]:
    """Clave de orden: por campo `creado`; los que no lo tienen, al final."""
    creado = (doc.to_dict() or {}).get("creado")
    return (creado is None, creado.timestamp() if creado is not None else 0)


# ─── escritura ───


def buscar_producto(catalogo: list[Producto], nombre: str) -> Producto | None:
    """Producto del catálogo con el mismo nombre (por clave, como la app)."""
    k = clave(nombre)
    return next((p for p in catalogo if clave(p.nombre) == k), None)


def anadir(
    cliente: Any,
    hogar_id: str,
    app_id: str,
    nombre: str,
    catalogo: list[Producto],
    anadido_por: str = ANADIDO_POR_ALEXA,
) -> None:
    """Añade a la lista con el id dado, como CompraRepository.anadir de la app.

    Usa el producto del catálogo si ya existe (con su nombre y su sección) o lo da de alta en
    «Varios», y le suma un uso para «lo de siempre». Siempre 1 unidad: Alexa no lleva cantidades.
    """
    from google.cloud import firestore  # noqa: PLC0415

    hogar = cliente.collection("hogares").document(hogar_id)
    lote = cliente.batch()
    producto = buscar_producto(catalogo, nombre)
    if producto is None:
        producto = Producto(slug(nombre), nombre, SECCION_POR_DEFECTO)
        lote.set(
            hogar.collection("catalogo").document(producto.id),
            {
                "nombre": producto.nombre,
                "nombreNorm": normalizar(producto.nombre),
                "seccionId": producto.seccion_id,
                "creado": firestore.SERVER_TIMESTAMP,
            },
            merge=True,
        )
    lote.set(
        hogar.collection("catalogo").document(producto.id),
        {"usos": firestore.Increment(1)},
        merge=True,
    )
    lote.set(
        hogar.collection("lista").document(app_id),
        {
            "nombre": producto.nombre,
            "productoId": producto.id,
            "seccionId": producto.seccion_id,
            "unidades": 1,
            "cogido": False,
            "anadidoPor": anadido_por,
            "creado": firestore.SERVER_TIMESTAMP,
        },
    )
    lote.commit()


def marcar(cliente: Any, hogar_id: str, app_id: str, cogido: bool) -> None:
    """Marca o desmarca como cogido. Falla si el elemento ya no existe."""
    _lista(cliente, hogar_id).document(app_id).update({"cogido": cogido})


def quitar(cliente: Any, hogar_id: str, app_id: str) -> None:
    """Quita de la lista (no falla si ya no estaba)."""
    _lista(cliente, hogar_id).document(app_id).delete()


def _lista(cliente: Any, hogar_id: str) -> Any:
    return cliente.collection("hogares").document(hogar_id).collection("lista")
