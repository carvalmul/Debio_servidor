#!/usr/bin/env bash

# Genera un informe con la estructura de carpetas y el contenido de los archivos.
# El informe se guarda en la misma carpeta donde está este script.

set -u

DIRECTORIO_SCRIPT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
INFORME="$DIRECTORIO_SCRIPT/estructura_y_contenido.txt"

{
    echo "ESTRUCTURA DE CARPETAS Y CONTENIDO DE ARCHIVOS"
    echo "Carpeta analizada: $DIRECTORIO_SCRIPT"
    echo "Fecha: $(date)"
    echo
    echo "========================================"
    echo "1. ESTRUCTURA DE CARPETAS"
    echo "========================================"

    # Muestra carpetas y archivos, incluidos los ocultos.
    # No sigue enlaces simbólicos y excluye el propio informe.
    find "$DIRECTORIO_SCRIPT" \
        -path "$INFORME" -prune -o \
        -printf '%y %P\n' |
    sort |
    while IFS= read -r entrada; do
        tipo="${entrada%% *}"
        ruta="${entrada#* }"

        if [[ "$tipo" == "d" ]]; then
            printf '[CARPETA] %s/\n' "$ruta"
        elif [[ "$tipo" == "f" ]]; then
            printf '[ARCHIVO] %s\n' "$ruta"
        elif [[ "$tipo" == "l" ]]; then
            printf '[ENLACE]  %s\n' "$ruta"
        fi
    done

    echo
    echo "========================================"
    echo "2. CONTENIDO DE LOS ARCHIVOS"
    echo "========================================"

    while IFS= read -r -d '' archivo; do
        echo
        echo "----------------------------------------"
        echo "ARCHIVO: ${archivo#"$DIRECTORIO_SCRIPT"/}"
        echo "----------------------------------------"

        if [[ ! -s "$archivo" ]]; then
            echo "[Archivo vacío]"
        elif [[ "$(file -b --mime-encoding "$archivo" 2>/dev/null)" == "binary" ]]; then
            echo "[No se muestra: parece ser un archivo binario]"
        else
            cat -- "$archivo"
            echo
        fi
    done < <(
        find "$DIRECTORIO_SCRIPT" -type f ! -path "$INFORME" -print0 |
        sort -z
    )

    echo
    echo "========================================"
    echo "FIN DEL INFORME"
    echo "========================================"
} > "$INFORME"

echo "Informe generado correctamente:"
echo "$INFORME"
