#!/usr/bin/env sh
# Cree Backend/.env avec des secrets aleatoires. Ne remplace jamais un fichier existant.
set -eu
cd "$(dirname "$0")/../Backend"
[ -f .env ] && { echo "Backend/.env existe deja, rien n'est change."; exit 0; }
umask 077
while IFS= read -r line; do
  case "$line" in
    *=changer-moi) printf '%s=%s\n' "${line%%=*}" "$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')" ;;
    *) printf '%s\n' "$line" ;;
  esac
done < .env.example > .env
echo "Backend/.env cree."
