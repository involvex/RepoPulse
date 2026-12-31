#Requires -Version 5.1
<#
.SYNOPSIS
  Bump the RepoPulse app version, write a changelog, tag, and push.

.DESCRIPTION
  Reads the current fallback version from app/build.gradle.kts, computes the next
  version, updates those fallbacks, generates a CHANGELOG.md section from
  Conventional Commits since the previous tag, commits, creates an annotated
  v-prefixed tag, and pushes main plus the tag.

.PARAMETER Version
  Explicit target version. A leading v is stripped. An optional prerelease suffix
  such as 1.2.0-beta.1 is passed through. Takes precedence over -Bump.

.PARAMETER Bump
  Patch, Minor, or Major increment from the latest vX.Y.Z tag. Used when -Version
  is omitted. Default: Patch.

.PARAMETER SkipTests
  Skip the pre-tag unit test and debug APK run. Tests run by default.

.PARAMETER DryRun
  Print the planned version, gradle fallbacks, changelog section, and git
  commands. Does not write files, commit, tag, or push.
#>
[CmdletBinding()]
param(
  [Parameter(Position = 0)]
  [string]$Version,

  [ValidateSet('Patch', 'Minor', 'Major')]
  [string]$Bump = 'Patch',

  [switch]$SkipTests,

  [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Write-Step {
  param([string]$Message)
  Write-Host "==> $Message"
}

function Invoke-Git {
  param(
    [Parameter(Mandatory = $true)]
    [string[]]$GitArgs
  )
  $output = & git @GitArgs 2>&1
  if ($LASTEXITCODE -ne 0) {
    $text = ($output | Out-String).Trim()
    throw "git $($GitArgs -join ' ') failed (exit $LASTEXITCODE): $text"
  }
  return $output
}

function Get-GitText {
  param(
    [Parameter(Mandatory = $true)]
    [string[]]$GitArgs
  )
  $output = Invoke-Git -GitArgs $GitArgs
  if ($null -eq $output) { return '' }
  return (($output | ForEach-Object { "$_" }) -join "`n").Trim()
}

function Get-Utf8NoBomEncoding {
  return New-Object System.Text.UTF8Encoding $false
}

function Read-Utf8File {
  param([string]$Path)
  return [System.IO.File]::ReadAllText($Path)
}

function Write-Utf8File {
  param(
    [string]$Path,
    [string]$Content
  )
  $existing = ''
  if (Test-Path $Path) {
    $existing = [System.IO.File]::ReadAllText($Path)
  }
  $newline = if ($existing -match "`r`n") { "`r`n" } else { "`n" }
  $normalized = $Content -replace "`r`n", "`n" -replace "`n", $newline
  if (-not $normalized.EndsWith($newline)) {
    $normalized += $newline
  }
  [System.IO.File]::WriteAllText($Path, $normalized, (Get-Utf8NoBomEncoding))
}

function Parse-SemVer {
  param(
    [Parameter(Mandatory = $true)]
    [string]$Raw,
    [switch]$AllowMissingV
  )

  $value = $Raw.Trim()
  if ($value.StartsWith('v') -or $value.StartsWith('V')) {
    $value = $value.Substring(1)
  } elseif (-not $AllowMissingV) {
    throw "Version '$Raw' must start with v when parsed from a tag."
  }

  if ($value -notmatch '^(?<major>\d+)\.(?<minor>\d+)\.(?<patch>\d+)(?<pre>-[0-9A-Za-z.-]+)?$') {
    throw "Version '$Raw' is not valid semver (expected MAJOR.MINOR.PATCH with an optional prerelease suffix)."
  }

  $major = [int]$Matches.major
  $minor = [int]$Matches.minor
  $patch = [int]$Matches.patch
  if ($minor -gt 99 -or $patch -gt 99) {
    throw "Version '$Raw' has minor or patch greater than 99, which would collide in versionCode (major*10000+minor*100+patch)."
  }

  $pre = ''
  if ($Matches.ContainsKey('pre') -and $Matches.pre) {
    $pre = $Matches.pre
  }

  $core = "$major.$minor.$patch"
  $name = if ($pre) { "$core$pre" } else { $core }
  $code = ($major * 10000) + ($minor * 100) + $patch
  if ($code -lt 1) { $code = 1 }

  return [pscustomobject]@{
    Raw          = $Raw
    Name         = $name
    Core         = $core
    Major        = $major
    Minor        = $minor
    Patch        = $patch
    Prerelease   = $pre
    Tag          = "v$name"
    VersionCode  = $code
  }
}

function Compare-SemVer {
  param(
    [Parameter(Mandatory = $true)]$Left,
    [Parameter(Mandatory = $true)]$Right
  )
  foreach ($field in @('Major', 'Minor', 'Patch')) {
    if ($Left.$field -lt $Right.$field) { return -1 }
    if ($Left.$field -gt $Right.$field) { return 1 }
  }
  $leftPre = [string]$Left.Prerelease
  $rightPre = [string]$Right.Prerelease
  if (-not $leftPre -and -not $rightPre) { return 0 }
  if (-not $leftPre -and $rightPre) { return 1 }
  if ($leftPre -and -not $rightPre) { return -1 }
  return [string]::CompareOrdinal($leftPre, $rightPre)
}

function Get-LatestVersionTag {
  $tags = @(Invoke-Git -GitArgs @('tag', '-l', 'v*', '--sort=-v:refname'))
  foreach ($tag in $tags) {
    $name = "$tag".Trim()
    if (-not $name) { continue }
    try {
      $parsed = Parse-SemVer -Raw $name
      if (-not $parsed.Prerelease) {
        return $parsed
      }
    } catch {
      continue
    }
  }
  throw 'No vMAJOR.MINOR.PATCH tag found. Create an initial tag before running this script.'
}

function Get-GradleFallbacks {
  param([string]$GradlePath)
  $content = Read-Utf8File -Path $GradlePath
  $nameMatch = [regex]::Match($content, 'versionName\s*=\s*System\.getenv\("VERSION_NAME"\)\s*\?:\s*"([^"]+)"')
  $codeMatch = [regex]::Match($content, 'versionCode\s*=\s*System\.getenv\("VERSION_CODE"\)\?\.toIntOrNull\(\)\s*\?:\s*(\d+)')
  if (-not $nameMatch.Success) {
    throw "Could not parse versionName fallback from $GradlePath"
  }
  if (-not $codeMatch.Success) {
    throw "Could not parse versionCode fallback from $GradlePath"
  }
  return [pscustomobject]@{
    Content     = $content
    VersionName = $nameMatch.Groups[1].Value
    VersionCode = [int]$codeMatch.Groups[1].Value
  }
}

function Set-GradleFallbacks {
  param(
    [string]$Content,
    [string]$VersionName,
    [int]$VersionCode
  )
  $updated = [regex]::Replace(
    $Content,
    'versionCode\s*=\s*System\.getenv\("VERSION_CODE"\)\?\.toIntOrNull\(\)\s*\?:\s*\d+',
    "versionCode = System.getenv(`"VERSION_CODE`")?.toIntOrNull() ?: $VersionCode"
  )
  $updated = [regex]::Replace(
    $updated,
    'versionName\s*=\s*System\.getenv\("VERSION_NAME"\)\s*\?:\s*"[^"]+"',
    "versionName = System.getenv(`"VERSION_NAME`") ?: `"$VersionName`""
  )
  return $updated
}

function Get-NextBumpVersion {
  param(
    [Parameter(Mandatory = $true)]$Current,
    [Parameter(Mandatory = $true)][string]$BumpKind
  )
  switch ($BumpKind) {
    'Major' { $next = "$($Current.Major + 1).0.0" }
    'Minor' { $next = "$($Current.Major).$($Current.Minor + 1).0" }
    default { $next = "$($Current.Major).$($Current.Minor).$($Current.Patch + 1)" }
  }
  return Parse-SemVer -Raw $next -AllowMissingV
}

function ConvertTo-ChangelogBullet {
  param([string]$Subject)
  $trimmed = $Subject.Trim()
  if ($trimmed -match '^(?<type>[A-Za-z]+)(?:\([^)]+\))?!?:\s*(?<rest>.+)$') {
    return $Matches.rest.Trim()
  }
  return $trimmed
}

function Get-ChangelogGroup {
  param([string]$Subject)
  $trimmed = $Subject.Trim()
  if ($trimmed -match '^(?<type>[A-Za-z]+)(?:\([^)]+\))?!?:') {
    $type = $Matches.type.ToLowerInvariant()
    switch ($type) {
      'feat' { return 'Added' }
      'fix' { return 'Fixed' }
      'perf' { return 'Changed' }
      'refactor' { return 'Changed' }
      'test' { return 'Internal' }
      'build' { return 'Internal' }
      'ci' { return 'Internal' }
      'chore' { return 'Internal' }
      'docs' { return 'Internal' }
      default { return 'Changed' }
    }
  }
  if ($trimmed -match '(?i)\b(bump|dependabot|deps)\b') {
    return 'Internal'
  }
  return 'Changed'
}

function New-ChangelogSection {
  param(
    [Parameter(Mandatory = $true)][string]$VersionName,
    [Parameter(Mandatory = $true)][string]$DateStamp,
    [Parameter(Mandatory = $true)][string]$PrevTag
  )

  $logArgs = @('log', '--no-merges', '--format=%s', "$PrevTag..HEAD")
  $subjects = @(Invoke-Git -GitArgs $logArgs | ForEach-Object { "$_".Trim() } | Where-Object { $_ })

  $groups = [ordered]@{
    Added    = New-Object System.Collections.Generic.List[string]
    Fixed    = New-Object System.Collections.Generic.List[string]
    Changed  = New-Object System.Collections.Generic.List[string]
    Internal = New-Object System.Collections.Generic.List[string]
  }
  $seen = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::OrdinalIgnoreCase)

  foreach ($subject in $subjects) {
    $bullet = ConvertTo-ChangelogBullet -Subject $subject
    if (-not $bullet) { continue }
    if (-not $seen.Add($bullet)) { continue }
    $group = Get-ChangelogGroup -Subject $subject
    $groups[$group].Add($bullet)
  }

  $lines = New-Object System.Collections.Generic.List[string]
  $lines.Add("## [$VersionName] - $DateStamp")
  $lines.Add('')

  $wroteGroup = $false
  foreach ($name in $groups.Keys) {
    $items = $groups[$name]
    if ($items.Count -eq 0) { continue }
    if ($wroteGroup) { $lines.Add('') }
    $lines.Add("### $name")
    $lines.Add('')
    foreach ($item in $items) {
      $lines.Add("- $item")
    }
    $wroteGroup = $true
  }

  if (-not $wroteGroup) {
    $lines.Add('- No user-facing changes since the previous tag.')
  }

  return ($lines -join "`n")
}

function Merge-Changelog {
  param(
    [string]$Existing,
    [string]$Section
  )

  $header = @"
# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]
"@

  $body = $Existing
  if ([string]::IsNullOrWhiteSpace($body)) {
    $body = $header
  }

  $normalized = ($body -replace "`r`n", "`n").TrimEnd() + "`n"
  if ($normalized -notmatch '(?m)^## \[Unreleased\]\s*$') {
    if ($normalized -match '(?m)^# Changelog\s*$') {
      $normalized = $normalized.TrimEnd() + "`n`n## [Unreleased]`n"
    } else {
      $normalized = ($header.TrimEnd() + "`n`n" + $normalized.TrimStart()).TrimEnd() + "`n"
    }
  }

  $sectionNorm = ($Section -replace "`r`n", "`n").Trim()
  $pattern = '(?m)^## \[Unreleased\]\s*$'
  if ($normalized -notmatch $pattern) {
    throw 'CHANGELOG.md is missing a ## [Unreleased] heading.'
  }

  $replacement = "## [Unreleased]`n`n$sectionNorm`n"
  $updated = [regex]::Replace($normalized, $pattern, $replacement, 1)
  return $updated.TrimEnd() + "`n"
}

function Test-TagExists {
  param([string]$Tag)
  & git rev-parse -q --verify "refs/tags/$Tag" | Out-Null
  if ($LASTEXITCODE -eq 0) { return $true }
  $remote = Get-GitText -GitArgs @('ls-remote', '--tags', 'origin', "refs/tags/$Tag")
  return [bool]$remote
}

function Ensure-Java21 {
  $javaHome = $env:JAVA_HOME
  $candidate = 'C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot'
  $needsSwitch = $true
  if ($javaHome -and (Test-Path (Join-Path $javaHome 'bin\java.exe'))) {
    $ver = & (Join-Path $javaHome 'bin\java.exe') -version 2>&1 | Out-String
    if ($ver -match 'version "2[1-9]') {
      $needsSwitch = $false
    }
  }
  if ($needsSwitch -and (Test-Path (Join-Path $candidate 'bin\java.exe'))) {
    $env:JAVA_HOME = $candidate
    $env:Path = "$candidate\bin;$env:Path"
    Write-Host "Using JAVA_HOME=$candidate for unit tests."
  }
}

function Write-RecoveryHelp {
  param(
    [string]$Tag,
    [string]$Branch,
    [bool]$Committed,
    [bool]$Tagged
  )
  Write-Host ''
  Write-Host 'Release did not finish. Do not reset automatically. Recover with:'
  if ($Committed -and -not $Tagged) {
    Write-Host "  git tag -a $Tag -m `"RepoPulse $Tag`""
    Write-Host "  git push origin $Branch $Tag"
  } elseif ($Tagged) {
    Write-Host "  git push origin $Branch $Tag"
  } else {
    Write-Host '  git status'
    Write-Host '  git restore app/build.gradle.kts CHANGELOG.md'
  }
}

$repoRoot = Get-GitText -GitArgs @('rev-parse', '--show-toplevel')
if (-not $repoRoot) {
  throw 'Not inside a git repository.'
}
Set-Location $repoRoot

$gradlePath = Join-Path $repoRoot 'app\build.gradle.kts'
$changelogPath = Join-Path $repoRoot 'CHANGELOG.md'
if (-not (Test-Path $gradlePath)) {
  throw "Missing $gradlePath"
}

Write-Step 'Preflight'

$branch = Get-GitText -GitArgs @('rev-parse', '--abbrev-ref', 'HEAD')
if ($branch -ne 'main') {
  throw "Releases must be cut from main (current branch: $branch)."
}

$dirty = Get-GitText -GitArgs @('status', '--porcelain')
if ($dirty) {
  throw "Working tree is not clean:`n$dirty"
}

Write-Step 'Fetching origin and tags'
Invoke-Git -GitArgs @('fetch', 'origin', '--tags') | Out-Null

$behind = [int](Get-GitText -GitArgs @('rev-list', '--count', 'HEAD..origin/main'))
if ($behind -gt 0) {
  throw "HEAD is $behind commit(s) behind origin/main. Pull before releasing."
}

$ahead = @(Invoke-Git -GitArgs @('log', '--oneline', 'origin/main..HEAD') | ForEach-Object { "$_" } | Where-Object { $_ })
if ($ahead.Count -gt 0) {
  Write-Host 'Local commits ahead of origin/main will be included in this release:'
  $ahead | ForEach-Object { Write-Host "  $_" }
}

$latest = Get-LatestVersionTag
$gradle = Get-GradleFallbacks -GradlePath $gradlePath

$explicitVersion = $PSBoundParameters.ContainsKey('Version') -and -not [string]::IsNullOrWhiteSpace($Version)
if ($explicitVersion) {
  $target = Parse-SemVer -Raw $Version -AllowMissingV
} else {
  $target = Get-NextBumpVersion -Current $latest -BumpKind $Bump
}

if ((Compare-SemVer -Left $target -Right $latest) -le 0) {
  throw "Target version $($target.Name) is not greater than latest tag $($latest.Tag)."
}

$gradleName = $gradle.VersionName
$tagNameOnly = $latest.Name
$versionsMatch = ($gradleName -eq $tagNameOnly) -or ($gradleName -eq $latest.Core)
if (-not $versionsMatch) {
  $mismatch = "Gradle fallback versionName '$gradleName' does not match latest tag $($latest.Tag)."
  if (-not $explicitVersion) {
    throw "$mismatch Re-run with -Version to resync, or fix app/build.gradle.kts first."
  }
  Write-Warning "$mismatch Continuing because -Version was provided; the new version will resync the fallback."
}

if (Test-TagExists -Tag $target.Tag) {
  throw "Tag $($target.Tag) already exists locally or on origin."
}

Write-Host "Latest tag: $($latest.Tag)"
Write-Host "Target:     $($target.Tag) (versionName=$($target.Name), versionCode=$($target.VersionCode))"
Write-Host "Gradle now: versionName=$($gradle.VersionName) versionCode=$($gradle.VersionCode)"

$updatedGradle = Set-GradleFallbacks -Content $gradle.Content -VersionName $target.Name -VersionCode $target.VersionCode
$dateStamp = Get-Date -Format 'yyyy-MM-dd'
$section = New-ChangelogSection -VersionName $target.Name -DateStamp $dateStamp -PrevTag $latest.Tag
$existingChangelog = ''
if (Test-Path $changelogPath) {
  $existingChangelog = Read-Utf8File -Path $changelogPath
}
$updatedChangelog = Merge-Changelog -Existing $existingChangelog -Section $section

if (-not $SkipTests) {
  Ensure-Java21
  Write-Step "Running unit tests and assembling debug APK for $($target.Name)"
  $env:VERSION_NAME = $target.Name
  $env:VERSION_CODE = "$($target.VersionCode)"
  $gradlew = Join-Path $repoRoot 'gradlew.bat'
  if (-not (Test-Path $gradlew)) {
    throw "Missing $gradlew"
  }
  & $gradlew ':app:testDebugUnitTest' ':app:assembleDebug'
  if ($LASTEXITCODE -ne 0) {
    throw "Gradle tests/assemble failed with exit code $LASTEXITCODE"
  }
}

Write-Host ''
Write-Host 'Planned gradle fallbacks:'
Write-Host "  versionName = `"$($target.Name)`""
Write-Host "  versionCode = $($target.VersionCode)"
Write-Host ''
Write-Host 'Planned changelog section:'
Write-Host $section
Write-Host ''
Write-Host 'Planned git commands:'
Write-Host "  git add app/build.gradle.kts CHANGELOG.md"
Write-Host "  git commit -m `"chore(release): $($target.Tag)`""
Write-Host "  git tag -a $($target.Tag) -m `"RepoPulse $($target.Tag)`""
Write-Host "  git push origin main $($target.Tag)"

if ($DryRun) {
  Write-Host ''
  Write-Host 'Dry run complete. No files were written, and nothing was committed, tagged, or pushed.'
  exit 0
}

$committed = $false
$tagged = $false
try {
  Write-Step 'Writing version and changelog'
  Write-Utf8File -Path $gradlePath -Content $updatedGradle
  Write-Utf8File -Path $changelogPath -Content $updatedChangelog

  Invoke-Git -GitArgs @('add', '--', 'app/build.gradle.kts', 'CHANGELOG.md') | Out-Null
  $commitMessage = "chore(release): $($target.Tag)"
  Invoke-Git -GitArgs @('commit', '-m', $commitMessage) | Out-Null
  $committed = $true

  Invoke-Git -GitArgs @('tag', '-a', $target.Tag, '-m', "RepoPulse $($target.Tag)") | Out-Null
  $tagged = $true

  Write-Step "Pushing main and $($target.Tag)"
  Invoke-Git -GitArgs @('push', 'origin', 'main', $target.Tag) | Out-Null

  $remoteTag = Get-GitText -GitArgs @('ls-remote', '--tags', 'origin', "refs/tags/$($target.Tag)")
  if (-not $remoteTag) {
    throw "Push reported success but origin is missing refs/tags/$($target.Tag)."
  }

  $remoteUrl = Get-GitText -GitArgs @('remote', 'get-url', 'origin')
  $github = $remoteUrl -replace '\.git$', '' -replace '^git@github.com:', 'https://github.com/'
  Write-Host ''
  Write-Host "Released $($target.Tag)"
  Write-Host "Release workflow: $github/actions/workflows/release.yml"
  Write-Host "GitHub Release:   $github/releases/tag/$($target.Tag)"
} catch {
  Write-RecoveryHelp -Tag $target.Tag -Branch $branch -Committed $committed -Tagged $tagged
  throw
}
