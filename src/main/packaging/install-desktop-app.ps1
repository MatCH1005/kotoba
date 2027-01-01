# Installs the packaged app for the current user and adds a desktop shortcut.
# Run through Gradle: gradlew installDesktopApp
param(
    [Parameter(Mandatory)] [string] $ImageDir,
    [Parameter(Mandatory)] [string] $InstallDir,
    [Parameter(Mandatory)] [string] $AppName
)
$ErrorActionPreference = 'Stop'

$exe = Join-Path $InstallDir "$AppName.exe"
if (Get-Process | Where-Object { $_.Path -eq $exe }) {
    throw "$AppName is open. Close it, then run the install again."
}

if (Test-Path $InstallDir) {
    Remove-Item -Recurse -Force $InstallDir
}
New-Item -ItemType Directory -Force (Split-Path $InstallDir) | Out-Null
Copy-Item -Recurse $ImageDir $InstallDir

$desktop = [Environment]::GetFolderPath('Desktop')
$shortcutPath = Join-Path $desktop "$AppName.lnk"
$shortcut = (New-Object -ComObject WScript.Shell).CreateShortcut($shortcutPath)
$shortcut.TargetPath = $exe
$shortcut.WorkingDirectory = $InstallDir
$shortcut.IconLocation = $exe
$shortcut.Save()

Write-Output "Installed $AppName to $InstallDir"
Write-Output "Desktop shortcut: $shortcutPath"
