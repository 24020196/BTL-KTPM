<#
.SYNOPSIS
    Build both versions (Phase 1 baseline and current Phase 2), upload them as a private
    Kaggle dataset and run the comparison notebook.
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Build -Upload -Run
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File kaggle\compare\deploy.ps1 -Run -Experiment e1 -LoadProfile full -Reps 3
#>
[CmdletBinding()]
param(
    [switch]$Build,
    [switch]$Upload,
    [switch]$Run,
    [string]$Experiment = 'e1',
    [ValidateSet('smoke', 'full')]
    [string]$LoadProfile = 'smoke',
    [int]$Reps = 1,
    [string]$BaselineCommit = 'be5eb8a',
    [int]$WaitTimeoutSeconds = 3600
)

# 'Continue' because Windows PowerShell 5.1 turns any stderr line of a native command into
# a terminating error under 'Stop'. Exit codes are checked explicitly instead.
$ErrorActionPreference = 'Continue'
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$DatasetDir = Join-Path $RepoRoot '.local\compare-dataset'
$KernelDir = Join-Path $RepoRoot '.local\compare-kernel'
$BaselineDir = Join-Path $RepoRoot '.local\compare-baseline'
$OutputDir = Join-Path $RepoRoot ".local\compare-output\$Experiment-$LoadProfile"
$Utf8NoBom = New-Object System.Text.UTF8Encoding($false)

function Assert-Success {
    param([string]$Step)
    if ($LASTEXITCODE -ne 0) { throw "$Step failed (exit=$LASTEXITCODE)." }
}

function New-EmptyDirectory {
    param([string]$Path)
    if (Test-Path $Path) { Remove-Item -Path $Path -Recurse -Force -ErrorAction Stop }
    New-Item -ItemType Directory -Path $Path -Force -ErrorAction Stop | Out-Null
}

function Use-Jdk21 {
    $patterns = @($env:JAVA_HOME, "$env:USERPROFILE\.jdks\*21*", 'C:\Program Files\Java\jdk-21*',
        'C:\Program Files\Eclipse Adoptium\jdk-21*') | Where-Object { $_ }
    foreach ($dir in (Get-Item -Path $patterns -ErrorAction SilentlyContinue)) {
        $javac = Join-Path $dir.FullName 'bin\javac.exe'
        if ((Test-Path $javac) -and ((& $javac -version | Out-String) -match 'javac 21')) {
            $env:JAVA_HOME = $dir.FullName
            return
        }
    }
    throw 'JDK 21 not found. Install JDK 21 or set JAVA_HOME.'
}

function Connect-Kaggle {
    $venv = Join-Path $RepoRoot '.local\kaggle-venv\Scripts'
    if (Test-Path $venv) { $env:PATH = "$venv;$env:PATH" }
    $env:PYTHONUTF8 = '1'
    if (-not $env:KAGGLE_API_TOKEN) {
        $line = Get-Content (Join-Path $RepoRoot '.env') -ErrorAction Stop |
            Where-Object { $_ -match '^KAGGLE_API_TOKEN=' } | Select-Object -First 1
        if (-not $line) { throw 'KAGGLE_API_TOKEN not found in .env.' }
        $env:KAGGLE_API_TOKEN = ($line -replace '^KAGGLE_API_TOKEN=', '').Trim()
    }
    $user = (& python -c "from kaggle.api.kaggle_api_extended import KaggleApi; a = KaggleApi(); a.authenticate(); print(a.get_config_value('username'))" | Out-String).Trim()
    Assert-Success 'Kaggle authentication'
    return $user
}

if (-not ($Build -or $Upload -or $Run)) {
    Write-Output 'Specify at least one of: -Build, -Upload, -Run.'
    exit 0
}

if ($Build) {
    Use-Jdk21
    Push-Location $RepoRoot
    try {
        New-EmptyDirectory $BaselineDir
        New-EmptyDirectory $DatasetDir
        $archive = Join-Path $RepoRoot '.local\compare-baseline.zip'

        Write-Output "[BUILD] Phase 1 baseline ($BaselineCommit)..."
        & git archive --format=zip -o $archive $BaselineCommit
        Assert-Success 'git archive'
        Expand-Archive -Path $archive -DestinationPath $BaselineDir -Force -ErrorAction Stop
        Remove-Item $archive
        Push-Location $BaselineDir
        & .\mvnw.cmd -B -q -DskipTests package
        $code = $LASTEXITCODE
        Pop-Location
        if ($code -ne 0) { throw "Phase 1 build failed (exit=$code)." }

        Write-Output '[BUILD] Phase 2 backend and gatekeeper...'
        & .\mvnw.cmd -B -q -DskipTests package
        Assert-Success 'Phase 2 backend build'
        & .\mvnw.cmd -B -q -f gatekeeper/pom.xml -DskipTests package
        Assert-Success 'Gatekeeper build'

        $files = @{
            "$BaselineDir\target\application.jar"            = 'app-phase1.jar'
            "$BaselineDir\src\main\resources\db\schema.sql"  = 'schema-phase1.sql'
            'target\application.jar'                         = 'app-phase2.jar'
            'src\main\resources\db\schema.sql'               = 'schema-phase2.sql'
            'gatekeeper\target\gatekeeper.jar'               = 'gatekeeper.jar'
            'src\main\resources\db\seed.sql'                 = 'seed.sql'
            'kaggle\compare\harness.py'                      = 'harness.py'
            'kaggle\compare\run.py'                          = 'run.py'
            'kaggle\compare\k6-phase1.js'                    = 'k6-phase1.js'
            'kaggle\compare\k6-phase1-run.js'                = 'k6-phase1-run.js'
            'kaggle\compare\k6-warmup.js'                    = 'k6-warmup.js'
            'kaggle\compare\e3.py'                           = 'e3.py'
            'kaggle\compare\k6-e3-cache.js'                  = 'k6-e3-cache.js'
            'kaggle\compare\e5.py'                           = 'e5.py'
            'kaggle\compare\k6-e5-step.js'                   = 'k6-e5-step.js'
            'kaggle\compare\e2.py'                           = 'e2.py'
            'kaggle\compare\e4.py'                           = 'e4.py'
            'kaggle\compare\k6-e4-storm.js'                  = 'k6-e4-storm.js'
            'kaggle\compare\e6.py'                           = 'e6.py'
            'kaggle\compare\k6-e6-overhead.js'               = 'k6-e6-overhead.js'
        }
        foreach ($source in $files.Keys) {
            Copy-Item -Path $source -Destination (Join-Path $DatasetDir $files[$source]) -ErrorAction Stop
        }

        $commit = (& git rev-parse --short HEAD | Out-String).Trim()
        if (& git status --porcelain -- src gatekeeper/src pom.xml gatekeeper/pom.xml) { $commit = "$commit-modified" }
        $info = [ordered]@{ phase1_commit = $BaselineCommit; phase2_commit = $commit; built_at = (Get-Date -Format 'yyyy-MM-dd HH:mm') }
        [System.IO.File]::WriteAllText((Join-Path $DatasetDir 'build-info.json'), ($info | ConvertTo-Json), $Utf8NoBom)
        Write-Output "[BUILD] Done: $DatasetDir (phase1=$BaselineCommit, phase2=$commit)"
    }
    finally { Pop-Location }
}

if (-not ($Upload -or $Run)) { exit 0 }

$user = Connect-Kaggle
$datasetRef = "$user/byteme-compare"
Write-Output "[AUTH] Kaggle user: $user"

if ($Upload) {
    $meta = [ordered]@{ title = 'ByteMe Compare'; id = $datasetRef; licenses = @([ordered]@{ name = 'CC0-1.0' }) }
    [System.IO.File]::WriteAllText((Join-Path $DatasetDir 'dataset-metadata.json'), ($meta | ConvertTo-Json -Depth 4), $Utf8NoBom)

    & kaggle datasets status $datasetRef | Out-Null
    if ($LASTEXITCODE -eq 0) {
        & kaggle datasets version -p $DatasetDir -m "build $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
    }
    else {
        & kaggle datasets create -p $DatasetDir
    }
    Assert-Success 'Dataset upload'

    # Kaggle needs a moment to register the upload; a status call can fail right after it.
    $deadline = (Get-Date).AddSeconds(600)
    do {
        Start-Sleep -Seconds 20
        $status = (& kaggle datasets status $datasetRef | Out-String).Trim()
        Write-Output "[DATASET] $status"
    } until ($status -match 'ready' -or (Get-Date) -gt $deadline)
    if ($status -notmatch 'ready') { throw "Dataset $datasetRef is not ready." }
}

if ($Run) {
    New-EmptyDirectory $KernelDir
    $notebook = [System.IO.File]::ReadAllText((Join-Path $PSScriptRoot 'compare.ipynb'), $Utf8NoBom)
    $notebook = $notebook -replace 'EXPERIMENT = \\"\w+\\"', "EXPERIMENT = \`"$Experiment\`""
    $notebook = $notebook -replace 'PROFILE = \\"\w+\\"', "PROFILE = \`"$LoadProfile\`""
    $notebook = $notebook -replace 'REPS = \d+', "REPS = $Reps"
    [System.IO.File]::WriteAllText((Join-Path $KernelDir 'compare.ipynb'), $notebook, $Utf8NoBom)

    $kernelRef = "$user/byteme-compare-run"
    $meta = [ordered]@{
        id = $kernelRef; title = 'ByteMe Compare Run'; code_file = 'compare.ipynb'
        language = 'python'; kernel_type = 'notebook'; is_private = $true
        enable_gpu = $false; enable_internet = $true; dataset_sources = @($datasetRef)
    }
    [System.IO.File]::WriteAllText((Join-Path $KernelDir 'kernel-metadata.json'), ($meta | ConvertTo-Json -Depth 4), $Utf8NoBom)

    Write-Output "[KERNEL] Push $kernelRef (experiment=$Experiment, profile=$LoadProfile, reps=$Reps)"
    & kaggle kernels push -p $KernelDir
    Assert-Success 'Kernel push'

    $deadline = (Get-Date).AddSeconds($WaitTimeoutSeconds)
    do {
        Start-Sleep -Seconds 30
        $status = (& kaggle kernels status $kernelRef | Out-String).Trim()
        Write-Output "[KERNEL $(Get-Date -Format 'HH:mm:ss')] $status"
    } until ($status -match 'COMPLETE|ERROR|CANCEL' -or (Get-Date) -gt $deadline)

    New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
    & kaggle kernels output $kernelRef -p $OutputDir
    if ($status -notmatch 'COMPLETE') {
        & kaggle kernels logs $kernelRef
        throw "Notebook did not complete: $status"
    }
    Write-Output "[KERNEL] Outputs saved to $OutputDir"
}
