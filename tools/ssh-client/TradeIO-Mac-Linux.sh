#!/bin/bash
# Installe TradeIO (raccourci avec icone) puis ouvre le tunnel.
DIR="$(cd "$(dirname "$0")" && pwd)"
[[ -f $DIR/app/install.sh ]] || { echo "Extrais d'abord tout le zip." >&2; exit 1; }
exec bash "$DIR/app/install.sh"
