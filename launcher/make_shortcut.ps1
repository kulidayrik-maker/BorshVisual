# Creates "Borsh Launcher" shortcuts (Desktop + Start Menu) with the BV emblem icon.
$ErrorActionPreference = 'Stop'
$dir = Split-Path -Parent $MyInvocation.MyCommand.Path
$script = Join-Path $dir 'borsh_launcher.py'
$icon = Join-Path $dir 'borsh.ico'

# Find pythonw.exe (no console window)
$pyw = $null
$py = Get-Command pythonw.exe -ErrorAction SilentlyContinue
if ($py) { $pyw = $py.Source }
if (-not $pyw) {
  $p = Get-Command python.exe -ErrorAction SilentlyContinue
  if ($p) { $cand = Join-Path (Split-Path $p.Source) 'pythonw.exe'; if (Test-Path $cand) { $pyw = $cand } }
}
if (-not $pyw) {
  $l = Get-Command py.exe -ErrorAction SilentlyContinue
  if ($l) { $exe = & py -3 -c "import sys;print(sys.executable)"; $cand = Join-Path (Split-Path $exe) 'pythonw.exe'; if (Test-Path $cand) { $pyw = $cand } }
}
if (-not $pyw) { throw 'Python 3 not found. Install it from python.org (tick "Add Python to PATH") and run this again.' }

# Install dependencies once
& (Join-Path (Split-Path $pyw) 'python.exe') -m pip install --quiet -r (Join-Path $dir 'requirements.txt')

$ws = New-Object -ComObject WScript.Shell
function New-Link($path) {
  $s = $ws.CreateShortcut($path)
  $s.TargetPath = $pyw
  $s.Arguments = '"' + $script + '"'
  $s.WorkingDirectory = $dir
  $s.IconLocation = $icon
  $s.Description = 'Borsh Visual Launcher'
  $s.Save()
}
New-Link (Join-Path ([Environment]::GetFolderPath('Desktop')) 'Borsh Launcher.lnk')
New-Link (Join-Path ([Environment]::GetFolderPath('Programs')) 'Borsh Launcher.lnk')
Write-Host 'Done! Shortcut "Borsh Launcher" created on Desktop and in Start Menu.'
