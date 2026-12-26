#requires -Version 7.0
<#
.SYNOPSIS
Публикует подписанный релиз Artisha Connect в публичный репозиторий обновлений GitHub Releases.

.DESCRIPTION
1. Берёт versionName/versionCode из app/build.gradle.kts и собранные APK из app/build/outputs/apk/release.
2. Собирает latest.json (его скачивает приложение), SHA256SUMS.txt и санитизированный архив исходников
   (без keystore, паролей, local.properties и сборочных каталогов).
3. Создаёт GitHub Release с тегом v<версия> и загружает туда APK, latest.json, SHA256SUMS.txt,
   исходники и обзорный скриншот.
4. Ничего не делает «наполовину тихо»: при ошибке загрузки скрипт завершается с ошибкой.

Перед запуском:
  .\gradlew.bat testDebugUnitTest assembleRelease

Токен GitHub (scope repo) берётся из -Token, переменной GITHUB_TOKEN, gh auth token
или из Git Credential Manager (git credential fill). Сам токен нигде не печатается.
#>
[CmdletBinding()]
param(
    [string]$Repo = 'singularitypage/ArtishaVPN-updates',
    [string]$Version = '',
    [string]$Token = '',
    [string]$ReleaseDir = '',
    [switch]$SkipUpload,
    [switch]$Prerelease
)

$ErrorActionPreference = 'Stop'
$ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
if (-not $ReleaseDir) { $ReleaseDir = Join-Path (Split-Path $ProjectRoot -Parent) 'ArtishaConnect-release' }
$ReleaseDir = [System.IO.Path]::GetFullPath($ReleaseDir)
$screenshots = Join-Path $ProjectRoot 'docs\screenshots'
$apiBase = 'https://api.github.com'
$uploadBase = 'https://uploads.github.com'
$userAgent = 'ArtishaConnect-release-publisher'

$gradleText = Get-Content (Join-Path $ProjectRoot 'app\build.gradle.kts') -Raw
if (-not $Version) {
    $m = [regex]::Match($gradleText, '(?m)^\s*versionName\s*=\s*"([^"]+)"')
    if (-not $m.Success) { throw 'Не найден versionName в app/build.gradle.kts' }
    $Version = $m.Groups[1].Value
}
$codeMatch = [regex]::Match($gradleText, '(?m)^\s*versionCode\s*=\s*(\d+)')
if (-not $codeMatch.Success) { throw 'Не найден versionCode в app/build.gradle.kts' }
$VersionCode = [int]$codeMatch.Groups[1].Value
$tag = "v$Version"

$apkMap = [ordered]@{
    'arm64-v8a'   = 'app-arm64-v8a-release.apk'
    'armeabi-v7a' = 'app-armeabi-v7a-release.apk'
    'x86_64'      = 'app-x86_64-release.apk'
    'universal'   = 'app-universal-release.apk'
}
$outputDir = Join-Path $ProjectRoot 'app\build\outputs\apk\release'
foreach ($fileName in $apkMap.Values) {
    $p = Join-Path $outputDir $fileName
    if (-not (Test-Path $p)) { throw "Нет собранного APK: $p. Сначала выполните .\gradlew.bat assembleRelease" }
}
if (-not (Test-Path $ReleaseDir)) { New-Item -ItemType Directory -Path $ReleaseDir -Force | Out-Null }

function Get-Sha256([string]$Path) {
    return (Get-FileHash -Algorithm SHA256 -Path $Path).Hash.ToLowerInvariant()
}

function Copy-PublicAsset([string]$Source, [string]$Destination) {
    Copy-Item -LiteralPath $Source -Destination $Destination -Force
}

# --- 1. APK-файлы ---
$hashes = [ordered]@{}
$sizes = [ordered]@{}
foreach ($abi in $apkMap.Keys) {
    $src = Join-Path $outputDir $apkMap[$abi]
    $dstName = "ArtishaConnect-$Version-$abi.apk"
    $dst = Join-Path $ReleaseDir $dstName
    Copy-PublicAsset $src $dst
    $hashes[$abi] = Get-Sha256 $dst
    $sizes[$abi] = (Get-Item -LiteralPath $dst).Length
    Write-Host "APK  $abi  $([math]::Round($sizes[$abi] / 1MB, 2)) МБ  $($hashes[$abi])"
}

# --- 2. Заметки из CHANGELOG.md (без markdown-разметки, чтобы красиво читались в приложении) ---
function Get-ReleaseNotes([string]$ver) {
    $lines = Get-Content (Join-Path $ProjectRoot 'CHANGELOG.md')
    $start = -1
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match "^##\s+$([regex]::Escape($ver))\b") { $start = $i; break }
    }
    if ($start -lt 0) { return "Обновление Artisha Connect $ver." }
    $notes = New-Object System.Collections.Generic.List[string]
    for ($i = $start + 1; $i -lt $lines.Count; $i++) {
        $line = $lines[$i].TrimEnd()
        if ($line -match '^##\s+') { break }
        if ($line -match '^###\s+(.+)$') { $notes.Add(''); $notes.Add($Matches[1].Trim()); continue }
        if ($line -match '^\s*-\s+(.+)$') {
            $clean = $Matches[1] -replace '\*\*', '' -replace '`', ''
            $clean = $clean -replace '\[([^\]]+)\]\([^)]+\)', '$1'
            $notes.Add('• ' + $clean.Trim())
            continue
        }
        if ($line.Trim() -and $line -notmatch '^\s*$') {
            $notes.Add(($line.Trim() -replace '\*\*', '' -replace '`', '' -replace '\[([^\]]+)\]\([^)]+\)', '$1'))
        }
    }
    return (($notes -join "`n").Trim())
}
function Get-ShortReleaseNotes([string]$ver, [int]$maxBullets = 3, [int]$maxChars = 420, [int]$maxBulletChars = 150) {
    # latest.json carries only 3 short, COMPLETE bullets so the in-app update sheet stays compact.
    # Never cut a sentence in the middle: bullets longer than maxBulletChars are skipped instead.
    # The full release notes still go into the GitHub Release body.
    $lines = Get-Content (Join-Path $ProjectRoot 'CHANGELOG.md')
    $start = -1
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match "^##\s+$([regex]::Escape($ver))\b") { $start = $i; break }
    }
    if ($start -lt 0) { return "Обновление Artisha Connect $ver." }
    $items = New-Object System.Collections.Generic.List[string]
    for ($i = $start + 1; $i -lt $lines.Count; $i++) {
        $line = $lines[$i].TrimEnd()
        if ($line -match '^##\s+') { break }
        if ($line -match '^\s*-\s+(.+)$') {
            $clean = $Matches[1] -replace '\*\*', '' -replace '`', ''
            $clean = ($clean -replace '\[([^\]]+)\]\([^)]+\)', '$1').Trim()
            if ($clean.Length -gt $maxBulletChars) { continue }
            $candidate = '• ' + $clean
            $projected = if ($items.Count -eq 0) { $candidate } else { ($items -join "`n") + "`n" + $candidate }
            if ($projected.Length -gt $maxChars) { continue }
            $items.Add($candidate)
            if ($items.Count -ge $maxBullets) { break }
        }
    }
    if ($items.Count -eq 0) { return "Обновление Artisha Connect $ver." }
    return ($items -join "`n")
}
$releaseNotes = Get-ReleaseNotes $Version
$notes = Get-ShortReleaseNotes $Version
$publishedAt = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')

# --- 3. latest.json ---
$apksJson = [ordered]@{}
foreach ($abi in @('arm64-v8a', 'armeabi-v7a', 'x86_64', 'universal')) {
    $apksJson[$abi] = [ordered]@{
        url       = "https://github.com/$Repo/releases/download/$tag/ArtishaConnect-$Version-$abi.apk"
        sha256    = $hashes[$abi]
        sizeBytes = [long]$sizes[$abi]
    }
}
$manifest = [ordered]@{
    schema      = 1
    versionName = $Version
    versionCode = $VersionCode
    publishedAt = $publishedAt
    notes       = $notes
    apks        = $apksJson
}
$manifestPath = Join-Path $ReleaseDir 'latest.json'
$manifestJson = ($manifest | ConvertTo-Json -Depth 8)
[System.IO.File]::WriteAllText($manifestPath, $manifestJson + "`n", (New-Object System.Text.UTF8Encoding($false)))
Write-Host "latest.json: versionName=$Version versionCode=$VersionCode notes=$($notes.Length) chars (short); GitHub body=$($releaseNotes.Length) chars"

# --- 4. Санитизированный архив исходников (GPLv3): без ключей, паролей и сборок ---
$sourceZip = Join-Path $ReleaseDir "ArtishaConnect-$Version-source.zip"
if (Test-Path $sourceZip) { Remove-Item -LiteralPath $sourceZip -Force }
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [System.IO.Compression.ZipFile]::Open($sourceZip, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    $rootFull = (Resolve-Path $ProjectRoot).Path.TrimEnd('\')
    $excludedDirs = @('.git', '.gradle', '.kotlin', '.idea', 'build', 'out', '.vs', 'target')
    $excludedFiles = @('local.properties', 'keystore.properties', 'gradle.properties.private')
    Get-ChildItem -LiteralPath $ProjectRoot -Recurse -File -Force | ForEach-Object {
        $rel = $_.FullName.Substring($rootFull.Length + 1).Replace('\', '/')
        $parts = $rel.Split('/')
        if ($parts[0..([Math]::Max(0, $parts.Length - 2))] | Where-Object { $excludedDirs -contains $_ }) { return }
        if ($_.Extension -in @('.jks', '.keystore', '.p12', '.pfx', '.log')) { return }
        if ($excludedFiles -contains $_.Name) { return }
        if ($rel -eq 'docs/SIGNING.md') { return } # содержит сведения о приватном ключе; не для публичного архива
$entryName = "ArtishaConnect/$rel"
        $entry = $archive.CreateEntry($entryName, [System.IO.Compression.CompressionLevel]::Optimal)
        $entry.LastWriteTime = $_.LastWriteTime
        $stream = $entry.Open()
        try { $input = [System.IO.File]::OpenRead($_.FullName); try { $input.CopyTo($stream) } finally { $input.Dispose() } }
        finally { $stream.Dispose() }
    }
} finally { $archive.Dispose() }
$sourceHash = Get-Sha256 $sourceZip

# --- 5. Обзорный скриншот и контрольные суммы публичных файлов ---
$overview = Join-Path $ReleaseDir 'ArtishaConnect-overview.png'
$docsOverview = Join-Path $screenshots 'ArtishaConnect-overview.png'
if (-not (Test-Path $overview)) {
    if (Test-Path $docsOverview) { Copy-PublicAsset $docsOverview $overview }
    else { throw "Не найден обзорный скриншот: $docsOverview" }
}
$publicNames = @(
    "ArtishaConnect-$Version-arm64-v8a.apk",
    "ArtishaConnect-$Version-armeabi-v7a.apk",
    "ArtishaConnect-$Version-x86_64.apk",
    "ArtishaConnect-$Version-universal.apk",
    'latest.json',
    "ArtishaConnect-$Version-source.zip",
    'ArtishaConnect-overview.png'
)
$checksumLines = foreach ($n in $publicNames) {
    "$(Get-Sha256 (Join-Path $ReleaseDir $n))  $n"
}
$checksumPath = Join-Path $ReleaseDir 'SHA256SUMS.txt'
[System.IO.File]::WriteAllText($checksumPath, (($checksumLines -join "`n") + "`n"), (New-Object System.Text.UTF8Encoding($false)))

Write-Host "Готово к публикации: $ReleaseDir"
Write-Host "  latest.json       $(Get-Sha256 $manifestPath)"
Write-Host "  source (clean)    $sourceHash  ($([math]::Round((Get-Item $sourceZip).Length / 1MB, 2)) МБ)"

if ($SkipUpload) {
    Write-Host 'SkipUpload: загрузка в GitHub пропущена. Манифест и файлы подготовлены локально.'
    return
}

# --- 6. Токен ---
function Resolve-GitHubToken {
    if ($Token) { return $Token }
    if ($env:GITHUB_TOKEN) { return $env:GITHUB_TOKEN }
    $gh = Get-Command gh -ErrorAction SilentlyContinue
    if ($gh) {
        try { $t = (& $gh.Source auth token 2>$null | Select-Object -First 1); if ($t) { return $t.Trim() } } catch { }
    }
    # Git Credential Manager can be called directly (works even when Git's bundled sh helper is unavailable).
    foreach ($gcm in @('git-credential-manager', 'git-credential-manager.exe', 'C:\Program Files\Git\ucrt64\bin\git-credential-manager.exe')) {
        try {
            $gcmOut = "protocol=https`nhost=github.com`n`n" | & $gcm get 2>$null
            $gcmLine = $gcmOut | Where-Object { $_ -match '^password=' } | Select-Object -First 1
            if ($gcmLine) { return $gcmLine.Substring(9) }
        } catch { }
    }
    try {
        $cred = "protocol=https`nhost=github.com`n`n" | git credential fill 2>$null
        $line = $cred | Where-Object { $_ -match '^password=' } | Select-Object -First 1
        if ($line) { return $line.Substring(9) }
    } catch { }
    throw 'GitHub token не найден. Задайте GITHUB_TOKEN (scope repo) или войдите через git/gh.'
}
$token = Resolve-GitHubToken
$headers = @{
    Authorization          = "Bearer $token"
    'User-Agent'           = $userAgent
    Accept                 = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
}
function Invoke-GitHub([string]$Method, [string]$Uri, $Body = $null) {
    $params = @{ Method = $Method; Uri = $Uri; Headers = $headers; TimeoutSec = 120 }
    if ($null -ne $Body) { $params.Body = ($Body | ConvertTo-Json -Depth 8); $params.ContentType = 'application/json; charset=utf-8' }
    return Invoke-RestMethod @params
}

# --- 7. Проверяем репозиторий и существующий релиз ---
try { $repoInfo = Invoke-GitHub GET "$apiBase/repos/$Repo" }
catch { throw "Репозиторий $Repo недоступен: $($_.Exception.Message)" }
$branch = $repoInfo.default_branch
$existing = $null
try { $existing = Invoke-GitHub GET "$apiBase/repos/$Repo/releases/tags/$tag" } catch { if ($_.Exception.Response.StatusCode.value__ -ne 404) { throw } }
if ($existing) { throw "Релиз $tag уже существует. Увеличьте versionCode/versionName и соберите новую версию или удалите черновик вручную." }

# --- 8. Создаём релиз и загружаем ассеты ---
$manifestUrl = if ($Prerelease) {
    "https://github.com/$Repo/releases/download/$tag/latest.json"
} else {
    "https://github.com/$Repo/releases/latest/download/latest.json"
}
$releaseNotice = if ($Prerelease) {
    "Это тестовый pre-release. Он не становится latest и не доставляется установленным стабильным версиям автоматически.`nМанифест тестовой сборки: $manifestUrl"
} else {
    "Публичный канал обновлений: $manifestUrl"
}
$releaseBody = @"
Artisha Connect $Version (versionCode $VersionCode).

$releaseNotes

$releaseNotice
Исходный код этого релиза (GPLv3, без ключей подписи): ArtishaConnect-$Version-source.zip
"@
$releasePayload = @{
    tag_name = $tag
    target_commitish = $branch
    name = "Artisha Connect $Version"
    body = $releaseBody
    draft = $true
    prerelease = [bool]$Prerelease
}
Write-Host "Создаём черновик GitHub Release $tag в $Repo…"
$release = Invoke-GitHub POST "$apiBase/repos/$Repo/releases" $releasePayload
$releaseId = $release.id
Write-Host "  release id=$releaseId  html=$($release.html_url)"

function Upload-ReleaseAsset([string]$FilePath, [string]$ContentType) {
    $name = [System.IO.Path]::GetFileName($FilePath)
    $encoded = [uri]::EscapeDataString($name)
    $uri = "$uploadBase/repos/$Repo/releases/$releaseId/assets?name=$encoded"
    $size = (Get-Item -LiteralPath $FilePath).Length
    Write-Host "  ↑ $name ($([math]::Round($size / 1MB, 2)) МБ)…"
    $params = @{
        Method = 'Post'; Uri = $uri; Headers = $headers; InFile = $FilePath; ContentType = $ContentType; TimeoutSec = 900
    }
    $result = Invoke-RestMethod @params
    if ($result.state -ne 'uploaded' -or $result.name -ne $name) { throw "Не удалось загрузить $name (state=$($result.state))" }
    Write-Host "    ok, id=$($result.id)"
}

Upload-ReleaseAsset $manifestPath 'application/json'
Upload-ReleaseAsset $checksumPath 'text/plain; charset=utf-8'
foreach ($abi in @('universal', 'arm64-v8a', 'armeabi-v7a', 'x86_64')) {
Upload-ReleaseAsset (Join-Path $ReleaseDir "ArtishaConnect-$Version-$abi.apk") 'application/vnd.android.package-archive'
}
Upload-ReleaseAsset $sourceZip 'application/zip'
Upload-ReleaseAsset $overview 'image/png'

# Публикуем только после того, как все ассеты загружены: /releases/latest никогда не увидит полупустой релиз.
$publishPayload = if ($Prerelease) {
    @{ draft = $false; prerelease = $true; make_latest = 'false' }
} else {
    @{ draft = $false; prerelease = $false; make_latest = 'true' }
}
$published = Invoke-GitHub PATCH "$apiBase/repos/$Repo/releases/$releaseId" $publishPayload

Write-Host ''
$kind = if ($Prerelease) { 'Pre-release (тестовая сборка)' } else { 'Релиз' }
Write-Host "$kind опубликован: $($published.html_url)"
Write-Host "Манифест: $manifestUrl"
