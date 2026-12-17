[CmdletBinding()]
param(
    [string]$JdkBin = "C:\Program Files\Java\jdk-27.0.1.1\bin",
    [string]$AppName = "ChatClient",
    [string]$AppVersion = "1.0.0",
    [string]$Vendor = "muddy",
    [string]$MainClass = "com.chatplication.client.ChatGuiClient"
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$ProjectRoot = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }

$JavaSrcRoot = Join-Path $ProjectRoot "src\main\java"
$ClientDir   = Join-Path $JavaSrcRoot "com\chatplication\client"
$CommonDir   = Join-Path $JavaSrcRoot "com\chatplication\common"

$WorkDir     = Join-Path $ProjectRoot "build_client_tmp"
$ClassesDir  = Join-Path $WorkDir "classes"
$InputDir    = Join-Path $WorkDir "input"
$OutputDir   = Join-Path $ProjectRoot "dist_client"
$BundleDir   = Join-Path $OutputDir $AppName
$JarPath     = Join-Path $InputDir "$AppName.jar"
$Manifest    = Join-Path $WorkDir "manifest.mf"

if (-not (Test-Path $JdkBin)) {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\javac.exe"))) {
        $JdkBin = Join-Path $env:JAVA_HOME "bin"
    } elseif (Get-Command javac -ErrorAction SilentlyContinue) {
        $JdkBin = Split-Path (Get-Command javac).Source -Parent
    }
}

$Javac    = Join-Path $JdkBin "javac"
$JarTool  = Join-Path $JdkBin "jar"
$Jpackage = Join-Path $JdkBin "jpackage"

foreach ($tool in @($Javac, $JarTool, $Jpackage)) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "Required JDK tool not found: '$tool'. Check -JdkBin or JAVA_HOME."
    }
}

foreach ($dir in @($ClientDir, $CommonDir)) {
    if (-not (Test-Path $dir)) {
        throw "Source directory not found: $dir"
    }
}

function Stop-LockedAppProcesses {
    param(
        [string]$Name,
        [string]$LockedFolder
    )

    Write-Host "[0/3] Checking for running $Name or Java processes locking $LockedFolder..." -ForegroundColor Yellow

    Get-Process -Name $Name -ErrorAction SilentlyContinue | ForEach-Object {
        Stop-Process -Id $_.Id -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped process '$($_.ProcessName)' (PID $($_.Id))." -ForegroundColor DarkYellow
    }

    $normalizedFolder = $LockedFolder.ToLowerInvariant()
    $javaProcs = try {
        Get-CimInstance Win32_Process -ErrorAction Stop | Where-Object {
            $_.Name -in @("java.exe", "javaw.exe", "$Name.exe") -and (
                ($_.ExecutablePath -and $_.ExecutablePath.ToLowerInvariant().StartsWith($normalizedFolder)) -or
                ($_.CommandLine -and $_.CommandLine.ToLowerInvariant().Contains($normalizedFolder)) -or
                ($_.CommandLine -and $_.CommandLine.ToLowerInvariant().Contains("chatclient.jar"))
            )
        }
    }
    catch {
        @()
    }

    foreach ($proc in $javaProcs) {
        Stop-Process -Id $proc.ProcessId -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped locking process '$($proc.Name)' (PID $($proc.ProcessId))." -ForegroundColor DarkYellow
    }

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

try {
    # Collect only common + client .java files (excludes server/)
    $JavaFiles = @(
        Get-ChildItem -Path $CommonDir -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
        Get-ChildItem -Path $ClientDir -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
    )

    if ($JavaFiles.Count -eq 0) {
        throw "No .java files found in $CommonDir or $ClientDir."
    }

    Write-Host "[1/3] Compiling $($JavaFiles.Count) Java source files (common + client)..." -ForegroundColor Cyan
    & $Javac -encoding UTF-8 -d $ClassesDir @JavaFiles
    if ($LASTEXITCODE -ne 0) {
        throw "javac failed with exit code $LASTEXITCODE."
    }

    Write-Host "[2/3] Creating executable JAR..." -ForegroundColor Cyan
    "Main-Class: $MainClass" | Set-Content -Path $Manifest -Encoding ASCII
    & $JarTool cfm $JarPath $Manifest -C $ClassesDir .
    if ($LASTEXITCODE -ne 0) {
        throw "jar failed with exit code $LASTEXITCODE."
    }

    Write-Host "[3/3] Packaging GUI ChatClient.exe with jpackage..." -ForegroundColor Cyan
    $jpackageArgs = @(
        "--type", "app-image",
        "--name", $AppName,
        "--app-version", $AppVersion,
        "--vendor", $Vendor,
        "--input", $InputDir,
        "--main-jar", "$AppName.jar",
        "--main-class", $MainClass,
        "--add-modules", "java.base,java.desktop",
        "--dest", $OutputDir
    )

    & $Jpackage @jpackageArgs
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage failed with exit code $LASTEXITCODE."
    }
}
finally {
    Remove-FolderSafely -PathToRemove $WorkDir
}

$ExePath = Join-Path $BundleDir "$AppName.exe"
Write-Host "Done! GUI client bundle created at: $BundleDir" -ForegroundColor Green
Write-Host "Executable: $ExePath" -ForegroundColor Green