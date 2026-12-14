<#
.SYNOPSIS
  Empaqueta el proyecto importable en entregables\ y copia los APK de depuración y release con su SHA-256.

.DESCRIPTION
  Compatible con Windows PowerShell 5.1 y PowerShell 7. Incluye solo fuentes, recursos, Gradle
  Wrapper, documentación y herramientas. Excluye cachés y archivos de compilación (build, .gradle,
  .idea, .kotlin), local.properties, tmp, entregables, llaves y credenciales. Antes de terminar
  abre el ZIP y comprueba entradas obligatorias, entradas prohibidas y rutas personales en
  archivos de texto. No firma ni publica nada: el release ya viene firmado por Gradle con la llave de
  depuración (DECISIONES D-07).

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File tools\package.ps1
#>
param(
    [string]$ZipName = "OffRing-SoloContactos-proyecto.zip",
    [string]$ApkName = "OffRing-SoloContactos-debug.apk",
    [string]$ReleaseApkName = "OffRing-SoloContactos-release.apk"
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot ".."))
$out = Join-Path $root "entregables"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$zipPath = Join-Path $out $ZipName

function Get-RelativePath([string]$fullName) {
    return $fullName.Substring($root.Length).TrimStart('\', '/').Replace('\', '/')
}

# Qué entra.
$rootFiles = @("README.md", ".gitignore", "settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradlew", "gradlew.bat")
$trees = @("gradle", "app/src", "app/schemas", "docs", "tools")
$appFiles = @("app/build.gradle.kts", "app/proguard-rules.pro", "app/.gitignore")

$files = New-Object System.Collections.Generic.List[System.IO.FileInfo]
foreach ($name in $rootFiles + $appFiles) {
    $p = Join-Path $root $name
    if (Test-Path -LiteralPath $p) { $files.Add((Get-Item -LiteralPath $p -Force)) }
}
foreach ($tree in $trees) {
    $p = Join-Path $root $tree
    if (Test-Path -LiteralPath $p) {
        Get-ChildItem -LiteralPath $p -File -Recurse -Force | ForEach-Object { $files.Add($_) }
    }
}

# Qué nunca entra.
$forbiddenPath = '(^|/)(build|\.gradle|\.idea|\.kotlin|\.cxx|tmp|entregables|captures)(/|$)|(^|/)local\.properties$'
$forbiddenName = '\.(jks|keystore|p12|pfx|pem|key)$|(^|/)(key\.properties|keystore\.properties|google-services\.json|\.env)$'
$selected = @()
foreach ($f in ($files | Sort-Object FullName -Unique)) {
    $rel = Get-RelativePath $f.FullName
    if ($rel -match $forbiddenPath -or $rel -match $forbiddenName) { continue }
    $selected += [pscustomobject]@{ File = $f; Rel = $rel }
}

if (Test-Path -LiteralPath $zipPath) { Remove-Item -LiteralPath $zipPath -Force }
$zip = [IO.Compression.ZipFile]::Open($zipPath, [IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($s in $selected) {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $s.File.FullName, $s.Rel, [IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally { $zip.Dispose() }

# Verificación del ZIP ya escrito.
$problems = New-Object System.Collections.Generic.List[string]
$textExt = @(".kt", ".kts", ".xml", ".md", ".txt", ".csv", ".properties", ".toml", ".json", ".pro", ".ps1", ".bat", ".gitignore", ".keep", "")
$personal = '[A-Za-z]:[\\/]+Users[\\/]+[^\\/\s"]+|[/]home[/][^/\s"]+|[/]Users[/][^/\s"]+'
$verify = [IO.Compression.ZipFile]::OpenRead($zipPath)
try {
    $names = @($verify.Entries | ForEach-Object { $_.FullName })
    foreach ($required in @("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "gradle/wrapper/gradle-wrapper.properties",
                            "gradle/libs.versions.toml", "settings.gradle.kts", "app/build.gradle.kts",
                            "app/src/main/AndroidManifest.xml", "README.md", "docs/TRAZABILIDAD.md", "docs/DECISIONES.md",
                            "docs/PRIVACIDAD.md", "docs/PRUEBAS.md", "docs/GALAXY_S22_PLUS.md", "docs/REDMI_NOTE_12_PRO.md")) {
        if ($names -notcontains $required) { $problems.Add("Falta: $required") }
    }
    foreach ($e in $verify.Entries) {
        if ($e.FullName -match $forbiddenPath -or $e.FullName -match $forbiddenName) { $problems.Add("Prohibido: $($e.FullName)") }
        if ($e.FullName -match '\\') { $problems.Add("Separador no portable: $($e.FullName)") }
        $ext = [IO.Path]::GetExtension($e.FullName).ToLowerInvariant()
        if ($textExt -contains $ext -and $e.Length -lt 2MB) {
            $reader = New-Object IO.StreamReader($e.Open())
            try { $text = $reader.ReadToEnd() } finally { $reader.Dispose() }
            if ($text -match $personal) { $problems.Add("Ruta personal en $($e.FullName): $($Matches[0])") }
        }
    }
    $names | Set-Content -LiteralPath (Join-Path $out "CONTENIDO_ZIP.txt") -Encoding UTF8
} finally { $verify.Dispose() }

if ($problems.Count -gt 0) {
    $problems | ForEach-Object { Write-Host $_ }
    throw "El ZIP no pasó la verificación ($($problems.Count) problemas)."
}

$lines = @()
$zipHash = (Get-FileHash -LiteralPath $zipPath -Algorithm SHA256).Hash.ToLowerInvariant()
$lines += "$zipHash  $ZipName"
Write-Host "ZIP verificado: $($names.Count) entradas, $((Get-Item -LiteralPath $zipPath).Length) bytes"

# Copia cada APK solo si existe; si falta uno, se dice y se sigue con el otro.
$apks = @(
    @{ Source = "app/build/outputs/apk/debug/app-debug.apk"; Name = $ApkName; Task = ":app:assembleDebug" },
    @{ Source = "app/build/outputs/apk/release/app-release.apk"; Name = $ReleaseApkName; Task = ":app:assembleRelease" }
)
foreach ($a in $apks) {
    $apk = Join-Path $root $a.Source
    $apkOut = Join-Path $out $a.Name
    if (Test-Path -LiteralPath $apk) {
        Copy-Item -LiteralPath $apk -Destination $apkOut -Force
        $apkHash = (Get-FileHash -LiteralPath $apkOut -Algorithm SHA256).Hash.ToLowerInvariant()
        $lines += "$apkHash  $($a.Name)"
        Write-Host "APK copiado: $($a.Name), $((Get-Item -LiteralPath $apkOut).Length) bytes"
    } else {
        # Una copia vieja no debe quedar junto a hashes nuevos.
        if (Test-Path -LiteralPath $apkOut) { Remove-Item -LiteralPath $apkOut -Force }
        Write-Host "No hay $($a.Source): ejecuta gradlew.bat $($a.Task) y vuelve a empaquetar."
    }
}
# Saltos LF: así `sha256sum -c SHA256SUMS.txt` también funciona en Linux, macOS y Git Bash.
[System.IO.File]::WriteAllText((Join-Path $out "SHA256SUMS.txt"), (($lines -join "`n") + "`n"), [System.Text.Encoding]::ASCII)
$lines | ForEach-Object { Write-Host $_ }
