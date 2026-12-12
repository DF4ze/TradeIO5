#!/bin/bash
# Copie TradeIO dans ~/.tradeio/app, cree un lanceur avec icone, puis lance le tunnel.
set -eu
SRC="$(cd "$(dirname "$0")" && pwd)"
STATE="${TRADEIO_STATE:-$HOME/.tradeio}"
APP="$STATE/app"
mkdir -p "$APP"; chmod 700 "$STATE"
cp -f "$SRC/tradeio-tunnel.sh" "$SRC/tradeio.conf" "$SRC/tradeio.png" "$APP/"

if [[ "$(uname)" == "Darwin" ]]; then
  BUNDLE="${TRADEIO_DESKTOP:-$HOME/Desktop}/TradeIO.app/Contents"
  mkdir -p "$BUNDLE/MacOS" "$BUNDLE/Resources"
  printf '#!/bin/bash\nTRADEIO_PAUSE=1 exec bash "%s"\n' "$APP/tradeio-tunnel.sh" > "$APP/TradeIO.command"
  printf '#!/bin/bash\nopen -a Terminal "%s"\n' "$APP/TradeIO.command" > "$BUNDLE/MacOS/TradeIO"
  chmod +x "$APP/TradeIO.command" "$BUNDLE/MacOS/TradeIO"
  sips -s format icns "$APP/tradeio.png" --out "$BUNDLE/Resources/tradeio.icns" >/dev/null 2>&1 || true
  cat > "$BUNDLE/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<plist version="1.0"><dict>
  <key>CFBundleName</key><string>TradeIO</string>
  <key>CFBundleExecutable</key><string>TradeIO</string>
  <key>CFBundleIconFile</key><string>tradeio</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleIdentifier</key><string>local.tradeio.tunnel</string>
</dict></plist>
PLIST
else
  MENU="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
  DESKTOP="${TRADEIO_DESKTOP:-$(xdg-user-dir DESKTOP 2>/dev/null || echo "$HOME/Desktop")}"
  mkdir -p "$MENU"
  cat > "$MENU/tradeio.desktop" <<ENTRY
[Desktop Entry]
Type=Application
Name=TradeIO
Exec=env TRADEIO_PAUSE=1 bash "$APP/tradeio-tunnel.sh"
Icon=$APP/tradeio.png
Terminal=true
ENTRY
  if [[ -d $DESKTOP && $DESKTOP != "$HOME" ]]; then
    cp -f "$MENU/tradeio.desktop" "$DESKTOP/"; chmod +x "$DESKTOP/tradeio.desktop"
    gio set "$DESKTOP/tradeio.desktop" metadata::trusted true 2>/dev/null || true
  fi
fi
echo "Lanceur TradeIO cree."; echo
[[ -n ${TRADEIO_NOLAUNCH:-} ]] || exec bash "$APP/tradeio-tunnel.sh"
