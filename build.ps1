param([switch]$Release, [switch]$DeviceTests)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (-not $env:JAVA_HOME -and (Test-Path 'C:\Program Files\Android\Android Studio\jbr')) {
        $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
    }
    if ($Release -and (-not $env:LCDPANEL_KEYSTORE -or -not $env:LCDPANEL_STORE_PASSWORD)) {
        throw 'Release builds require LCDPANEL_KEYSTORE and LCDPANEL_STORE_PASSWORD. See docs/BUILDING.md.'
    }
    $variant = if ($Release) { 'Release' } else { 'Debug' }
    $tasks = @('testDebugUnitTest', "lint$variant", "assemble$variant")
    if ($DeviceTests) { $tasks += 'connectedDebugAndroidTest' }
    & .\gradlew.bat @tasks --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Android build or validation failed' }
    New-Item -ItemType Directory -Path artifacts -Force | Out-Null
    $name = if ($Release) { 'LCDPanelStudio-Android-0.1.0-preview.1.apk' } else { 'LCDPanelStudio-Android-debug.apk' }
    $lower = $variant.ToLowerInvariant()
    Copy-Item "app/build/outputs/apk/$lower/app-$lower.apk" "artifacts/$name" -Force
    $hash = (Get-FileHash "artifacts/$name" -Algorithm SHA256).Hash.ToLowerInvariant()
    "$hash  $name" | Set-Content artifacts/SHA256SUMS.txt -Encoding ascii
    Write-Output "Built artifacts/$name"
} finally { Pop-Location }
