# Publishes the built Vantuz jar to the Kpa6ov/vantuz update channel and pushes it.
# origin (including any separate push URL) MUST point exactly to the new Vantuz
# repository https://github.com/Kpa6ov/vantuz(.git) or git@github.com:Kpa6ov/vantuz(.git),
# NEVER to the permanent legacy bridge feed (Kpa6ov/cheatclient) or any fork.
# The script checks the push URL and refuses anything but the official address, and refuses to publish when src/,
# build.gradle or settings.gradle have uncommitted changes (this script commits
# only dist/ and gradle.properties; for the first full release use PUBLISH.md).
#   .\publish.ps1                        - publish the current mod_version
#   .\publish.ps1 -Bump 1.0.3            - set a new version first, then publish
#   .\publish.ps1 -Changes "a","b"       - explicit change lines for the manifest
#   .\publish.ps1 -NoPush                - prepare dist/ and commit locally only
param(
    [string]$Bump = "",
    [string[]]$Changes = @(),
    [string]$ChangesFile = "",
    [string]$Notes = "",
    [switch]$NoPush
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$rawBase = "https://raw.githubusercontent.com/Kpa6ov/vantuz/main/dist"

function Assert-SourcesCommitted {
    # A release built from dirty sources would publish a JAR that matches no commit.
    $dirty = @(git -C $root status --porcelain -- src build.gradle settings.gradle)
    if ($LASTEXITCODE -ne 0) { throw "Не удалось проверить состояние git; публикация остановлена" }
    if ($dirty.Count -gt 0) {
        $dirty | ForEach-Object { Write-Host $_ }
        throw "В src, build.gradle или settings.gradle есть незакоммиченные изменения; закоммитьте исходники перед публикацией"
    }
}

function Assert-PushOrigin {
    # Inspect the PUSH url: remote.origin.pushurl may differ from the fetch URL.
    # The legacy cheatclient repository permanently serves the bridge feed only.
    $origin = (git -C $root remote get-url --push origin 2>$null)
    if ($LASTEXITCODE -ne 0 -or -not $origin) {
        throw "push-URL origin не настроен; настройте origin на https://github.com/Kpa6ov/vantuz.git"
    }
    $origin = $origin.Trim()
    $official = ($origin -match '^https://github\.com/Kpa6ov/vantuz(?:\.git)?/?$') -or
                ($origin -match '^git@github\.com:Kpa6ov/vantuz(?:\.git)?$')
    if ($official) { return }
    if ($origin -match 'Kpa6ov/cheatclient') {
        throw "push-URL origin указывает на legacy-фид cheatclient ($origin); Vantuz туда публиковать нельзя. Переключите origin и push-URL на https://github.com/Kpa6ov/vantuz.git: git remote set-url origin https://github.com/Kpa6ov/vantuz.git; git remote set-url --push origin https://github.com/Kpa6ov/vantuz.git"
    }
    throw "push-URL origin не является официальным репозиторием Vantuz ($origin). Разрешён только https://github.com/Kpa6ov/vantuz (с .git и завершающим /) или git@github.com:Kpa6ov/vantuz(.git). Переключите origin и push-URL: git remote set-url origin https://github.com/Kpa6ov/vantuz.git; git remote set-url --push origin https://github.com/Kpa6ov/vantuz.git"
}

Assert-SourcesCommitted

# powershell -File flattens arrays into one string, so a file is the reliable way
# to pass a multi-line change list from the command line.
if ($ChangesFile -and (Test-Path $ChangesFile)) {
    # Windows PowerShell reads UTF-8 files as ANSI without this and mangles text.
    $Changes = @(Get-Content $ChangesFile -Encoding UTF8 | Where-Object { $_.Trim() })
}

if ($Bump) {
    $props = Get-Content "$root\gradle.properties"
    $props = $props | ForEach-Object {
        if ($_ -match '^\s*mod_version\s*=') { "mod_version=$Bump" } else { $_ }
    }
    [System.IO.File]::WriteAllText("$root\gradle.properties", ($props -join "`n"),
        (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "version -> $Bump"
}

$version = (Get-Content "$root\gradle.properties" |
    Where-Object { $_ -match '^\s*mod_version\s*=' }) -replace '^\s*mod_version\s*=\s*', ''
$version = $version.Trim()
if (-not $version) { throw "mod_version is not set in gradle.properties" }

& "$root\gradlew.bat" build --console=plain | Select-String -Pattern 'BUILD' | ForEach-Object { $_.Line }

if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }
$jar = Join-Path $root "build\libs\vantuz-$version.jar"
if (-not (Test-Path $jar)) { throw "jar not found: $jar" }

$dist = Join-Path $root "dist"
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$target = Join-Path $dist "vantuz-$version.jar"
Copy-Item $jar $target -Force

$hash = (Get-FileHash $target -Algorithm SHA256).Hash.ToLower()

if (-not $Changes) {
    # Everything since the previous release commit becomes the change list.
    $lastRelease = (git -C $root log --grep "^Release " -n 1 --format=%H) 2>$null
    $range = if ($lastRelease) { "$lastRelease..HEAD" } else { "-20" }
    $Changes = @(git -C $root log --no-merges --format=%s $range 2>$null |
        Where-Object { $_ -and $_ -notmatch '^Release |^DEVLOG' } | Select-Object -First 12)
}
if (-not $Changes) { $Changes = @("Обновление $version") }

$manifest = [ordered]@{
    version = $version
    url     = "$rawBase/vantuz-$version.jar"
    sha256  = $hash
    notes   = $Notes
    changes = @($Changes)
    built   = (Get-Date).ToString("yyyy-MM-dd HH:mm")
} | ConvertTo-Json -Depth 4

# No BOM: Gson and ConvertFrom-Json both choke on it.
[System.IO.File]::WriteAllText((Join-Path $dist "latest.json"), $manifest,
    (New-Object System.Text.UTF8Encoding($false)))

# Old builds only bloat the repository, the updater always takes latest.json.
Get-ChildItem $dist -Filter "vantuz-*.jar" |
    Where-Object { $_.Name -ne "vantuz-$version.jar" } |
    Remove-Item -Force
# Drop release artifacts published under the old repository/mod name.
Get-ChildItem $dist -Filter "cheatclient-*.jar" | Remove-Item -Force

Write-Host "published $version ($([math]::Round((Get-Item $target).Length / 1kb)) KB, sha $($hash.Substring(0, 12)))"
$Changes | ForEach-Object { Write-Host "  - $_" }

# Changelog history, so a client two versions behind sees everything it missed.
$historyPath = Join-Path $dist "changelog.json"
$history = @()
if (Test-Path $historyPath) {
    try {
        $history = @(Get-Content $historyPath -Raw -Encoding UTF8 | ConvertFrom-Json | ForEach-Object { $_ })
    } catch {
        $history = @()
    }
}
$history = @([pscustomobject]@{ version = $version; changes = @($Changes) }) + @($history | Where-Object { $_.version -ne $version })
$history = @($history | Select-Object -First 20)
[System.IO.File]::WriteAllText($historyPath, (ConvertTo-Json -InputObject @($history) -Depth 10),
    (New-Object System.Text.UTF8Encoding($false)))

if (-not $NoPush) { Assert-PushOrigin }
git -C $root add dist gradle.properties
git -C $root commit -m "Release $version" | Out-Null
if (-not $NoPush) {
    git -C $root push origin main
    if ($LASTEXITCODE -ne 0) { throw "git push не удался" }
    Write-Host "pushed"
}
