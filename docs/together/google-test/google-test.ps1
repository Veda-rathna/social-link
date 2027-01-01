# Checks whether two apps from two Google projects can share two files in your own Google Drive.
# It installs nothing. It reads the client_secret_*.json files beside it, makes one test folder, and writes result.txt without any keys.
# It never takes back a permission, because that would sign the app out on all devices.
param([string]$Keys = $PSScriptRoot, [string]$Auth = 'https://accounts.google.com/o/oauth2/v2/auth', [string]$Token = 'https://oauth2.googleapis.com/token', [string]$Api = 'https://www.googleapis.com', [string]$Browser = '', [switch]$Yes)
$ErrorActionPreference = 'Stop'
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
$lines = New-Object System.Collections.ArrayList
function Say([string]$t) { Write-Host $t; [void]$lines.Add($t) }
function Save { [IO.File]::WriteAllLines((Join-Path $Keys 'result.txt'), [string[]]$lines) }
function Url64([byte[]]$b) { [Convert]::ToBase64String($b).TrimEnd('=').Replace('+', '-').Replace('/', '_') }
function Esc([string]$s) { [Uri]::EscapeDataString($s) }

function Clients {
  $all = @()
  foreach ($f in Get-ChildItem -Path $Keys -Filter 'client_secret*.json') {
    $c = (Get-Content -Raw -Path $f.FullName | ConvertFrom-Json).installed
    if (-not $c) { throw "$($f.Name) is not a 'Desktop app' client. Make it again with the type Desktop app." }
    $all += [pscustomobject]@{ Id = $c.client_id; Secret = $c.client_secret; Project = $c.client_id.Split('-')[0]; Name = $c.project_id }
  }
  $all = @($all | Sort-Object Id -Unique)
  $groups = @($all | Group-Object Project)
  $one = @($groups | Where-Object { $_.Count -eq 1 }); $two = @($groups | Where-Object { $_.Count -eq 2 })
  if ($groups.Count -ne 2 -or $one.Count -ne 1 -or $two.Count -ne 1) { throw "Needed: 1 file from the project Social Link Test and 2 from the project Lifora Test. Found $($all.Count) in $($groups.Count) project(s)." }
  @{ Social = $one[0].Group[0]; Lifora = $two[0].Group[0]; Lifora2 = $two[0].Group[1] }
}

# Opens Google's page in the normal browser and waits up to five minutes for the answer on this computer only.
function SignIn($client, [string]$who, [string[]]$pick) {
  $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
  $b = New-Object byte[] 32; $rng.GetBytes($b); $verifier = Url64 $b
  $b2 = New-Object byte[] 16; $rng.GetBytes($b2); $state = Url64 $b2
  $challenge = Url64 ([Security.Cryptography.SHA256]::Create().ComputeHash([Text.Encoding]::ASCII.GetBytes($verifier)))
  $server = New-Object Net.Sockets.TcpListener ([Net.IPAddress]::Loopback, 0); $server.Start()
  try {
    $back = "http://127.0.0.1:$($server.LocalEndpoint.Port)"
    $u = "$Auth`?client_id=$(Esc $client.Id)&redirect_uri=$(Esc $back)&response_type=code&access_type=offline&prompt=consent&scope=$(Esc 'https://www.googleapis.com/auth/drive.file')&state=$state&code_challenge=$challenge&code_challenge_method=S256"
    if ($pick) { $u += "&trigger_onepick=true&allow_multiple=true&file_ids=$(Esc ($pick -join ','))" }
    Write-Host ''; Write-Host "Your browser opens now. Sign in for: $who" -ForegroundColor Cyan
    if ($Browser) { Start-Process $Browser -ArgumentList "`"$u`"" } else { Start-Process $u }
    $end = (Get-Date).AddMinutes(5); $q = $null
    while (-not $q) {
      while (-not $server.Pending()) { if ((Get-Date) -gt $end) { throw 'No answer from Google within five minutes.' }; Start-Sleep -Milliseconds 200 }
      $tcp = $server.AcceptTcpClient()
      try {
        $tcp.ReceiveTimeout = 5000; $stream = $tcp.GetStream(); $line = ''
        try { $line = (New-Object IO.StreamReader $stream).ReadLine() } catch { }
        $got = @{}
        if ($line -match '^GET /\?(\S+) ') { foreach ($p in $Matches[1].Split('&')) { $kv = $p.Split('=', 2); if ($kv.Count -eq 2) { $got[$kv[0]] = [Uri]::UnescapeDataString($kv[1].Replace('+', ' ')) } } }
        $good = $got['state'] -eq $state
        $body = if ($good) { 'Done. You can close this tab and go back to the black window.' } else { 'Nothing here.' }
        $out = [Text.Encoding]::ASCII.GetBytes("HTTP/1.1 200 OK`r`nContent-Type: text/plain`r`nContent-Length: $($body.Length)`r`nConnection: close`r`n`r`n$body")
        $stream.Write($out, 0, $out.Length); $stream.Flush()
        if ($good) { $q = $got }
      } finally { $tcp.Close() }
    }
  } finally { $server.Stop() }
  if ($q['error']) { throw "Google answered: $($q['error'])" }
  $t = Invoke-RestMethod -Method Post -Uri $Token -Body @{ client_id = $client.Id; client_secret = $client.Secret; code = $q['code']; code_verifier = $verifier; redirect_uri = $back; grant_type = 'authorization_code' }
  $picked = @(); if ($q['picked_file_ids']) { $picked = @($q['picked_file_ids'] -split '[,\s]+' | Where-Object { $_ }) }
  @{ Head = @{ Authorization = "Bearer $($t.access_token)" }; Picked = $picked }
}
function Make($s, [hashtable]$meta) { (Invoke-RestMethod -Method Post -Uri "$Api/drive/v3/files?fields=id" -Headers $s.Head -ContentType 'application/json' -Body ($meta | ConvertTo-Json)).id }
function Write-File($s, [string]$id, [string]$text) { [void](Invoke-RestMethod -Method Patch -Uri "$Api/upload/drive/v3/files/$id`?uploadType=media&fields=id" -Headers $s.Head -ContentType 'application/json' -Body (@{ text = $text } | ConvertTo-Json)) }
function Read-File($s, [string]$id) { [string](Invoke-RestMethod -Uri "$Api/drive/v3/files/$id`?alt=media" -Headers $s.Head).text }
function Code($e) { if ($e.Exception.Response) { "code $([int]$e.Exception.Response.StatusCode)" } else { $e.Exception.Message } }
function Check([string]$what, [scriptblock]$do) { try { $r = & $do; if ($r) { Say "YES  $what"; $true } else { Say "NO   $what"; $false } } catch { Say "NO   $what ($(Code $_))"; $false } }

$social = $null; $folder = $null
try {
  Say "Google test, $((Get-Date).ToUniversalTime().ToString('yyyy-MM-dd HH:mm')) UTC"
  $c = Clients
  Write-Host "Social Link project: $($c.Social.Name)"; Write-Host "Lifora project:      $($c.Lifora.Name)"
  Write-Host 'Three sign-ins follow. Use the same Google account each time.'
  if (-not $Yes) { [void](Read-Host 'Press Enter to start') }

  $social = SignIn $c.Social '1 of 3, Social Link'
  $folder = Make $social @{ name = 'Social Link and Lifora (test)'; mimeType = 'application/vnd.google-apps.folder' }
  $a = Make $social @{ name = 'from-social-link.json'; mimeType = 'application/json'; parents = @($folder) }
  $b = Make $social @{ name = 'from-lifora.json'; mimeType = 'application/json'; parents = @($folder) }
  Write-File $social $a 'one'; Write-File $social $b 'new'
  Say 'YES  Social Link makes the folder and both files'

  $lifora = SignIn $c.Lifora '2 of 3, Lifora. Tick BOTH files on the page that follows' @($a, $b)
  $both = Check 'Google gives back both chosen files' { ($lifora.Picked -contains $a) -and ($lifora.Picked -contains $b) }
  $r1 = Check 'Lifora reads the file of Social Link' { (Read-File $lifora $a) -eq 'one' }
  $r2 = Check 'Lifora writes its own file' { Write-File $lifora $b 'two'; $true }
  $r3 = Check 'Social Link sees what Lifora wrote' { (Read-File $social $b) -eq 'two' }
  Write-File $social $a 'three'
  $r4 = Check 'Lifora sees a later change without choosing again' { (Read-File $lifora $a) -eq 'three' }

  $second = SignIn $c.Lifora2 '3 of 3, Lifora on a second device. No files to choose this time'
  $r5 = Check 'A second Lifora client opens the files without choosing them again' { (Read-File $second $a) -eq 'three' }
  $r6 = Check 'A second Lifora client writes too' { Write-File $second $b 'four'; (Read-File $social $b) -eq 'four' }
  Say ''
  if ($both -and $r1 -and $r2 -and $r3 -and $r4) { Say 'RESULT: two separate apps can share the files.' } else { Say 'RESULT: sharing this way does NOT work.' }
  if ($r5 -and $r6) { Say 'RESULT: choosing once is enough for all devices.' } else { Say 'RESULT: each kind of device has to choose the files itself.' }
} catch { Say "STOPPED: $(if ($_.Exception.Response) { Code $_ } else { $_.Exception.Message })"; if ($_.ErrorDetails) { Say ([string]$_.ErrorDetails.Message) } }
finally {
  if ($social -and $folder) { try { [void](Invoke-RestMethod -Method Patch -Uri "$Api/drive/v3/files/$folder`?fields=id" -Headers $social.Head -ContentType 'application/json' -Body '{"trashed":true}'); Say 'The test folder is in the trash of your Google Drive.' } catch { Say 'Please delete the folder "Social Link and Lifora (test)" in your Google Drive yourself.' } }
  Save
}
if (-not $Yes) { [void](Read-Host 'Finished. result.txt is beside this program. Press Enter to close') }
