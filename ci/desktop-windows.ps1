# Installs the built .msi without questions, starts the program and takes pictures of its screens.
# Usage: ci/desktop-windows.ps1 <file.msi> <folder for pictures>
param([string]$Msi, [string]$Shots)
$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force $Shots | Out-Null
$Shots = (Resolve-Path $Shots).Path
$Msi = (Resolve-Path $Msi).Path

# "Social Link-0.13.0.msi" or "Social Link Test-0.13.0.msi"
$Name = (Split-Path $Msi -Leaf) -replace "-\d.*$", ""

$log = Join-Path $Shots "install.log"
$setup = Start-Process msiexec -ArgumentList "/i `"$Msi`" /qn /l*v `"$log`"" -Wait -PassThru
if ($setup.ExitCode -ne 0) { Get-Content $log -Tail 60; throw "The installer failed with code $($setup.ExitCode)" }

$places = @("$env:LOCALAPPDATA\$Name", "$env:LOCALAPPDATA\Programs\$Name", "$env:ProgramFiles\$Name")
$folder = $places | Where-Object { Test-Path "$_\$Name.exe" } | Select-Object -First 1
if (-not $folder) { throw "The program was not found after installing. Looked in: $($places -join ', ')" }
$program = "$folder\$Name.exe"
Write-Host "Installed: $program"
$menu = Get-ChildItem "$env:APPDATA\Microsoft\Windows\Start Menu", "$env:ProgramData\Microsoft\Windows\Start Menu" -Recurse -Filter "$Name*.lnk"
if (-not $menu) { throw "The Start menu has no $Name entry" }

Add-Type -AssemblyName System.Windows.Forms, System.Drawing
# A common size of screen, so that the pictures show what most people see.
try { Set-DisplayResolution -Width 1920 -Height 1080 -Force } catch { Write-Host "The screen keeps its size" }

function Save-Screen($name) {
    $area = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
    $picture = New-Object System.Drawing.Bitmap $area.Width, $area.Height
    [System.Drawing.Graphics]::FromImage($picture).CopyFromScreen($area.Location, [System.Drawing.Point]::Empty, $area.Size)
    $picture.Save("$Shots\$name.png")
}

Add-Type @"
using System; using System.Runtime.InteropServices;
public static class Win {
    [StructLayout(LayoutKind.Sequential)] public struct Rect { public int Left, Top, Right, Bottom; }
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out Rect r);
    [DllImport("user32.dll")] public static extern bool IsZoomed(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int how);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern void mouse_event(uint what, int x, int y, uint data, UIntPtr extra);
    [DllImport("user32.dll")] public static extern IntPtr SendMessage(IntPtr h, uint msg, IntPtr w, IntPtr l);
}
"@

# The program draws its own title bar: moving the window and the three buttons must still work like in any other program.
function Test-TitleBar($h) {
    function Rect { $r = New-Object Win+Rect; [Win]::GetWindowRect($h, [ref]$r) | Out-Null; $r }
    function Point-To($x, $y) { [Win]::SetCursorPos($x, $y) | Out-Null; Start-Sleep -Milliseconds 400 }
    function Click { [Win]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 120; [Win]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 1500 }
    function Check($ok, $what) { if ($ok) { Write-Host "Title bar: $what works" } else { Save-Screen "title-bar-fault"; throw "Title bar: $what does not work" } }
    # Counted from the right: 1 = close, 2 = maximise, 3 = minimise. The edges of a window are 8 wide, and outside the screen when it is maximised.
    function Point-Button($n) { $r = Rect; Point-To ($r.Right - 8 - 46 * $n + 23) ($r.Top + 24) }

    [Win]::SetForegroundWindow($h) | Out-Null
    if ([Win]::IsZoomed($h)) { [Win]::ShowWindow($h, 9) | Out-Null; Start-Sleep 1 }
    $a = Rect
    Point-To ($a.Left + 400) ($a.Top + 20)
    [Win]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero)
    foreach ($i in 1..6) { [Win]::SetCursorPos($a.Left + 400 + $i * 10, $a.Top + 20 + $i * 5) | Out-Null; Start-Sleep -Milliseconds 60 }
    [Win]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep 1
    $b = Rect
    Write-Host "Moved from $($a.Left), $($a.Top) to $($b.Left), $($b.Top)"
    Check ($b.Left -gt $a.Left -and $b.Top -gt $a.Top) "moving the window"
    Point-Button 2; Save-Screen "title-bar-hover"; Click
    Check ([Win]::IsZoomed($h)) "maximising"
    Save-Screen "title-bar-maximised"
    Point-Button 2; Click
    Check (-not [Win]::IsZoomed($h)) "restoring"
    Point-Button 1; Save-Screen "title-bar-close"
    Point-Button 3; Click
    Check ([Win]::IsIconic($h)) "minimising"
    [Win]::ShowWindow($h, 9) | Out-Null; Start-Sleep 2
    Save-Screen "title-bar-back"
    Point-Button 1; Click
    Check (-not [Win]::IsWindowVisible($h)) "closing"
}
[Win]::SetProcessDPIAware() | Out-Null

foreach ($tab in "welcome", "today", "people", "calendar", "more") {
    $env:SOCIALLINK_DATA_DIR = Join-Path $env:RUNNER_TEMP "data-$tab"
    $env:SOCIALLINK_SAMPLE = if ($tab -eq "welcome") { $null } else { "1" }
    $env:SOCIALLINK_TAB = if ($tab -eq "welcome") { $null } else { $tab }
    $out = "$Shots\$tab.log"
    $err = "$Shots\$tab-errors.log"
    $app = Start-Process $program -PassThru -RedirectStandardOutput $out -RedirectStandardError $err
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $dumped = $false
    while (-not ($window = Get-Process $Name -ErrorAction SilentlyContinue | Where-Object MainWindowHandle -NE 0) -and $clock.Elapsed.TotalSeconds -lt 90) {
        Start-Sleep -Milliseconds 500
        # What a program without a window is busy with.
        if (-not $dumped -and $clock.Elapsed.TotalSeconds -gt 12) {
            $dumped = $true
            Get-Process $Name -ErrorAction SilentlyContinue | ForEach-Object { & "$env:JAVA_HOME\bin\jcmd.exe" $_.Id Thread.print 2>&1 } | Out-File "$Shots\$tab-threads.txt"
        }
    }
    Write-Host ("{0}: window after {1:n1} seconds" -f $tab, $clock.Elapsed.TotalSeconds)
    # Time to read the data and draw.
    Start-Sleep 10
    Save-Screen $tab
    if (-not $window) { throw "No window appeared on: $tab" }
    if ($app.HasExited) { Get-Content $out, $err; throw "The program closed by itself on: $tab" }
    if ($tab -eq "people") { Test-TitleBar ($window | Select-Object -First 1).MainWindowHandle }
    taskkill /PID $app.Id /T /F | Out-Null
    Start-Sleep 1
    # Without a graphics card the drawing library says so once, then draws with the processor instead.
    $faults = Select-String -Path $out, $err -Pattern "Exception|Error:" | Where-Object Line -NotMatch "skiko.RenderException"
    if ($faults) { Get-Content $out, $err; throw "The program reported a fault on: $tab" }
}

$setup = Start-Process msiexec -ArgumentList "/x `"$Msi`" /qn" -Wait -PassThru
if ($setup.ExitCode -ne 0) { throw "Removing the program failed with code $($setup.ExitCode)" }
if (Test-Path $program) { throw "Removing left the program behind" }
