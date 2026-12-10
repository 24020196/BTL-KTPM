<#
.SYNOPSIS
    Build ByteMe Phase 2 artifacts, package kaggle/dataset/, upload private Kaggle dataset,
    and trigger/collect Kaggle CPU notebook benchmark runs via Kaggle CLI.
#>
[CmdletBinding()]
param(
    [switch]$Build,
    [switch]$UploadDataset,
    [switch]$RunNotebook,
    [ValidateSet('smoke', 'full')]
    [string]$Profile = 'smoke',
    [string]$DatasetSlug = 'byteme-dataset',
    [string]$KernelSlug = 'byteme-phase-2-cpu-benchmark',
    [string]$OutputDir = '.local\kaggle-output',
    [int]$WaitTimeoutSeconds = 2400
)

$ErrorActionPreference = 'Stop'
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$DatasetDir = Join-Path $RepoRoot 'kaggle\dataset'
$StagingDir = Join-Path $RepoRoot '.local\kaggle-kernel'
$ResolvedOutputDir = if ([System.IO.Path]::IsPathRooted($OutputDir)) { $OutputDir } else { Join-Path $RepoRoot $OutputDir }
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

function Write-Utf8NoBom {
    param([string]$Path, [string]$Content)
    $parent = Split-Path -Parent $Path
    if ($parent -and -not (Test-Path $parent)) {
        New-Item -ItemType Directory -Path $parent -Force | Out-Null
    }
    [System.IO.File]::WriteAllText($Path, $Content, $Utf8NoBom)
}

function Resolve-Jdk21 {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
        $verOut = & (Join-Path $env:JAVA_HOME 'bin\java.exe') -version 2>&1 | Out-String
        if ($verOut -match '"21\.') {
            $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
            return $env:JAVA_HOME
        }
    }

    $candidates = @(
        "C:\Users\$env:USERNAME\.jdks\temurin-21*",
        "C:\Users\$env:USERNAME\.jdks\corretto-21*",
        "C:\Program Files\Eclipse Adoptium\jdk-21*",
        "C:\Program Files\Java\jdk-21*"
    )
    foreach ($pattern in $candidates) {
        $found = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
        if ($found -and (Test-Path (Join-Path $found.FullName 'bin\javac.exe'))) {
            $env:JAVA_HOME = $found.FullName
            $env:PATH = "$(Join-Path $found.FullName 'bin');$env:PATH"
            return $found.FullName
        }
    }
    throw 'JDK 21 (javac.exe) not found. Install JDK 21 or set JAVA_HOME.'
}

function Initialize-KaggleAuth {
    if (-not $env:KAGGLE_API_TOKEN) {
        $envFile = Join-Path $RepoRoot '.env'
        if (-not (Test-Path $envFile)) {
            throw 'Missing .env file containing KAGGLE_API_TOKEN.'
        }
        $tokenLine = Get-Content $envFile | Where-Object { $_ -match '^KAGGLE_API_TOKEN=' } | Select-Object -First 1
        if (-not $tokenLine) {
            throw 'KAGGLE_API_TOKEN= not found in .env.'
        }
        $tokenVal = ($tokenLine -replace '^KAGGLE_API_TOKEN=', '').Trim()
        if (-not $tokenVal -or $tokenVal -eq 'replace-with-your-kaggle-api-token') {
            throw 'KAGGLE_API_TOKEN in .env is still a placeholder. Paste your real token from https://www.kaggle.com/settings/api.'
        }
        $env:KAGGLE_API_TOKEN = $tokenVal
    }

    $username = (& python -c "from kaggle.api.kaggle_api_extended import KaggleApi; api = KaggleApi(); api.authenticate(); print(api.get_config_value('username'))" 2>&1 | Out-String).Trim()
    if ($LASTEXITCODE -ne 0 -or -not $username) {
        throw "Failed to resolve Kaggle username via Kaggle API: $username"
    }
    return $username
}

if (-not $Build -and -not $UploadDataset -and -not $RunNotebook) {
    Write-Output 'Specify at least one flag: -Build, -UploadDataset, -RunNotebook.'
    exit 0
}

Push-Location $RepoRoot
try {
    if ($Build) {
        $jdk = Resolve-Jdk21
        Write-Output "[BUILD] Using JDK 21 at: $jdk"

        & .\mvnw.cmd -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw "application.jar build failed (exit=$LASTEXITCODE)." }

        & .\mvnw.cmd -f gatekeeper/pom.xml -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw "gatekeeper.jar build failed (exit=$LASTEXITCODE)." }

        if (Test-Path $DatasetDir) {
            Get-ChildItem -Path $DatasetDir -Force | Remove-Item -Recurse -Force
        } else {
            New-Item -ItemType Directory -Path $DatasetDir -Force | Out-Null
        }

        $artifacts = @(
            'target\application.jar',
            'gatekeeper\target\gatekeeper.jar',
            'src\main\resources\db\schema.sql',
            'src\main\resources\db\seed.sql',
            'kaggle\script\k6-mixed-load.js',
            'kaggle\script\k6-retry-workload.js',
            'scripts\bola-phase2-check.py'
        )
        foreach ($rel in $artifacts) {
            $src = Join-Path $RepoRoot $rel
            if (-not (Test-Path $src)) {
                throw "Missing artifact for packaging: $src"
            }
            Copy-Item -Path $src -Destination $DatasetDir -Force
        }
        Write-Output "[BUILD] Packaged 7 files into $DatasetDir"
    }

    $kaggleUser = $null
    if ($UploadDataset -or $RunNotebook) {
        $kaggleUser = Initialize-KaggleAuth
        Write-Output "[AUTH] Authenticated Kaggle CLI as: $kaggleUser"
    }

    if ($UploadDataset) {
        $required = @('application.jar', 'gatekeeper.jar', 'schema.sql', 'seed.sql', 'k6-mixed-load.js', 'k6-retry-workload.js', 'bola-phase2-check.py')
        foreach ($f in $required) {
            if (-not (Test-Path (Join-Path $DatasetDir $f))) {
                throw "Missing $f in $DatasetDir. Run with -Build first."
            }
        }

        $datasetRef = "$kaggleUser/$DatasetSlug"
        $metaObj = [ordered]@{
            title    = 'ByteMe Phase 2 Benchmark Dataset'
            id       = $datasetRef
            licenses = @([ordered]@{ name = 'CC0-1.0' })
        }
        Write-Utf8NoBom -Path (Join-Path $DatasetDir 'dataset-metadata.json') -Content ($metaObj | ConvertTo-Json -Depth 4)

        $prevPref = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $existingOut = (& kaggle datasets status $datasetRef 2>&1 | Out-String)
        $existsExit = $LASTEXITCODE
        $ErrorActionPreference = $prevPref

        if ($existsExit -eq 0 -and $existingOut -notmatch '404|not found') {
            Write-Output "[DATASET] Creating new version for $datasetRef..."
            $ErrorActionPreference = 'Continue'
            & kaggle datasets version -p $DatasetDir -m "ByteMe Phase 2 artifacts ($(Get-Date -Format 'yyyy-MM-dd HH:mm'))" 2>&1 | Write-Output
            $dsCmdExit = $LASTEXITCODE
            $ErrorActionPreference = $prevPref
            if ($dsCmdExit -ne 0) { throw "kaggle datasets version failed (exit=$dsCmdExit)." }
        } else {
            Write-Output "[DATASET] Creating new private dataset: $datasetRef..."
            $ErrorActionPreference = 'Continue'
            & kaggle datasets create -p $DatasetDir 2>&1 | Write-Output
            $dsCmdExit = $LASTEXITCODE
            $ErrorActionPreference = $prevPref
            if ($dsCmdExit -ne 0) { throw "kaggle datasets create failed (exit=$dsCmdExit)." }
        }

        $dsDeadline = (Get-Date).AddSeconds(300)
        $dsReady = $false
        while ((Get-Date) -lt $dsDeadline) {
            $ErrorActionPreference = 'Continue'
            $st = (& kaggle datasets status $datasetRef 2>&1 | Out-String).Trim()
            $ErrorActionPreference = $prevPref
            Write-Output "[DATASET] status: $st"
            if ($st -match 'ready') {
                $dsReady = $true
                break
            }
            if ($st -match 'error') {
                throw "Dataset $datasetRef reported error: $st"
            }
            Start-Sleep -Seconds 5
        }
        if (-not $dsReady) {
            throw "Timed out waiting for dataset $datasetRef to become ready."
        }
    }

    if ($RunNotebook) {
        $srcNb = Join-Path $RepoRoot 'kaggle\script\byteme_kaggle_benchmark.ipynb'
        if (-not (Test-Path $srcNb)) {
            throw "Source notebook not found: $srcNb"
        }

        if (Test-Path $StagingDir) {
            Get-ChildItem -Path $StagingDir -Force | Remove-Item -Recurse -Force
        } else {
            New-Item -ItemType Directory -Path $StagingDir -Force | Out-Null
        }

        $nbText = [System.IO.File]::ReadAllText($srcNb, $Utf8NoBom)
        $patchedNb = $nbText.Replace('K6_PROFILE = \"full\"', "K6_PROFILE = \`"$Profile\`"")
        Write-Utf8NoBom -Path (Join-Path $StagingDir 'byteme_kaggle_benchmark.ipynb') -Content $patchedNb

        $kernelRef = "$kaggleUser/$KernelSlug"
        $datasetRef = "$kaggleUser/$DatasetSlug"
        $kernelMeta = [ordered]@{
            id                  = $kernelRef
            title               = 'ByteMe Phase 2 CPU Benchmark'
            code_file           = 'byteme_kaggle_benchmark.ipynb'
            language            = 'python'
            kernel_type         = 'notebook'
            is_private          = $true
            enable_gpu          = $false
            enable_tpu          = $false
            enable_internet     = $true
            dataset_sources     = @($datasetRef)
            competition_sources = @()
            kernel_sources      = @()
            model_sources       = @()
        }
        Write-Utf8NoBom -Path (Join-Path $StagingDir 'kernel-metadata.json') -Content ($kernelMeta | ConvertTo-Json -Depth 4)

        Write-Output "[KERNEL] Pushing notebook $kernelRef (PROFILE=$Profile)..."
        $prevPref = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $pushOut = (& kaggle kernels push -p $StagingDir 2>&1 | Out-String)
        $pushExit = $LASTEXITCODE
        $ErrorActionPreference = $prevPref
        Write-Output $pushOut.Trim()
        if ($pushExit -ne 0) { throw "kaggle kernels push failed (exit=$pushExit)." }
        if ($pushOut -match 'kaggle\.com/code/([^/\s]+/[^/\s]+)') {
            $kernelRef = $Matches[1]
        }

        $kDeadline = (Get-Date).AddSeconds($WaitTimeoutSeconds)
        $finalStatus = ''
        while ((Get-Date) -lt $kDeadline) {
            Start-Sleep -Seconds 15
            $ErrorActionPreference = 'Continue'
            $kst = (& kaggle kernels status $kernelRef 2>&1 | Out-String).Trim()
            $ErrorActionPreference = $prevPref
            Write-Output "[KERNEL $(Get-Date -Format 'HH:mm:ss')] $kst"
            if ($kst -match 'COMPLETE') {
                $finalStatus = 'COMPLETE'
                break
            }
            if ($kst -match 'ERROR|CANCEL') {
                $finalStatus = $kst
                break
            }
        }

        if ($finalStatus -ne 'COMPLETE') {
            Write-Output '[KERNEL] Fetching logs on failure/timeout...'
            $ErrorActionPreference = 'Continue'
            & kaggle kernels logs $kernelRef 2>&1 | Write-Output
            $ErrorActionPreference = $prevPref
            throw "Notebook $kernelRef did not complete successfully: $finalStatus"
        }

        if (-not (Test-Path $ResolvedOutputDir)) {
            New-Item -ItemType Directory -Path $ResolvedOutputDir -Force | Out-Null
        }
        $ErrorActionPreference = 'Continue'
        & kaggle kernels output $kernelRef -p $ResolvedOutputDir 2>&1 | Write-Output
        $outExit = $LASTEXITCODE
        $ErrorActionPreference = $prevPref
        if ($outExit -ne 0) { throw "Downloading output for $kernelRef failed (exit=$outExit)." }
        Write-Output "[KERNEL] Downloaded all outputs to $ResolvedOutputDir"
    }
}
finally {
    Pop-Location
}
