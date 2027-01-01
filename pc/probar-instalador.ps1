# Comprueba en Windows, con los instaladores de verdad, que Tonada se actualice sola y que ni al
# actualizar ni al desinstalar se pierdan los ♥ y las listas. Instala y quita Tonada: solo para GitHub.
# Antes: ./gradlew :pc:packageMsi
$ErrorActionPreference = 'Stop'
if (-not $env:GITHUB_ACTIONS) { throw 'Esto quita la Tonada que haya: solo se corre en GitHub.' }
$datos = "$env:LOCALAPPDATA\Tonada"
$programa = "$env:LOCALAPPDATA\Tonada-app\Tonada.exe"
$armado = 'pc/build/compose/binaries/main/msi'

function Instalar($que, $msi) {
  $p = Start-Process msiexec.exe -ArgumentList $que, "`"$msi`"", '/qn', '/norestart' -Wait -PassThru
  if ($p.ExitCode -ne 0) { throw "msiexec $que terminó con $($p.ExitCode)" }
}
function SiguenLosDatos($cuando) {
  if ((Get-Content "$datos\prueba.txt" -ErrorAction SilentlyContinue) -ne 'mis listas') { throw "Se perdieron los datos $cuando" }
  Write-Host "Los datos siguen $cuando"
}

$vieja = "$env:RUNNER_TEMP\vieja.msi"
$nueva = "$env:RUNNER_TEMP\nueva.msi"
Move-Item "$armado\*.msi" $vieja
./gradlew --no-daemon :pc:packageMsi '-PnombreVersion=9.9'
if ($LASTEXITCODE -ne 0) { throw 'No se armó la nueva' }
Move-Item "$armado\*.msi" $nueva

Instalar '/i' $vieja
if (-not (Test-Path $programa)) {
  Get-ChildItem $env:LOCALAPPDATA -Recurse -Depth 3 -Filter Tonada.exe -ErrorAction SilentlyContinue | ForEach-Object { Write-Host "Está en $($_.FullName)" }
  throw "No quedó en $programa"
}
New-Item -ItemType Directory -Force $datos | Out-Null
Set-Content "$datos\prueba.txt" 'mis listas'

# Con --rerun: si no, Gradle puede dar por buena la corrida de otro día sin instalar nada.
# La última, entera entre comillas: si no, PowerShell la parte en el punto.
./gradlew --no-daemon :pc:test --rerun --tests '*EnWindowsTest' "-Ptonada.msi=$nueva"
if ($LASTEXITCODE -ne 0) { throw 'No se actualizó sola' }
SiguenLosDatos 'al actualizar'

Get-Process Tonada -ErrorAction SilentlyContinue | Stop-Process -Force
Start-Sleep -Seconds 2
Instalar '/x' $nueva
if (Test-Path $programa) { throw 'No se desinstaló' }
SiguenLosDatos 'al desinstalar'
