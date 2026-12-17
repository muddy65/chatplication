[CmdletBinding()]
param(
    [string]$JdkBin = "C:\Program Files\Java\jdk-27.0.1.1\bin",
    [string]$AppName = "ChatClient",
    [string]$AppVersion = "1.0.0",
    [string]$Vendor = "muddy"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ProjectRoot = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }

$SrcDir     = Join-Path $ProjectRoot "src"
$ClientJava = Join-Path $SrcDir "ChatClient.java"
$WorkDir    = Join-Path $ProjectRoot "build_client_tmp"
$ClassesDir = Join-Path $WorkDir "classes"
$InputDir   = Join-Path $WorkDir "input"
$OutputDir  = Join-Path $ProjectRoot "dist_client"
$BundleDir  = Join-Path $OutputDir $AppName
$JarPath    = Join-Path $InputDir "$AppName.jar"
$Manifest   = Join-Path $WorkDir "manifest.mf"

$Javac    = Join-Path $JdkBin "javac"
$JarTool  = Join-Path $JdkBin "jar"
$Jpackage = Join-Path $JdkBin "jpackage"

foreach ($tool in @($Javac, $JarTool, $Jpackage)) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Required JDK tool not found using prefix '$tool'. Check -JdkBin."
    }
}

if (-not (Test-Path $ClientJava)) {
    throw "ChatClient.java not found at: $ClientJava"
}

function Stop-LockedAppProcesses {
    param(
        [string]$Name,
        [string]$LockedFolder
    )

    Write-Host "[0/3] Checking for running $Name or Java processes locking $LockedFolder..." -ForegroundColor Yellow

    # 1. Stop any process named ChatClient (or ChatClient.exe)
    Get-Process -Name $Name -ErrorAction SilentlyContinue | ForEach-Object {
        Stop-Process -Id $_.Id -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped process '$($_.ProcessName)' (PID $($_.Id))." -ForegroundColor DarkYellow
    }

    # 2. Stop any java/javaw process running from the bundled runtime or referencing ChatClient.jar / LockedFolder
    $normalizedFolder = $LockedFolder.ToLowerInvariant()
    $javaProcs = Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object {
        $_.Name -in @("java.exe", "javaw.exe", "$Name.exe") -and (
            ($_.ExecutablePath -and $_.ExecutablePath.ToLowerInvariant().StartsWith($normalizedFolder)) -or
            ($_.CommandLine -and $_.CommandLine.ToLowerInvariant().Contains($normalizedFolder)) -or
            ($_.CommandLine -and $_.CommandLine.ToLowerInvariant().Contains("chatclient.jar"))
        )
    }

    foreach ($proc in $javaProcs) {
        Stop-Process -Id $proc.ProcessId -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped locking process '$($proc.Name)' (PID $($proc.ProcessId))." -ForegroundColor DarkYellow
    }

    # Brief pause so Windows releases file handles before deletion
    Start-Sleep -Milliseconds 400
}

function Remove-FolderSafely {
    param([string]$PathToRemove)

    if (-not (Test-Path $PathToRemove)) {
        return
    }

    for ($attempt = 1; $attempt -le 3; $attempt++) {
        try {
            Remove-Item -LiteralPath $PathToRemove -Recurse -Force -ErrorAction Stop
            return
        }
        catch {
            if ($attempt -eq 3) {
                throw "Failed to delete '$PathToRemove' after 3 attempts: $($_.Exception.Message)"
            }
            Start-Sleep -Milliseconds 500
        }
    }
}

Stop-LockedAppProcesses -Name $AppName -LockedFolder $BundleDir

Remove-FolderSafely -PathToRemove $WorkDir
Remove-FolderSafely -PathToRemove $OutputDir

New-Item -ItemType Directory -Path $ClassesDir, $InputDir, $OutputDir -Force | Out-Null

Write-Host "[1/3] Compiling ChatClient.java..." -ForegroundColor Cyan
& $Javac -encoding UTF-8 -d $ClassesDir $ClientJava

Write-Host "[2/3] Creating executable JAR..." -ForegroundColor Cyan
"Main-Class: ChatClient" | Set-Content -Path $Manifest -Encoding ASCII
& $JarTool cfm $JarPath $Manifest -C $ClassesDir .

Write-Host "[3/3] Packaging console ChatClient.exe with jpackage..." -ForegroundColor Cyan
$jpackageArgs = @(
    "--type", "app-image",
    "--name", $AppName,
    "--app-version", $AppVersion,
    "--vendor", $Vendor,
    "--input", $InputDir,
    "--main-jar", "$AppName.jar",
    "--main-class", "ChatClient",
    "--add-modules", "java.base",
    "--win-console",
    "--dest", $OutputDir
)

& $Jpackage @jpackageArgs

Remove-FolderSafely -PathToRemove $WorkDir

$ExePath = Join-Path $BundleDir "$AppName.exe"
Write-Host "Done! Console client bundle created at: $BundleDir" -ForegroundColor Green
Write-Host "Executable: $ExePath" -ForegroundColor Green