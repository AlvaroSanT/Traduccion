#!/usr/bin/env bash
# Lee por la entrada estándar los ficheros cambiados, uno por línea, y dice qué trabajos de la CI
# hay que ejecutar. Se lanza desde la raíz del repo.
set -euo pipefail

android=false
rules=false
worker=false

while IFS= read -r file; do
  case "$file" in
    firebase/*) rules=true ;;
    worker/*) worker=true ;;
    ?*) android=true ;;
  esac
done

# Sin package.json no hay nada que ejecutar: la carpeta todavía no existe o se ha borrado.
[[ -f firebase/package.json ]] || rules=false
[[ -f worker/package.json ]] || worker=false

printf 'android=%s\nrules=%s\nworker=%s\n' "$android" "$rules" "$worker"
