[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("base", "v1_cache", "v2_cqrs")]
    [string]$Round,

    [ValidateSet("full", "smoke")]
    [string]$Profile = "full",

    [switch]$Push,
    [switch]$Wait,
    [switch]$ExportOnly,
    [string]$SourceDir,
    [string]$KernelSlug,
    [string]$ResultsRoot,
    [int]$PollIntervalSeconds = 20,
    [int]$TimeoutMinutes = 30
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$phase2Dir = Split-Path -Parent $scriptDir
$kernelDir = Join-Path $phase2Dir "kernel"
$notebookPath = Join-Path $kernelDir "benchmark_runner.ipynb"
$metadataPath = Join-Path $kernelDir "kernel-metadata.json"

if ([string]::IsNullOrWhiteSpace($ResultsRoot)) {
    $ResultsRoot = Join-Path $phase2Dir "results\tn2"
}

[System.Environment]::SetEnvironmentVariable("KAGGLE_USERNAME", $null, "Process")
[System.Environment]::SetEnvironmentVariable("KAGGLE_KEY", $null, "Process")
$envFile = Join-Path $phase2Dir ".env"
if (Test-Path -LiteralPath $envFile) {
    foreach ($rawLine in [System.IO.File]::ReadAllLines($envFile)) {
        $line = $rawLine.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) { continue }
        $eqIdx = $line.IndexOf("=")
        if ($eqIdx -lt 1) { continue }
        $k = $line.Substring(0, $eqIdx).Trim()
        if ($k -ne "KAGGLE_API_TOKEN") { continue }
        $v = $line.Substring($eqIdx + 1).Trim().Trim('"').Trim("'")
        if (-not [string]::IsNullOrWhiteSpace($v)) {
            [System.Environment]::SetEnvironmentVariable("KAGGLE_API_TOKEN", $v, "Process")
        }
    }
}

if ($Push -and ($ExportOnly -or -not [string]::IsNullOrWhiteSpace($SourceDir))) {
    throw "Cannot combine -Push with -ExportOnly or -SourceDir."
}
if ($Wait -and -not [string]::IsNullOrWhiteSpace($SourceDir)) {
    throw "Cannot combine -Wait with -SourceDir."
}

$roundJarMap = @{
    "base"     = "tn2/application-v0-base.jar"
    "v1_cache" = "tn2/application-v1-cache.jar"
    "v2_cqrs"  = "tn2/application-v2-cqrs.jar"
}

if ([string]::IsNullOrWhiteSpace($KernelSlug)) {
    if (-not (Test-Path -LiteralPath $metadataPath)) {
        throw "Kernel metadata file not found: $metadataPath"
    }
    $metadata = Get-Content -LiteralPath $metadataPath -Raw -Encoding UTF8 | ConvertFrom-Json
    $KernelSlug = [string]$metadata.id
    if ([string]::IsNullOrWhiteSpace($KernelSlug)) {
        throw "Missing 'id' in $metadataPath"
    }
}

$needsKaggleCli = $Push -or $Wait -or ([string]::IsNullOrWhiteSpace($SourceDir) -and (-not $Push -or $Wait))
if ($needsKaggleCli) {
    if (-not (Get-Command kaggle -ErrorAction SilentlyContinue)) {
        throw "'kaggle' CLI not found in PATH. Install Kaggle CLI or pass -SourceDir for local export."
    }
}

function Set-NotebookRoundConfig {
    param(
        [string]$NotebookFile,
        [string]$TargetRound,
        [string]$TargetProfile
    )

    if (-not (Test-Path -LiteralPath $NotebookFile)) {
        throw "Notebook not found: $NotebookFile"
    }
    $pythonCmd = Get-Command python -ErrorAction SilentlyContinue
    if (-not $pythonCmd) {
        $pythonCmd = Get-Command python3 -ErrorAction SilentlyContinue
    }
    if (-not $pythonCmd) {
        throw "Python ('python' or 'python3') is required to update notebook configuration."
    }

    $pyScript = @'
import json
import pathlib
import re
import sys

nb_path = pathlib.Path(sys.argv[1])
target_round = sys.argv[2]
target_profile = sys.argv[3]

nb = json.loads(nb_path.read_text(encoding="utf-8"))
updated_round = False
updated_profile = False
updated_experiment = False

for cell in nb.get("cells", []):
    if cell.get("id") != "code-0-config":
        continue
    new_source = []
    for line in cell.get("source", []):
        if "TN2_ROUND = os.environ.get(" in line:
            line = re.sub(
                r'(TN2_ROUND\s*=\s*os\.environ\.get\("BYTEME_TN2_ROUND",\s*")[^"]+("\))',
                rf'\g<1>{target_round}\g<2>',
                line,
            )
            updated_round = True
        elif "TN2_PROFILE = os.environ.get(" in line:
            line = re.sub(
                r'(TN2_PROFILE\s*=\s*os\.environ\.get\("BYTEME_TN2_PROFILE",\s*")[^"]+("\))',
                rf'\g<1>{target_profile}\g<2>',
                line,
            )
            updated_profile = True
        elif "BYTEME_EXPERIMENT" in line and "EXPERIMENT = os.environ.get(" in line:
            line = re.sub(
                r'(EXPERIMENT\s*=\s*os\.environ\.get\("BYTEME_EXPERIMENT",\s*")[^"]+("\))',
                r'\g<1>TN2\g<2>',
                line,
            )
            updated_experiment = True
        new_source.append(line)
    cell["source"] = new_source

if not (updated_round and updated_profile and updated_experiment):
    raise RuntimeError(f"Failed to update code-0-config defaults (round={updated_round}, profile={updated_profile}, experiment={updated_experiment})")

nb_path.write_text(json.dumps(nb, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
'@

    $pyScript | & $pythonCmd.Source "-" $NotebookFile $TargetRound $TargetProfile
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to update notebook defaults in $NotebookFile (exit code $LASTEXITCODE)"
    }
}

function Resolve-RoundOutputDirectory {
    param(
        [string]$BaseDir,
        [string]$TargetRound
    )

    $candidates = @(
        (Join-Path $BaseDir "artifacts\tn2\$TargetRound"),
        (Join-Path $BaseDir "tn2\$TargetRound"),
        (Join-Path $BaseDir $TargetRound),
        $BaseDir
    )
    foreach ($candidate in $candidates) {
        $probe = Join-Path $candidate "run_result.json"
        if (Test-Path -LiteralPath $probe) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }
    throw "Could not find run_result.json for round '$TargetRound' under '$BaseDir'."
}

Write-Host "[TN2] Round='$Round' (JAR=$($roundJarMap[$Round])) | Profile='$Profile' | Kernel='$KernelSlug'"

if ($Push) {
    Write-Host "[STEP] Updating notebook defaults in $notebookPath ..."
    Set-NotebookRoundConfig -NotebookFile $notebookPath -TargetRound $Round -TargetProfile $Profile

    Write-Host "[STEP] Pushing notebook to Kaggle ($KernelSlug) ..."
    try {
        & kaggle kernels push -p $kernelDir
        if ($LASTEXITCODE -ne 0) {
            throw "kaggle kernels push failed with exit code $LASTEXITCODE"
        }
    }
    finally {
        # Keep the shared notebook defaulting to TN1 in the working tree so run-tn1-round.ps1 is not affected.
        $pythonCmd = Get-Command python -ErrorAction SilentlyContinue
        if (-not $pythonCmd) { $pythonCmd = Get-Command python3 -ErrorAction SilentlyContinue }
        if ($pythonCmd) {
            $resetScript = @'
import pathlib, re, sys
p = pathlib.Path(sys.argv[1])
text = p.read_text(encoding="utf-8")
text = re.sub(r'(EXPERIMENT\s*=\s*os\.environ\.get\(\\"BYTEME_EXPERIMENT\\",\s*\\")TN2(\\"\))', r'\g<1>TN1\g<2>', text)
p.write_text(text, encoding="utf-8")
'@
            $resetScript | & $pythonCmd.Source "-" $notebookPath
        }
    }
}

if ($Wait) {
    Write-Host "[STEP] Waiting for Kaggle kernel '$KernelSlug' (timeout=${TimeoutMinutes}m, poll=${PollIntervalSeconds}s) ..."
    $deadline = (Get-Date).AddMinutes($TimeoutMinutes)
    while ($true) {
        $statusLines = & kaggle kernels status $KernelSlug 2>&1
        $statusExit = $LASTEXITCODE
        $statusText = ($statusLines | Out-String).Trim()
        Write-Host "  [STATUS] $statusText"

        if ($statusExit -ne 0) {
            throw "kaggle kernels status failed (exit $statusExit): $statusText"
        }
        if ($statusText -match '(?i)\bcomplete\b|KernelWorkerStatus\.COMPLETE') {
            break
        }
        if ($statusText -match '(?i)\berror\b|\bcancel|KernelWorkerStatus\.(ERROR|CANCEL)') {
            throw "Kaggle kernel execution did not complete cleanly: $statusText"
        }
        if ((Get-Date) -ge $deadline) {
            throw "Timed out waiting for Kaggle kernel '$KernelSlug' after $TimeoutMinutes minutes."
        }
        Start-Sleep -Seconds $PollIntervalSeconds
    }
}

$shouldExport = (-not $Push) -or $Wait -or $ExportOnly -or (-not [string]::IsNullOrWhiteSpace($SourceDir))
if (-not $shouldExport) {
    Write-Host ""
    Write-Host "[DONE] Kernel pushed for round '$Round' ($($roundJarMap[$Round])). Wait for completion, then run:"
    Write-Host "  .\phase2-benchmark\scripts\run-tn2-round.ps1 -Round $Round -ExportOnly"
    return
}

$tempDownloadDir = $null
try {
    $searchRoot = $null
    if (-not [string]::IsNullOrWhiteSpace($SourceDir)) {
        if (-not (Test-Path -LiteralPath $SourceDir)) {
            throw "Source directory not found: $SourceDir"
        }
        $searchRoot = (Resolve-Path -LiteralPath $SourceDir).Path
        Write-Host "[STEP] Reading TN2 artifacts from local SourceDir: $searchRoot"
    }
    else {
        $tempDownloadDir = Join-Path ([System.IO.Path]::GetTempPath()) ("byteme-tn2-out-" + [System.Guid]::NewGuid().ToString("N"))
        New-Item -ItemType Directory -Path $tempDownloadDir -Force | Out-Null
        Write-Host "[STEP] Downloading Kaggle kernel output for '$KernelSlug' ..."
        & kaggle kernels output $KernelSlug -p $tempDownloadDir
        if ($LASTEXITCODE -ne 0) {
            throw "kaggle kernels output failed with exit code $LASTEXITCODE"
        }
        $searchRoot = $tempDownloadDir
    }

    $roundSourceDir = Resolve-RoundOutputDirectory -BaseDir $searchRoot -TargetRound $Round
    $runResultFile = Join-Path $roundSourceDir "run_result.json"
    $runResult = Get-Content -LiteralPath $runResultFile -Raw -Encoding UTF8 | ConvertFrom-Json
    $actualRound = [string]$runResult.round
    if ($actualRound -ne $Round) {
        throw "Round mismatch: expected '$Round', but '$runResultFile' reports round='$actualRound'."
    }

    $destRoundDir = Join-Path $ResultsRoot $Round
    New-Item -ItemType Directory -Path $destRoundDir -Force | Out-Null

    $requiredFiles = @("run_result.json", "http_metrics.json")
    $optionalAnalysisFiles = @("baseline_state.json", "post_state.json", "telemetry_samples.json", "env_readiness.json")
    $allAnalysisFiles = $requiredFiles + $optionalAnalysisFiles

    foreach ($req in $requiredFiles) {
        $srcReq = Join-Path $roundSourceDir $req
        if (-not (Test-Path -LiteralPath $srcReq)) {
            throw "Missing required analysis JSON file '$req' in $roundSourceDir"
        }
    }

    $exportedRecords = @()
    foreach ($fileName in $allAnalysisFiles) {
        $srcFile = Join-Path $roundSourceDir $fileName
        if (-not (Test-Path -LiteralPath $srcFile)) {
            Write-Warning "Optional analysis JSON file '$fileName' not found in $roundSourceDir; skipping."
            continue
        }
        $dstFile = Join-Path $destRoundDir $fileName
        Copy-Item -LiteralPath $srcFile -Destination $dstFile -Force
        $item = Get-Item -LiteralPath $dstFile
        $exportedRecords += [PSCustomObject]@{
            File      = $fileName
            SizeBytes = $item.Length
            Path      = $item.FullName
        }
    }

    Write-Host ""
    Write-Host "[OK] Exported TN2 analysis JSON files for round '$Round' to: $destRoundDir"
    $exportedRecords | Format-Table -AutoSize
}
finally {
    if ($tempDownloadDir -and (Test-Path -LiteralPath $tempDownloadDir)) {
        Remove-Item -LiteralPath $tempDownloadDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}
