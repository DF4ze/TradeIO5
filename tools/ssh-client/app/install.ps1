# Copie TradeIO dans le profil, cree le raccourci Bureau avec icone, puis lance le tunnel.
$ErrorActionPreference = 'Stop'
try {
  $State = if ($env:TRADEIO_STATE) { $env:TRADEIO_STATE } else { Join-Path $env:USERPROFILE '.tradeio' }
  $App = Join-Path $State 'app'
  New-Item -ItemType Directory -Force -Path $App | Out-Null
  foreach ($f in 'tradeio-tunnel.ps1', 'tradeio.conf', 'tradeio.ico') {
    Copy-Item -Force -Path (Join-Path $PSScriptRoot $f) -Destination $App
  }
  $Desktop = if ($env:TRADEIO_DESKTOP) { $env:TRADEIO_DESKTOP } else { [Environment]::GetFolderPath('Desktop') }
  $lnk = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path $Desktop 'TradeIO.lnk'))
  $lnk.TargetPath = Join-Path $PSHOME 'powershell.exe'
  $lnk.Arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$(Join-Path $App 'tradeio-tunnel.ps1')`""
  $lnk.WorkingDirectory = $App
  $lnk.IconLocation = "$(Join-Path $App 'tradeio.ico'),0"
  $lnk.Description = 'TradeIO'
  $lnk.Save()
  Write-Host "Raccourci TradeIO cree sur le Bureau.`n" -ForegroundColor Green
} catch {
  Write-Host "ERREUR: $($_.Exception.Message)" -ForegroundColor Red
  Read-Host "Appuie sur Entree pour fermer"
  exit 1
}
if (-not $env:TRADEIO_NOLAUNCH) { & (Join-Path $App 'tradeio-tunnel.ps1') }
