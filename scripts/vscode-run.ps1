param(
    [ValidateSet("client", "client2", "hiro", "mago", "server")]
    [string] $Mode = "client",

    [int] $HiroWidth = 2418,
    [int] $HiroHeight = 1332,
    [int] $MagoWidth = 1600,
    [int] $MagoHeight = 900
)

$ErrorActionPreference = "Stop"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
Set-Location $repoRoot

switch ($Mode) {
    "client" {
        & .\gradlew.bat runClient --console=plain
        break
    }
    "client2" {
        & .\gradlew.bat runClient2 --console=plain
        break
    }
    "hiro" {
        & .\gradlew.bat runHiroPreview --console=plain "-PhiroPreviewWidth=$HiroWidth" "-PhiroPreviewHeight=$HiroHeight"
        break
    }
    "mago" {
        & .\gradlew.bat runMagoPreview --console=plain "-PmagoPreviewWidth=$MagoWidth" "-PmagoPreviewHeight=$MagoHeight"
        break
    }
    "server" {
        & .\gradlew.bat runServer --console=plain
        break
    }
}
