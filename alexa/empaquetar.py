"""Crea alexa/build/skill.zip, listo para subir a la Lambda (Python 3.13, x86_64).

Uso, desde la raíz del repo: python alexa/empaquetar.py
Funciona también en Windows: pip descarga las librerías compiladas para Linux.
Los módulos compartidos con Home Assistant se copian aquí, al empaquetar: en git solo hay uno de cada.
"""

import pathlib
import shutil
import subprocess
import sys

ALEXA = pathlib.Path(__file__).resolve().parent
INTEGRACION = ALEXA.parent / "custom_components" / "el_palomar"
COMPARTIDOS = ("bebe.py", "normalizacion.py", "palomar.py")  # no dependen de Home Assistant
PAQUETE = ALEXA / "build" / "paquete"


def main() -> None:
    shutil.rmtree(ALEXA / "build", ignore_errors=True)
    PAQUETE.mkdir(parents=True)
    subprocess.run(
        [
            sys.executable, "-m", "pip", "install", "--quiet",
            "--requirement", str(ALEXA / "lambda" / "requirements.txt"),
            "--target", str(PAQUETE),
            "--python-version", "3.13", "--implementation", "cp", "--only-binary=:all:",
            "--platform", "manylinux_2_28_x86_64",
            "--platform", "manylinux_2_17_x86_64",
            "--platform", "manylinux2014_x86_64",
        ],
        check=True,
    )  # fmt: skip
    for modulo in (ALEXA / "lambda").glob("*.py"):
        shutil.copy(modulo, PAQUETE)
    # Paquete con __init__ vacío: el de la integración carga Home Assistant.
    (PAQUETE / "el_palomar").mkdir()
    (PAQUETE / "el_palomar" / "__init__.py").touch()
    for nombre in COMPARTIDOS:
        shutil.copy(INTEGRACION / nombre, PAQUETE / "el_palomar")
    archivo = shutil.make_archive(str(ALEXA / "build" / "skill"), "zip", PAQUETE)
    print(f"{archivo} ({pathlib.Path(archivo).stat().st_size / 1e6:.1f} MB)")


if __name__ == "__main__":
    main()
