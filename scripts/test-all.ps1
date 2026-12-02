# Full regression: lint, unit tests, build, and UI tests if a device/emulator is connected.
# Run before merging dev -> main.
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

Push-Location backend
npm ci --silent
if ($LASTEXITCODE -eq 0) { npm run lint }
if ($LASTEXITCODE -eq 0) { npm test }
$backendExit = $LASTEXITCODE
Pop-Location
if ($backendExit -ne 0) { exit $backendExit }

& .\gradlew.bat lint testDebugUnitTest assembleDebug --console=plain
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$adb = Get-Command adb -ErrorAction SilentlyContinue
if (-not $adb -and $env:ANDROID_HOME) { $adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe' }
if (-not $adb) { $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }

& $adb get-state 2>$null | Out-Null
if ($LASTEXITCODE -eq 0) {
    & .\gradlew.bat connectedAndroidTest --console=plain
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    # connectedAndroidTest uninstalls the app when it finishes; put the debug build back on the device.
    & .\gradlew.bat installDebug --console=plain
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} else {
    Write-Warning 'No device/emulator connected - skipped connectedAndroidTest. Required before dev -> main.'
    exit 2
}
Write-Host 'All tests passed.'
