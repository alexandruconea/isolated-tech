# Opens Isolated Tech built from the sources in this folder, on the same data as the installed app.

function Stop-WithMessage($message) {
    Write-Host "`n$message" -ForegroundColor Yellow
    Read-Host 'Press Enter to close' | Out-Null
    exit 1
}
trap { Stop-WithMessage $_.Exception.Message }
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$data = Join-Path $env:USERPROFILE '.evefarm'
$jar = Join-Path $PSScriptRoot 'target\evefarm.jar'

# Only one copy can have the data open: a second one would just bring the first to the front.
$lock = Join-Path $data 'instance.lock'
if (Test-Path $lock) {
    $stream = [IO.File]::Open($lock, 'Open', 'ReadWrite', 'ReadWrite')
    try {
        $stream.Lock(0, 1)
        $stream.Unlock(0, 1)
    } catch {
        Stop-WithMessage 'Isolated Tech is already open. Close it (also from the system tray) and try again.'
    } finally {
        $stream.Dispose()
    }
}

$jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue |
    Sort-Object { [version]($_.Name -replace '^jdk-' -replace '-hotspot$') } |
    Select-Object -Last 1
if (-not $jdk) { Stop-WithMessage 'JDK 25 was not found in C:\Program Files\Eclipse Adoptium.' }
$env:JAVA_HOME = $jdk.FullName

# Build only when something that goes into the app changed since the last build.
$stale = -not (Test-Path $jar)
if (-not $stale) {
    $built = (Get-Item $jar).LastWriteTime
    $sources = @(Get-Item 'pom.xml') + @(Get-ChildItem 'src\main' -Recurse)
    $stale = [bool]($sources | Where-Object { $_.LastWriteTime -gt $built } | Select-Object -First 1)
}
if ($stale) {
    Write-Host 'Building the latest changes...'
    $env:MAVEN_OPTS = '--enable-native-access=ALL-UNNAMED'
    & .\mvnw.cmd -B -q package '-Dmaven.test.skip=true'
    if ($LASTEXITCODE -ne 0) { Stop-WithMessage 'The build failed, so nothing was opened. See the errors above.' }
}

# This build can upgrade the database, and an older installed app cannot open it afterwards: keep one copy from before.
$database = Join-Path $data 'evefarm.db'
$backup = Join-Path $data 'backups\evefarm-before-dev.db'
if ((Test-Path $database) -and -not (Test-Path $backup)) {
    New-Item -ItemType Directory -Force (Split-Path $backup) | Out-Null
    foreach ($suffix in '-wal', '') {
        if (Test-Path "$database$suffix") { Copy-Item "$database$suffix" "$backup$suffix" }
    }
}

# A copy of the jar runs, so that the project can be built again while the app is open.
$running = Join-Path $env:LOCALAPPDATA 'IsolatedTech-dev\evefarm.jar'
New-Item -ItemType Directory -Force (Split-Path $running) | Out-Null
Copy-Item $jar $running -Force
Start-Process (Join-Path $jdk.FullName 'bin\javaw.exe') -ArgumentList '--enable-native-access=ALL-UNNAMED', '-jar', "`"$running`""
