#!/bin/bash
# TradeIO tunnel client (macOS / Linux)
# 1er lancement : genere une cle et l'affiche (a envoyer a l'admin). Ensuite : ouvre le tunnel + le navigateur.
# Options : --no-browser
set -u
DIR="$(cd "$(dirname "$0")" && pwd)"
CONF="${TRADEIO_CONF:-$DIR/tradeio.conf}"
STATE="${TRADEIO_STATE:-$HOME/.tradeio}"
NO_BROWSER=0; [[ "${1:-}" == "--no-browser" ]] && NO_BROWSER=1

# Lance par une icone (TRADEIO_PAUSE=1) : garder le terminal ouvert pour lire le message.
pause() { [[ ${TRADEIO_PAUSE:-0} == 1 ]] && read -r -p "Appuie sur Entree pour fermer" _; return 0; }
die() { echo "ERREUR: $*" >&2; pause; exit 1; }
[[ -f $CONF ]] || die "config introuvable : $CONF (copie tradeio.conf.example en tradeio.conf)"

HOST=""; PORT=22; SSH_USER=""; LOCAL_PORT=18080; REMOTE="127.0.0.1:9003"; URL=""; HOSTKEY=""
while IFS='=' read -r k v; do
  [[ -z $k || $k == \#* ]] && continue
  v="${v%$'\r'}"
  case $k in HOST|PORT|SSH_USER|LOCAL_PORT|REMOTE|URL|HOSTKEY) printf -v "$k" '%s' "$v" ;; esac
done < "$CONF"
[[ -n $HOST && -n $SSH_USER && -n $HOSTKEY ]] || die "HOST, SSH_USER et HOSTKEY sont requis dans $CONF"
[[ $SSH_USER == *CHANGEME* ]] && die "SSH_USER non renseigne dans $CONF"
[[ -n $URL ]] || URL="http://127.0.0.1:$LOCAL_PORT/"
command -v ssh >/dev/null && command -v ssh-keygen >/dev/null || die "client OpenSSH introuvable"

mkdir -p "$STATE"; chmod 700 "$STATE"
KEY="$STATE/id_ed25519"; KH="$STATE/known_hosts"; ERR="$STATE/ssh.err"
if [[ $PORT == 22 ]]; then HP="$HOST"; else HP="[$HOST]:$PORT"; fi
printf '%s %s\n' "$HP" "$HOSTKEY" > "$KH"

copy_clip() {
  if command -v pbcopy >/dev/null; then printf '%s' "$1" | pbcopy && echo "(copiee dans le presse-papiers)"
  elif command -v wl-copy >/dev/null; then printf '%s' "$1" | wl-copy && echo "(copiee dans le presse-papiers)"
  elif command -v xclip >/dev/null; then printf '%s' "$1" | xclip -selection clipboard && echo "(copiee dans le presse-papiers)"
  fi
}
open_url() {
  if [[ "$(uname)" == "Darwin" ]]; then open "$URL"
  elif command -v xdg-open >/dev/null; then xdg-open "$URL" >/dev/null 2>&1
  else echo "Ouvre ce lien : $URL"; fi
}
port_open() { (exec 3<>"/dev/tcp/127.0.0.1/$LOCAL_PORT") 2>/dev/null; }

# --- 1er lancement : generation de la cle ---
if [[ ! -f $KEY ]]; then
  ssh-keygen -q -t ed25519 -N "" -C "$SSH_USER" -f "$KEY" || die "echec ssh-keygen"
  PUB="$(cat "$KEY.pub")"
  echo "Cle generee. Envoie cette ligne a l'administrateur :"; echo; echo "$PUB"; echo
  copy_clip "$PUB"
  echo "Quand il confirme que ton acces est cree, relance TradeIO (icone)."
  pause
  exit 0
fi

port_open && die "le port local $LOCAL_PORT est deja utilise (autre tunnel deja ouvert ?)"

SSH_PID=""
cleanup() { [[ -n $SSH_PID ]] && kill "$SSH_PID" 2>/dev/null; SSH_PID=""; }
trap 'cleanup; exit 0' INT TERM
trap cleanup EXIT

opened=0; established=0; fails=0; delay=2
while true; do
  ssh -N -T -L "127.0.0.1:$LOCAL_PORT:$REMOTE" \
    -o ExitOnForwardFailure=yes -o ServerAliveInterval=30 -o ServerAliveCountMax=3 \
    -o IdentitiesOnly=yes -o BatchMode=yes -o StrictHostKeyChecking=yes \
    -o UserKnownHostsFile="$KH" -o ConnectTimeout=10 \
    -i "$KEY" -p "$PORT" "$SSH_USER@$HOST" 2>"$ERR" &
  SSH_PID=$!
  ok=0
  for _ in $(seq 1 30); do
    kill -0 "$SSH_PID" 2>/dev/null || break
    if port_open; then ok=1; break; fi
    sleep 0.5
  done
  if [[ $ok == 1 ]]; then
    established=1; fails=0; delay=2
    echo "Tunnel actif -> $URL   (Ctrl+C pour quitter)"
    if [[ $opened == 0 && $NO_BROWSER == 0 ]]; then open_url; opened=1; fi
    wait "$SSH_PID"
    echo "Tunnel interrompu, reconnexion..."
  else
    cleanup
    echo "Connexion impossible :" >&2; cat "$ERR" >&2
    # Pas d'insistance si jamais connecte (evite de se faire bannir par fail2ban)
    [[ $established == 0 ]] && die "verifie : cle envoyee a l'admin ? compte actif ? reseau ?"
    fails=$((fails+1)); [[ $fails -ge 5 ]] && die "abandon apres 5 echecs"
  fi
  sleep "$delay"; delay=$((delay*2)); [[ $delay -gt 30 ]] && delay=30
done
