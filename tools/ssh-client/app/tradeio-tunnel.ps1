# TradeIO tunnel client (Windows, PowerShell 5.1+). Lance par le raccourci Bureau (cree par install.ps1)
# 1er lancement : genere une cle et l'affiche (a envoyer a l'admin). Ensuite : ouvre le tunnel + le navigateur.
param([switch]$NoBrowser)
$ErrorActionPreference = 'Stop'
$Dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$ConfPath = if ($env:TRADEIO_CONF) { $env:TRADEIO_CONF } else { Join-Path $Dir 'tradeio.conf' }
function Fail($m) { Write-Host "ERREUR: $m" -ForegroundColor Red; Read-Host "Appuie sur Entree pour fermer"; exit 1 }

if (-not (Test-Path $ConfPath)) { Fail "config introuvable : $ConfPath (copie tradeio.conf.example en tradeio.conf)" }
$cfg = @{ PORT = '22'; LOCAL_PORT = '18080'; REMOTE = '127.0.0.1:9003' }
Get-Content $ConfPath | ForEach-Object {
  $l = $_.Trim()
  if ($l -eq '' -or $l.StartsWith('#')) { return }
  $i = $l.IndexOf('=')
  if ($i -lt 1) { return }
  $cfg[$l.Substring(0, $i).Trim()] = $l.Substring($i + 1).Trim()
}
foreach ($k in 'HOST', 'SSH_USER', 'HOSTKEY') { if (-not $cfg[$k]) { Fail "$k est requis dans tradeio.conf" } }
if ($cfg['SSH_USER'] -like '*CHANGEME*') { Fail "SSH_USER non renseigne dans tradeio.conf" }
if (-not $cfg['URL']) { $cfg['URL'] = "http://127.0.0.1:$($cfg['LOCAL_PORT'])/" }

$ssh = Get-Command ssh.exe -ErrorAction SilentlyContinue
$kg = Get-Command ssh-keygen.exe -ErrorAction SilentlyContinue
if (-not $ssh -or -not $kg) { Fail "Client OpenSSH absent. Parametres > Applications > Fonctionnalites facultatives > Ajouter 'Client OpenSSH'." }

$State = if ($env:TRADEIO_STATE) { $env:TRADEIO_STATE } else { Join-Path $env:USERPROFILE '.tradeio' }
New-Item -ItemType Directory -Force -Path $State | Out-Null
$Key = Join-Path $State 'id_ed25519'
$KH = Join-Path $State 'known_hosts'
$Err = Join-Path $State 'ssh.err'
$PidFile = Join-Path $State 'ssh.pid'

$hp = if ($cfg['PORT'] -eq '22') { $cfg['HOST'] } else { "[$($cfg['HOST'])]:$($cfg['PORT'])" }
[IO.File]::WriteAllText($KH, "$hp $($cfg['HOSTKEY'])`n", (New-Object System.Text.UTF8Encoding($false)))

function Test-LocalPort([int]$p) {
  try {
    $c = New-Object Net.Sockets.TcpClient
    $iar = $c.BeginConnect('127.0.0.1', $p, $null, $null)
    $ok = $iar.AsyncWaitHandle.WaitOne(300) -and $c.Connected
    $c.Close()
    return $ok
  } catch { return $false }
}

# --- 1er lancement : generation de la cle ---
if (-not (Test-Path $Key)) {
  $a = "-q -t ed25519 -N `"`" -C $($cfg['SSH_USER']) -f `"$Key`""
  Start-Process -FilePath $kg.Source -ArgumentList $a -Wait -NoNewWindow
  if (-not (Test-Path "$Key.pub")) { Fail "echec de la generation de la cle" }
  $pub = (Get-Content "$Key.pub" -Raw).Trim()
  Write-Host "Cle generee. Envoie cette ligne a l'administrateur :`n"
  Write-Host $pub -ForegroundColor Cyan
  try { Set-Clipboard -Value $pub; Write-Host "`n(copiee dans le presse-papiers)" } catch {}
  Write-Host "`nQuand il confirme que ton acces est cree, relance TradeIO (icone du Bureau)."
  Read-Host "Appuie sur Entree pour fermer"
  exit 0
}

# Nettoie un ssh orphelin d'un lancement precedent (fenetre fermee brutalement)
if (Test-Path $PidFile) {
  $old = Get-Process -Id ([int](Get-Content $PidFile)) -ErrorAction SilentlyContinue
  if ($old -and $old.ProcessName -eq 'ssh') { $old.Kill(); Start-Sleep -Milliseconds 500 }
  Remove-Item $PidFile -ErrorAction SilentlyContinue
}
$lp = [int]$cfg['LOCAL_PORT']
if (Test-LocalPort $lp) { Fail "le port local $lp est deja utilise (autre programme ?)" }

$sshArgs = "-N -T -L 127.0.0.1:$lp`:$($cfg['REMOTE']) -o ExitOnForwardFailure=yes -o ServerAliveInterval=30 -o ServerAliveCountMax=3 " +
  "-o IdentitiesOnly=yes -o BatchMode=yes -o StrictHostKeyChecking=yes -o `"UserKnownHostsFile=$KH`" -o ConnectTimeout=10 " +
  "-i `"$Key`" -p $($cfg['PORT']) $($cfg['SSH_USER'])@$($cfg['HOST'])"

$opened = $false; $established = $false; $fails = 0; $delay = 2; $p = $null
try {
  while ($true) {
    $p = Start-Process -FilePath $ssh.Source -ArgumentList $sshArgs -WindowStyle Hidden -PassThru -RedirectStandardError $Err
    Set-Content -Path $PidFile -Value $p.Id
    $ok = $false
    for ($i = 0; $i -lt 30; $i++) {
      if ($p.HasExited) { break }
      if (Test-LocalPort $lp) { $ok = $true; break }
      Start-Sleep -Milliseconds 500
    }
    if ($ok) {
      $established = $true; $fails = 0; $delay = 2
      Write-Host "Tunnel actif -> $($cfg['URL'])   (Ctrl+C ou ferme la fenetre pour quitter)" -ForegroundColor Green
      if (-not $opened -and -not $NoBrowser) { Start-Process $cfg['URL']; $opened = $true }
      while (-not $p.HasExited) { Start-Sleep -Seconds 1 }
      Write-Host "Tunnel interrompu, reconnexion..." -ForegroundColor Yellow
    } else {
      if (-not $p.HasExited) { $p.Kill() }
      Start-Sleep -Milliseconds 300
      Write-Host "Connexion impossible :" -ForegroundColor Red
      if (Test-Path $Err) { Get-Content $Err | Write-Host }
      # Pas d'insistance si jamais connecte (evite le bannissement fail2ban)
      if (-not $established) { Fail "verifie : cle envoyee a l'admin ? compte actif ? reseau ?" }
      $fails++; if ($fails -ge 5) { Fail "abandon apres 5 echecs" }
    }
    Start-Sleep -Seconds $delay
    $delay = [Math]::Min($delay * 2, 30)
  }
} finally {
  if ($p -and -not $p.HasExited) { $p.Kill() }
  Remove-Item $PidFile -ErrorAction SilentlyContinue
}
