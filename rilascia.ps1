# Prepara una release: compila, firma, calcola l'impronta e scrive l'annuncio.
#
# Uso:
#   . D:\Dev\env.ps1
#   .\rilascia.ps1 -Note "Il calendario non apre piu' sul giorno prima."
#
# Non pubblica niente: lascia due file in build\rilascio\ e ti dice cosa
# allegare alla release su GitHub. Caricarli e' l'unico passo a mano, ed e'
# giusto che lo sia — e' il momento in cui un aggiornamento diventa visibile a
# chi ha l'app installata.
#
# PERCHE' UNO SCRIPT E NON DUE COMANDI A MANO: lo sha256 dell'annuncio deve
# essere quello dell'APK allegato alla stessa release. Calcolarlo a mano
# significa, prima o poi, aggiornare l'APK e non l'impronta: l'app scarichera'
# il file nuovo, lo trovera' diverso da quello annunciato e lo rifiutera'. Il
# guasto arriva a chi sta dall'altra parte, e da qui non si vede.

param(
    [string]$Note = ""
)

$ErrorActionPreference = 'Stop'
$radice = $PSScriptRoot
$gradleFile = Join-Path $radice 'app\build.gradle.kts'

# --- Cosa dice la build di se stessa ---------------------------------------
# Si leggono da build.gradle.kts invece di passarli come argomenti: sono gia'
# scritti li', e due posti da tenere allineati a mano sono un posto di troppo.
$testo = Get-Content $gradleFile -Raw

$versionCode = [regex]::Match($testo, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$versionName = [regex]::Match($testo, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$urlAnnuncio = [regex]::Match($testo, 'val URL_AGGIORNAMENTI\s*=\s*"([^"]*)"').Groups[1].Value

if (-not $versionCode -or -not $versionName) {
    throw "Non riesco a leggere versionCode/versionName da $gradleFile"
}
if (-not $urlAnnuncio) {
    throw @"
URL_AGGIORNAMENTI e' vuoto in app\build.gradle.kts.
Mettici l'indirizzo dell'annuncio, che con GitHub Releases si scrive cosi':

  https://github.com/UTENTE/REPO/releases/latest/download/aggiornamenti.json

Finche' e' vuoto l'app non cerca aggiornamenti e non c'e' niente da rilasciare.
"@
}

# Dall'indirizzo dell'annuncio si ricava da solo dove finiranno gli APK: sono
# due file della stessa release, e chiedere due volte lo stesso repository e'
# solo un modo di scriverlo diverso una delle due volte.
$repo = [regex]::Match($urlAnnuncio, 'github\.com/([^/]+/[^/]+)/releases').Groups[1].Value
if (-not $repo) {
    throw "URL_AGGIORNAMENTI non sembra un indirizzo di GitHub Releases: $urlAnnuncio"
}

$tag = "v$versionName"
$nomeApk = "piggysave-$versionName.apk"
$urlApk = "https://github.com/$repo/releases/download/$tag/$nomeApk"

Write-Host ""
Write-Host "  Versione   $versionName (codice $versionCode)"
Write-Host "  Repository $repo"
Write-Host ""

# --- Controlli che si fanno prima, non dopo --------------------------------
if (-not (Test-Path (Join-Path $radice 'keystore.properties'))) {
    throw @"
Manca keystore.properties: la release uscirebbe NON firmata, e un APK non
firmato non si installa e non aggiorna niente. Vedi keystore.properties.esempio.
"@
}

# --- Compila ----------------------------------------------------------------
Write-Host "  Compilo la release..."
& (Join-Path $radice 'gradlew.bat') ':app:assembleRelease' '--console=plain' '-q'
if ($LASTEXITCODE -ne 0) { throw "La build e' fallita." }

$apkCompilato = Join-Path $radice 'app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apkCompilato)) { throw "Non trovo $apkCompilato" }

# --- Verifica che sia firmato davvero ---------------------------------------
# Il file c'e' comunque, firmato o no: senza questo controllo ci si accorge del
# problema solo quando qualcuno prova a installarlo.
$buildTools = Get-ChildItem (Join-Path $env:ANDROID_HOME 'build-tools') |
    Sort-Object Name -Descending | Select-Object -First 1
$apksigner = Join-Path $buildTools.FullName 'apksigner.bat'
$firma = & $apksigner verify --print-certs $apkCompilato
if ($LASTEXITCODE -ne 0) { throw "L'APK non risulta firmato correttamente." }
$impronteCert = ($firma | Select-String 'certificate SHA-256 digest' | Select-Object -First 1)

# --- Prepara i due file da allegare -----------------------------------------
$cartella = Join-Path $radice 'build\rilascio'
New-Item -ItemType Directory -Force $cartella | Out-Null
Get-ChildItem $cartella | Remove-Item -Force

$apkFinale = Join-Path $cartella $nomeApk
Copy-Item $apkCompilato $apkFinale

# L'impronta si calcola sul file esatto che verra' caricato, non su quello
# appena compilato: e' la stessa cosa oggi, ma il giorno in cui questo script
# facesse un passaggio in piu' (zipalign, rinomina, firma aggiuntiva) non lo
# sarebbe piu', e la differenza si vedrebbe solo dai telefoni degli altri.
$sha = (Get-FileHash -Algorithm SHA256 -Path $apkFinale).Hash.ToLower()

$annuncio = [ordered]@{
    versionCode = [int]$versionCode
    versionName = $versionName
    apk         = $urlApk
    sha256      = $sha
    note        = $Note
}
$jsonFinale = Join-Path $cartella 'aggiornamenti.json'

# NON con Set-Content -Encoding utf8: in PowerShell 5.1 quello scrive un BOM,
# cioe' tre byte invisibili in testa al file. Il JSON diventa illeggibile per un
# parser rigoroso, e l'app rifiuterebbe come "annuncio illeggibile" un annuncio
# che a occhio e' perfetto. E' successo alla prima prova di questo script.
# UTF8Encoding($false) vuol dire proprio "UTF-8 senza BOM".
[System.IO.File]::WriteAllText(
    $jsonFinale,
    ($annuncio | ConvertTo-Json),
    (New-Object System.Text.UTF8Encoding($false))
)

# --- Cosa resta da fare a mano ----------------------------------------------
Write-Host ""
Write-Host "  Pronti in build\rilascio\:"
Write-Host "    $nomeApk"
Write-Host "    aggiornamenti.json"
Write-Host ""
Write-Host "  $impronteCert"
Write-Host "  APK  SHA-256: $sha"
Write-Host ""
Write-Host "  Ora, su GitHub:"
Write-Host "    1. crea una release nuova con il tag  $tag"
Write-Host "    2. allega TUTTI E DUE i file qui sopra"
Write-Host "    3. pubblicala (non lasciarla in bozza: 'latest' salta le bozze)"
Write-Host ""
Write-Host "  L'app la vedra' entro un giorno da sola, o subito da"
Write-Host "  Impostazioni > Aggiornamenti > Cerca aggiornamenti."
Write-Host ""
