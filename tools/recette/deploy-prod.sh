#!/usr/bin/env bash
# Déploiement prod. NE SE LANCE QUE SUR « GO » EXPLICITE de Clem. Usage (VPS, root, via ssh-gateway runAsUser root) :
#   deploy-prod.sh <jar> --go [--sans-recette]
# Garde-fous : refuse sans tampon « recette OK » (même sha256 de jar, < 24 h), SAUF avec --sans-recette (changement
# sans modification de DB : refusé si le jar contient une migration Flyway plus récente que la prod) ; backup de la base avant tout ;
# retour automatique au jar précédent si la bascule, le démarrage ou un contrôle échoue. Procédure : docs/operations/recette.md
set -uo pipefail
HERE=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
. "$HERE/lib.sh"

JAR=${1:-}; GO=${2:-}; SANS_RECETTE=0; [ "${3:-}" = "--sans-recette" ] && SANS_RECETTE=1
[ -f "$JAR" ] && [ "$GO" = "--go" ] || { echo "usage: $0 <jar> --go (go explicite requis)" >&2; exit 2; }
[ "$(id -u)" -eq 0 ] || { echo "À lancer en root (systemctl)." >&2; exit 2; }
JAR=$(readlink -f "$JAR"); JAR_SHA=$(sha "$JAR")
STAMP=$(ts); mkdir -p "$REPORT_DIR" "$BACKUP_DIR"
REPORT="$REPORT_DIR/deploy-$STAMP.md"; JOURNAL="$REPORT_DIR/deploy-$STAMP.journal"
OKFILE="$REPORT_DIR/recette-ok-$JAR_SHA.stamp"
LINK="$PROD_DIR/tradeio.jar"
PREV_TARGET=""

finish() {
  local verdict="OK"; [ "$KO" -gt 0 ] && verdict="KO"
  { echo "# Déploiement prod $STAMP — **$verdict**"; echo
    echo "- jar : \`$(basename "$JAR")\` (sha256 \`${JAR_SHA:0:16}\`)"; echo "- KO : $KO · WARN : $WARN"
    printf '%s\n' "${REPORT_LINES[@]}"; } > "$REPORT"
  ln -sfn "$REPORT" "$REPORT_DIR/latest-deploy.md"
  chown -R oklm:oklm "$REPORT_DIR" "$BACKUP_DIR" 2>/dev/null
  log "Verdict $verdict — rapport : $REPORT"
  [ "$verdict" = "OK" ] && exit 0 || exit 1
}

# links_to <jar> : le lien désigne bien ce jar.
links_to() { [ "$(readlink -f "$LINK")" = "$1" ]; }

# runs_jar <jar> : un processus du service a ce jar ouvert. /login seul ne dit pas quelle version répond.
runs_jar() {
  local pid cg
  cg=$(systemctl show -p ControlGroup --value "$SERVICE" 2>/dev/null)
  for pid in $(systemctl show -p MainPID --value "$SERVICE" 2>/dev/null) $(cat "${CGROUP_ROOT:-/sys/fs/cgroup}$cg/cgroup.procs" 2>/dev/null); do
    [ "$pid" -gt 0 ] && find "/proc/$pid/fd" -lname "$1" 2>/dev/null | grep -q . && return 0
  done
  return 1
}

rollback() {
  [ -n "$PREV_TARGET" ] || { check ko "retour arrière impossible" "lien précédent inconnu"; return; }
  log "Retour arrière vers $PREV_TARGET"
  systemctl stop "$SERVICE" || check ko "retour arrière : systemctl stop"
  ln -sfn "$PREV_TARGET" "$LINK" && links_to "$PREV_TARGET" || check ko "retour arrière : bascule du lien" "intervention manuelle"
  systemctl start "$SERVICE"
  sleep 20
  if ! runs_jar "$PREV_TARGET"; then check ko "retour arrière : l'ancien jar n'est pas celui qui tourne" "intervention manuelle"
  elif [ "$(http_code "http://127.0.0.1:$PROD_PORT/login")" != "200" ]; then check ko "retour arrière : l'ancien jar ne répond pas non plus" "intervention manuelle"
  else check warn "retour arrière effectué, ancien jar en service" "$PREV_TARGET (restaurer le dump seulement si une migration a modifié des données)"; fi
}

section "1. Garde-fous"
if [ "$SANS_RECETTE" -eq 1 ]; then
  check warn "déploiement SANS recette (aucune modification de DB déclarée)" "garde-fou : aucune migration Flyway nouvelle dans le jar"
elif [ -f "$OKFILE" ]; then
  AGE=$(( $(date +%s) - $(cat "$OKFILE") ))
  [ "$AGE" -lt 86400 ] && check ok "recette OK pour ce jar" "il y a $((AGE/60)) min" || { check ko "tampon de recette trop ancien (> 24 h)" "relancer la recette"; finish; }
else check ko "aucune recette OK pour ce jar (sha256 ${JAR_SHA:0:16})" "lancer tools/recette/recette.sh d'abord"; finish; fi
[ -f "$PROD_PROPS" ] && check ok "application-prod.properties présent" || { check ko "application-prod.properties introuvable"; finish; }
db_load "$PROD_PROPS" PDB "jdbc:mysql://localhost:3306/tradeio5" || { check ko "properties prod illisibles"; finish; }
if [ "$SANS_RECETTE" -eq 1 ]; then
  JAR_MIG=$(unzip -Z1 "$JAR" 2>/dev/null | sed -nE 's#.*db/migration/V([0-9]+)__.*#\1#p' | sort -n | tail -1)
  PROD_MIG=$(mysql_as PDB -N "$PDB_NAME" -e "SELECT IFNULL(MAX(CAST(version AS UNSIGNED)),0) FROM flyway_schema_history WHERE success=1" 2>/dev/null || echo "?")
  if [ -z "$JAR_MIG" ] || [ "$PROD_MIG" = "?" ]; then check ko "--sans-recette : versions Flyway illisibles" "jar=${JAR_MIG:-?} prod=$PROD_MIG"; finish
  elif [ "$JAR_MIG" -gt "$PROD_MIG" ]; then check ko "--sans-recette refusé : migration V$JAR_MIG > prod V$PROD_MIG" "modification de DB => recette obligatoire"; finish
  else check ok "aucune migration nouvelle" "jar V$JAR_MIG, prod V$PROD_MIG"; fi
fi
# le jar doit correspondre à un commit : le libellé affiché en prod identifie alors exactement le code
GIT_PROPS=$(unzip -p "$JAR" '*git.properties' 2>/dev/null | tr -d '\r')
if grep -qx 'git.dirty=false' <<<"$GIT_PROPS"; then check ok "jar construit sur un code commité" "$(sed -n 's/^git.commit.id.abbrev=//p' <<<"$GIT_PROPS")"
else check ko "jar construit sur du code non commité (ou sans git.properties)" "commit puis reconstruire le jar"; finish; fi
PREV_TARGET=$(readlink -f "$LINK" 2>/dev/null || true)
[ -n "$PREV_TARGET" ] && check ok "jar actuel" "$PREV_TARGET" || check warn "lien $LINK absent : pas de retour arrière automatique"

section "2. Sauvegardes"
DUMP="$BACKUP_DIR/prod-avant-deploy-$STAMP.sql.gz"
if mysqldump_as PDB --single-transaction --routines --triggers --events "$PDB_NAME" 2>"$REPORT_DIR/dump-prod.err" | gzip > "$DUMP" \
   && [ "${PIPESTATUS[0]}" -eq 0 ] && [ -s "$DUMP" ]; then check ok "dump prod" "$(du -h "$DUMP" | cut -f1) → $DUMP"
else check ko "dump prod" "$(head -c 300 "$REPORT_DIR/dump-prod.err")"; finish; fi
cp -p "$PROD_PROPS" "$BACKUP_DIR/application-prod.properties.$STAMP" && check ok "properties prod sauvegardées"

section "3. Bascule"
# nom horodaté : ne jamais écraser le jar en service (sinon retour arrière impossible)
NEWJAR="$PROD_DIR/TradeIO5-$STAMP.jar"
cp -p "$JAR" "$NEWJAR"
cmp -s "$JAR" "$NEWJAR" && check ok "jar copié" "$NEWJAR" || { check ko "copie du jar"; finish; }
SINCE=$(date '+%Y-%m-%d %H:%M:%S')
systemctl stop "$SERVICE" && check ok "systemctl stop $SERVICE" || { check ko "systemctl stop"; finish; }
ln -sfn "$NEWJAR" "$LINK" && links_to "$NEWJAR" && check ok "bascule du lien" || check ko "bascule du lien" "$LINK ne désigne pas $NEWJAR"
systemctl start "$SERVICE"

STARTED=0
for _ in $(seq 1 90); do
  journalctl -u "$SERVICE" --since "$SINCE" --no-pager 2>/dev/null | grep -q 'Started TradeIO5' && { STARTED=1; break; }
  systemctl is-active --quiet "$SERVICE" || break
  sleep 2
done
journalctl -u "$SERVICE" --since "$SINCE" --no-pager > "$JOURNAL" 2>&1
if [ "$STARTED" -eq 1 ]; then check ok "démarrage" "Started TradeIO5"; else check ko "démarrage" "pas de 'Started TradeIO5'"; fi

section "4. Vérifications"
grep -E 'Flyway|Migrating schema|Successfully applied|Current version|up to date' "$JOURNAL" | cut -c1-250 > "$REPORT_DIR/deploy-flyway.log"
block "Flyway :" "$REPORT_DIR/deploy-flyway.log" 20
runs_jar "$NEWJAR" && check ok "version en service" "$(basename "$NEWJAR")" || check ko "version en service" "$(basename "$NEWJAR") n'est pas le jar qui tourne"
FAILED=$(mysql_as PDB -N "$PDB_NAME" -e "SELECT COUNT(*) FROM flyway_schema_history WHERE success=0" 2>/dev/null || echo "?")
[ "$FAILED" = "0" ] && check ok "aucune migration en échec" || check ko "migration en échec" "$FAILED"
[ "$(http_code "http://127.0.0.1:$PROD_PORT/login")" = "200" ] && check ok "GET /login sur $PROD_PORT" "HTTP 200" || check ko "GET /login sur $PROD_PORT"
# ERROR : hors 401 de polling déjà connus ; la recette a validé le reste.
grep -E ' ERROR ' "$JOURNAL" | grep -vE '401' | cut -c1-300 > "$REPORT_DIR/deploy-errors.log" || true
[ -s "$REPORT_DIR/deploy-errors.log" ] && check ko "ERROR au démarrage" "$(wc -l < "$REPORT_DIR/deploy-errors.log") ligne(s)" || check ok "aucune ERROR hors 401 de polling"
block "ERROR :" "$REPORT_DIR/deploy-errors.log" 20

[ "$KO" -gt 0 ] && { section "5. Retour arrière automatique"; rollback; }
finish
