"""Acceso a Firestore de El Palomar.

No depende de Home Assistant, así que se puede probar suelto. Todo lo de aquí es
bloqueante (red, gRPC): Home Assistant lo llama desde su executor, nunca desde el
bucle de eventos. La librería de Firestore se importa dentro de las funciones
para que cargar la integración no bloquee el arranque.
"""

from __future__ import annotations

from collections.abc import Callable
from dataclasses import dataclass
import json
import logging
from typing import Any

_LOGGER = logging.getLogger(__name__)

# Campos que debe tener la clave JSON de una cuenta de servicio de Google.
_CAMPOS_CLAVE = ("project_id", "private_key", "client_email")


@dataclass(frozen=True)
class ItemCompra:
    """Un elemento de hogares/{h}/lista, como lo guarda la app (CompraRepository.kt)."""

    id: str
    nombre: str
    cogido: bool
    seccion_id: str
    unidades: int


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


def a_item(doc: Any) -> ItemCompra:
    """Documento de Firestore → ItemCompra, con los mismos valores por defecto que la app."""
    datos = doc.to_dict() or {}
    return ItemCompra(
        id=doc.id,
        nombre=str(datos.get("nombre") or ""),
        cogido=bool(datos.get("cogido", False)),
        seccion_id=str(datos.get("seccionId") or "varios"),
        unidades=int(datos.get("unidades") or 1),
    )


def escuchar_lista(
    cliente: Any, hogar_id: str, al_cambiar: Callable[[list[ItemCompra]], None]
) -> Any:
    """Empieza a escuchar la compra del hogar en tiempo real.

    Firestore llama a `al_cambiar` desde su propio hilo con la lista completa, ordenada
    como en la app (por fecha de alta), la primera vez y cada vez que algo cambia.
    Solo cuentan como lecturas los documentos que cambian. Devuelve la vigilancia, que
    se para con `.unsubscribe()`.
    """
    ref = cliente.collection("hogares").document(hogar_id).collection("lista")

    def al_recibir(docs: list[Any], _cambios: Any, _hora: Any) -> None:
        try:
            ordenados = sorted(docs, key=_orden_creado)
            al_cambiar([a_item(doc) for doc in ordenados])
        except Exception:  # Si algo falla aquí, que se vea en el log y no mate la vigilancia.
            _LOGGER.exception("Error al procesar la compra recibida de Firestore")

    return ref.on_snapshot(al_recibir)


def _orden_creado(doc: Any) -> tuple[bool, Any]:
    """Clave de orden: por campo `creado`; los que no lo tienen, al final."""
    creado = (doc.to_dict() or {}).get("creado")
    return (creado is None, creado.timestamp() if creado is not None else 0)
