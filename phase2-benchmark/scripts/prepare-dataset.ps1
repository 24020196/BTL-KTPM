[CmdletBinding()]
param(
    [switch]$BuildJars,
    [switch]$SkipJars,
    [string]$BackendJar,
    [string]$GatekeeperJar,
    [string]$SchemaFile,
    [string]$SeedFile,
    [switch]$DownloadK6,
    [string]$K6Version = "0.54.0"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$phase2Dir = Split-Path -Parent $scriptDir
$repoRoot = (Resolve-Path (Join-Path $phase2Dir "..")).Path

$datasetDir = Join-Path $phase2Dir "dataset"
$binDir = Join-Path $datasetDir "bin"
$jarsDir = Join-Path $datasetDir "jars"
$scriptsDir = Join-Path $datasetDir "scripts"
$seedDir = Join-Path $datasetDir "seed"

if ([string]::IsNullOrWhiteSpace($BackendJar)) {
    $BackendJar = Join-Path $repoRoot "target\application.jar"
}
if ([string]::IsNullOrWhiteSpace($GatekeeperJar)) {
    $GatekeeperJar = Join-Path $repoRoot "gatekeeper\target\gatekeeper.jar"
}
if ([string]::IsNullOrWhiteSpace($SchemaFile)) {
    $SchemaFile = Join-Path $repoRoot "src\main\resources\db\schema.sql"
}

foreach ($dir in @($datasetDir, $binDir, $jarsDir, $scriptsDir, $seedDir)) {
    if (-not (Test-Path -LiteralPath $dir)) {
        New-Item -ItemType Directory -Path $dir -Force | Out-Null
    }
}

Write-Host "[INFO] Repo root: $repoRoot"
Write-Host "[INFO] Staging dataset directory: $datasetDir"

if ($BuildJars -and $SkipJars) {
    throw "Cannot specify both -BuildJars and -SkipJars."
}

if ($BuildJars) {
    $mvnw = Join-Path $repoRoot "mvnw.cmd"
    if (-not (Test-Path -LiteralPath $mvnw)) {
        throw "Maven wrapper not found: $mvnw"
    }

    Write-Host "[STEP] Building backend JAR (skip tests)..."
    Push-Location $repoRoot
    try {
        & $mvnw "-DskipTests" "package"
        if ($LASTEXITCODE -ne 0) {
            throw "Backend build failed with exit code $LASTEXITCODE"
        }

        Write-Host "[STEP] Building gatekeeper JAR (skip tests)..."
        & $mvnw "-f" "gatekeeper/pom.xml" "-DskipTests" "package"
        if ($LASTEXITCODE -ne 0) {
            throw "Gatekeeper build failed with exit code $LASTEXITCODE"
        }
    }
    finally {
        Pop-Location
    }
}

if (-not $SkipJars) {
    foreach ($jarPath in @($BackendJar, $GatekeeperJar)) {
        if (-not (Test-Path -LiteralPath $jarPath)) {
            throw "JAR artifact not found: $jarPath (run with -BuildJars or -SkipJars)"
        }
        $destJar = Join-Path $jarsDir (Split-Path -Leaf $jarPath)
        Copy-Item -LiteralPath $jarPath -Destination $destJar -Force
        Write-Host "[OK] Staged JAR: $destJar"
    }
}
else {
    Write-Host "[SKIP] Skipping JAR staging (-SkipJars)."
}

if (-not (Test-Path -LiteralPath $SchemaFile)) {
    throw "Schema file not found: $SchemaFile"
}
$destSchema = Join-Path $seedDir "schema.sql"
Copy-Item -LiteralPath $SchemaFile -Destination $destSchema -Force
Write-Host "[OK] Staged schema: $destSchema"

if (-not [string]::IsNullOrWhiteSpace($SeedFile)) {
    if (-not (Test-Path -LiteralPath $SeedFile)) {
        throw "Dedicated benchmark seed file not found: $SeedFile"
    }
    $destSeed = Join-Path $seedDir (Split-Path -Leaf $SeedFile)
    Copy-Item -LiteralPath $SeedFile -Destination $destSeed -Force
    Write-Host "[OK] Staged benchmark seed: $destSeed"
}
else {
    Write-Warning "No -SeedFile provided. src/main/resources/db/seed.sql is demo-only and NOT copied automatically; supply a dedicated benchmark seed SQL via -SeedFile when ready."
}

if ($DownloadK6) {
    $archiveName = "k6-v$K6Version-linux-amd64.tar.gz"
    $extractFolder = "k6-v$K6Version-linux-amd64"
    $k6Url = "https://github.com/grafana/k6/releases/download/v$K6Version/$archiveName"
    $tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ("byteme-k6-" + [System.Guid]::NewGuid().ToString("N"))
    New-Item -ItemType Directory -Path $tempRoot -Force | Out-Null
    $archivePath = Join-Path $tempRoot $archiveName
    $tarCmd = Get-Command tar -ErrorAction SilentlyContinue
    if (-not $tarCmd) {
        throw "'tar' command is required to extract $archiveName."
    }

    try {
        Write-Host "[STEP] Downloading k6 Linux x64 v$K6Version from $k6Url ..."
        Invoke-WebRequest -Uri $k6Url -OutFile $archivePath -UseBasicParsing
        & $tarCmd.Source "-xzf" $archivePath "-C" $tempRoot
        if ($LASTEXITCODE -ne 0) {
            throw "Failed to extract $archiveName (exit code $LASTEXITCODE)"
        }
        $extractedBin = Join-Path $tempRoot (Join-Path $extractFolder "k6")
        if (-not (Test-Path -LiteralPath $extractedBin)) {
            throw "Extracted k6 binary not found at $extractedBin"
        }
        $destK6 = Join-Path $binDir "k6"
        Copy-Item -LiteralPath $extractedBin -Destination $destK6 -Force
        Write-Host "[OK] Staged k6 binary: $destK6"
    }
    finally {
        if (Test-Path -LiteralPath $tempRoot) {
            Remove-Item -LiteralPath $tempRoot -Recurse -Force -ErrorAction SilentlyContinue
        }
    }
}

Write-Host ""
Write-Host "=== Staged files under $datasetDir ==="
Get-ChildItem -LiteralPath $datasetDir -Recurse -File | ForEach-Object {
    $rel = $_.FullName.Substring($datasetDir.Length + 1).Replace("\", "/")
    [PSCustomObject]@{
        File      = $rel
        SizeBytes = $_.Length
        Sha256    = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.Substring(0, 16)
    }
} | Format-Table -AutoSize

Write-Host "=== Next Kaggle CLI steps (manual) ==="
Write-Host "1. Create dataset (first time):  kaggle datasets create -p phase2-benchmark/dataset -r tar"
Write-Host "2. Update dataset (new version): kaggle datasets version -p phase2-benchmark/dataset -r tar -m `"Update Phase 2 benchmark dataset`""
Write-Host "3. Push notebook (no auto-run):   kaggle kernels push -p phase2-benchmark/kernel --no-run"
