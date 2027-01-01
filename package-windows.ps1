<#
    Builds a Windows installer for Daub with jpackage.

    Must be run on Windows: jpackage cannot cross-compile, so a Mac or Linux machine
    cannot produce an MSI. Needs a JDK 17+ and the WiX Toolset 3.14 on PATH.

        .\package-windows.ps1              # target\Daub-1.0.0.msi
        .\package-windows.ps1 -Type exe    # a self-extracting installer instead
        .\package-windows.ps1 -PerUser     # installs without needing an administrator
        .\package-windows.ps1 -Type app-image   # just a folder with Daub.exe, no WiX needed
#>
param(
    [ValidateSet('msi', 'exe', 'app-image')]
    [string]$Type = 'msi',
    [switch]$PerUser
)

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

# Keep this GUID stable: it is how Windows knows a later build is an upgrade
# of this application rather than a second copy of it.
$UpgradeUuid = '27A91E22-7CC8-401A-952C-3E8F82F42225'
$Version = '1.0.0'

if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
    throw 'jpackage was not found. Install a JDK 17 or newer and put its bin directory on PATH.'
}
if ($Type -ne 'app-image' -and -not (Get-Command light.exe -ErrorAction SilentlyContinue)) {
    throw ('The WiX Toolset was not found. Install WiX 3.14 and put its bin directory on ' +
           'PATH (https://github.com/wixtoolset/wix3/releases), or build with -Type app-image.')
}

Write-Host 'Building the jar…'
mvn -q -DskipTests package
if ($LASTEXITCODE -ne 0) { throw 'the Maven build failed' }

Write-Host 'Drawing the application icon…'
New-Item -ItemType Directory -Force -Path target\icon, target\stage | Out-Null
javac -d target\icon tools\MakeIcon.java
java -cp target\icon MakeIcon target\icon\Daub.ico

Copy-Item target\daub.jar target\stage\ -Force
Remove-Item target\Daub -Recurse -Force -ErrorAction SilentlyContinue

$arguments = @(
    '--type', $Type,
    '--name', 'Daub',
    '--app-version', $Version,
    '--input', 'target\stage',
    '--main-jar', 'daub.jar',
    '--main-class', 'com.github.davidnewcomb.daub.Daub',
    '--icon', 'target\icon\Daub.ico',
    '--dest', 'target',
    '--vendor', 'David Newcomb',
    '--description', 'A bitmap painting program',
    '--copyright', 'Copyright (c) 2027 David Newcomb'
)
if ($Type -ne 'app-image') {
    $arguments += @(
        '--win-upgrade-uuid', $UpgradeUuid,
        '--win-menu',                 # entry in the Start menu
        '--win-menu-group', 'Daub',
        '--win-shortcut',             # offer a desktop shortcut
        '--win-dir-chooser'           # let the user pick the install directory
    )
    if ($PerUser) { $arguments += '--win-per-user-install' }
}

Write-Host "Running jpackage ($Type)…"
& jpackage @arguments
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed' }

Remove-Item target\stage -Recurse -Force -ErrorAction SilentlyContinue
Get-ChildItem target -Filter "Daub*" | ForEach-Object { Write-Host "Built $($_.FullName)" }
