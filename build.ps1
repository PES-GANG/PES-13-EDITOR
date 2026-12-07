# Builds dist/PES2013.Editor.<VERSION>.AIo.jar (JDK 8+).
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$V = (Get-Content "VERSION" -Raw).Trim()
if (Test-Path "build\classes") { Remove-Item -Recurse -Force "build\classes" }
New-Item -ItemType Directory -Force "build\classes\editor" | Out-Null
New-Item -ItemType Directory -Force "dist" | Out-Null
javac --release 8 -encoding UTF-8 -nowarn -d "build\classes" (Get-ChildItem "src\editor\*.java" | ForEach-Object { $_.FullName })
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
[System.IO.File]::WriteAllText("$PSScriptRoot\build\classes\editor\version.txt", $V, [System.Text.UTF8Encoding]::new($false))
Copy-Item "src\editor\*.txt" "build\classes\editor\"
# Kitserver 13.4 (third-party, redistributed unmodified under its license) is bundled for Tools > Kitserver
Copy-Item -Recurse "resources\kitserver" "build\classes\kitserver"
$ks = Join-Path $PSScriptRoot "resources\kitserver"
$list = Get-ChildItem -Recurse -File $ks | ForEach-Object { $_.FullName.Substring($ks.Length + 1).Replace('\', '/') } | Sort-Object
[System.IO.File]::WriteAllLines("$PSScriptRoot\build\classes\kitserver\files.txt", $list)
[System.IO.File]::WriteAllText("$PSScriptRoot\build\manifest.txt", "Main-Class: editor.Editor`n", [System.Text.UTF8Encoding]::new($false))
$jar = "dist\PES2013.Editor.$V.AIo.jar"
jar cfm $jar "build\manifest.txt" -C "build\classes" .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Write-Host $jar
