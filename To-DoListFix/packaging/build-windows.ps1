# Membuat paket Windows Pinnacle Gig dengan jpackage (butuh JDK 17+ dan Maven).
#   powershell -ExecutionPolicy Bypass -File packaging\build-windows.ps1 [-Version 1.0.0] [-Installer]
# Hasil:
#   target\release\PinnacleGig-<versi>-windows-portable.zip  (tanpa instalasi; cukup ekstrak lalu jalankan PinnacleGig.exe)
#   target\release\PinnacleGig-<versi>.exe                     (hanya dengan -Installer; butuh WiX Toolset 3)
param(
    [string]$Version = "1.0.0",
    [switch]$Installer
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$dist = "target\dist"
$out = "target\release"
foreach ($d in $dist, $out, "target\jpackage") { if (Test-Path $d) { Remove-Item $d -Recurse -Force } }

mvn -q -B -DskipTests package dependency:copy-dependencies "-DincludeScope=runtime" "-DoutputDirectory=$dist"
if ($LASTEXITCODE -ne 0) { throw "Maven gagal" }
$jar = Get-ChildItem target\*.jar | Where-Object { $_.Name -notmatch 'sources|javadoc' } | Select-Object -First 1
Copy-Item $jar.FullName "$dist\pinnacle.jar"

# Modul JDK yang dipakai aplikasi + dependensinya (SQLite, OkHttp, Jackson, locale Indonesia, TLS).
$modules = "java.base,java.desktop,java.sql,java.prefs,java.logging,java.naming,java.net.http,java.management," +
           "java.xml,java.scripting,jdk.unsupported,jdk.crypto.ec,jdk.charsets,jdk.localedata,jdk.zipfs"

$common = @(
    "--name", "PinnacleGig",
    "--app-version", $Version,
    "--vendor", "Pinnacle Gig",
    "--description", "AI project manager untuk freelancer Indonesia",
    "--icon", "packaging\PinnacleGig.ico",
    "--input", $dist,
    "--main-jar", "pinnacle.jar",
    "--main-class", "com.rplbo.ukdw.todolistfix.Launcher",
    "--add-modules", $modules,
    "--java-options", "-Dfile.encoding=UTF-8"
)

jpackage --type app-image --dest target\jpackage @common
if ($LASTEXITCODE -ne 0) { throw "jpackage app-image gagal" }
New-Item -ItemType Directory -Force $out | Out-Null
Compress-Archive -Path target\jpackage\PinnacleGig -DestinationPath "$out\PinnacleGig-$Version-windows-portable.zip" -Force

if ($Installer) {
    # Dipasang untuk pengguna Windows yang sedang masuk saja, jadi tidak butuh hak administrator.
    # Tanpa --win-menu-group, jpackage menaruh pintasannya di folder Start menu bernama "Unknown".
    jpackage --type exe --dest $out --win-per-user-install --win-menu --win-menu-group "Pinnacle Gig" --win-shortcut --win-dir-chooser @common
    if ($LASTEXITCODE -ne 0) { throw "jpackage exe gagal (WiX Toolset 3 terpasang?)" }
}
Get-ChildItem $out | Format-Table Name, @{n = "MB"; e = { [math]::Round($_.Length / 1MB, 1) } }
