# Installs the built .msi without questions, starts the program and takes pictures of its screens.
# Usage: ci/desktop-windows.ps1 <file.msi> <folder for pictures>
param([string]$Msi, [string]$Shots)
$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force $Shots | Out-Null
$Shots = (Resolve-Path $Shots).Path
$Msi = (Resolve-Path $Msi).Path

$log = Join-Path $Shots "install.log"
$setup = Start-Process msiexec -ArgumentList "/i `"$Msi`" /qn /l*v `"$log`"" -Wait -PassThru
if ($setup.ExitCode -ne 0) { Get-Content $log -Tail 60; throw "The installer failed with code $($setup.ExitCode)" }

$places = @("$env:LOCALAPPDATA\Social Link", "$env:LOCALAPPDATA\Programs\Social Link", "$env:ProgramFiles\Social Link")
$folder = $places | Where-Object { Test-Path "$_\Social Link.exe" } | Select-Object -First 1
if (-not $folder) { throw "The program was not found after installing. Looked in: $($places -join ', ')" }
$program = "$folder\Social Link.exe"
Write-Host "Installed: $program"
$menu = Get-ChildItem "$env:APPDATA\Microsoft\Windows\Start Menu", "$env:ProgramData\Microsoft\Windows\Start Menu" -Recurse -Filter "Social Link*.lnk"
if (-not $menu) { throw "The Start menu has no Social Link entry" }

Add-Type -AssemblyName System.Windows.Forms, System.Drawing
foreach ($tab in "welcome", "today", "people", "calendar", "more") {
    $env:SOCIALLINK_DATA_DIR = Join-Path $env:RUNNER_TEMP "data-$tab"
    $env:SOCIALLINK_SAMPLE = if ($tab -eq "welcome") { $null } else { "1" }
    $env:SOCIALLINK_TAB = if ($tab -eq "welcome") { $null } else { $tab }
    $out = "$Shots\$tab.log"
    $err = "$Shots\$tab-errors.log"
    $app = Start-Process $program -PassThru -RedirectStandardOutput $out -RedirectStandardError $err
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $dumped = $false
    while (-not ($window = Get-Process "Social Link" -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -NE 0) -and $clock.Elapsed.TotalSeconds -lt 90) {
        Start-Sleep -Milliseconds 500
        # What a program without a window is busy with.
        if (-not $dumped -and $clock.Elapsed.TotalSeconds -gt 12) {
            $dumped = $true
            Get-Process "Social Link" -ErrorAction SilentlyContinue | ForEach-Object { & "$env:JAVA_HOME\bin\jcmd.exe" $_.Id Thread.print 2>&1 } | Out-File "$Shots\$tab-threads.txt"
        }
    }
    Write-Host ("{0}: window after {1:n1} seconds" -f $tab, $clock.Elapsed.TotalSeconds)
    # Time to read the data and draw.
    Start-Sleep 10
    $area = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
    $picture = New-Object System.Drawing.Bitmap $area.Width, $area.Height
    [System.Drawing.Graphics]::FromImage($picture).CopyFromScreen($area.Location, [System.Drawing.Point]::Empty, $area.Size)
    $picture.Save("$Shots\$tab.png")
    if (-not $window) { throw "No window appeared on: $tab" }
    if ($app.HasExited) { Get-Content $out, $err; throw "The program closed by itself on: $tab" }
    taskkill /PID $app.Id /T /F | Out-Null
    Start-Sleep 1
    # Without a graphics card the drawing library says so once, then draws with the processor instead.
    $faults = Select-String -Path $out, $err -Pattern "Exception|Error:" | Where-Object Line -NotMatch "skiko.RenderException"
    if ($faults) { Get-Content $out, $err; throw "The program reported a fault on: $tab" }
}

$setup = Start-Process msiexec -ArgumentList "/x `"$Msi`" /qn" -Wait -PassThru
if ($setup.ExitCode -ne 0) { throw "Removing the program failed with code $($setup.ExitCode)" }
if (Test-Path $program) { throw "Removing left the program behind" }
