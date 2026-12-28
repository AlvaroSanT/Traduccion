#!/usr/bin/env bash
# Escribe la tabla de antes y después de las capturas que cambia la rama, para pegarla en la PR.
# Se lanza desde la raíz del repo, con el commit ya subido: las imágenes se enlazan por commit.
set -euo pipefail

carpeta=app/src/test/screenshots
repo="$(git remote get-url origin | sed -E 's#^.*github\.com[:/]##; s#\.git$##')"
despues="$(git rev-parse HEAD)"
antes="$(git merge-base "${1:-origin/develop}" HEAD)"

imagen() { # commit, ruta
  if git cat-file -e "$1:$2" 2>/dev/null; then
    printf '<img src="https://raw.githubusercontent.com/%s/%s/%s" width="240">' "$repo" "$1" "$2"
  else
    printf 'No existe'
  fi
}

cambiadas="$(git -c core.quotePath=false diff --name-only --no-renames "$antes" "$despues" -- "$carpeta")"
if [[ -z "$cambiadas" ]]; then
  echo "Ninguna"
  exit 0
fi

printf '| Captura | Antes | Después |\n|---|---|---|\n'
while IFS= read -r ruta; do
  # paquete.FicheroKt.Funcion.Variante.png: basta con la función y la variante.
  nombre="$(basename "$ruta" .png | sed -E 's/^.*Kt\.//')"
  printf '| `%s` | %s | %s |\n' "$nombre" "$(imagen "$antes" "$ruta")" "$(imagen "$despues" "$ruta")"
done <<<"$cambiadas"
