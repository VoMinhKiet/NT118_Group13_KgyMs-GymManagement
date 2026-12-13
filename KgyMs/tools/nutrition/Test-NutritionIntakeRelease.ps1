#Requires -Version 5.1
[CmdletBinding()]
param(
    [string] $RulesExport,
    [string] $ResumeDirectory,
    [switch] $Calendar,
    [switch] $Build,
    [string] $Jbr = 'C:\Program Files\Android\Android Studio\jbr'
)

$ErrorActionPreference = 'Stop'
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
if ($ResumeDirectory -and $RulesExport) { throw 'Supply either -ResumeDirectory or -RulesExport.' }
if ($ResumeDirectory) {
    $resumeReceipt = Join-Path $ResumeDirectory 'emulator-validation.json'
    $resumeScope = (Get-Content -LiteralPath $resumeReceipt -Raw | ConvertFrom-Json).scope
    if ($Calendar -and $resumeScope -cne 'Calendar') { throw 'This review does not cover the calendar.' }
    $Calendar = $resumeScope -ceq 'Calendar'
}
$out = if ($ResumeDirectory) { (Resolve-Path -LiteralPath $ResumeDirectory).Path } else {
    $path = Join-Path ([IO.Path]::GetTempPath()) ('KgyMs-M4-review-' + [guid]::NewGuid().ToString('n'))
    (New-Item -ItemType Directory -Path $path).FullName
}
$report = Join-Path $out 'report.txt'
$utf8 = [Text.UTF8Encoding]::new($false)
$runner = Join-Path $repo 'firebase-tests/scripts/nutrition-intake-production.mjs'
function Note([string] $Line) {
    Write-Host $Line
    Add-Content -LiteralPath $report -Value $Line -Encoding UTF8
}
function Check([string] $Step, [int] $Code) {
    if ($Code -ne 0) { throw "$Step failed (exit $Code)." }
    Note "PASS $Step"
}
function Gradle([string] $Name, [string[]] $Tasks) {
    $logFile = Join-Path $out ($Name + '.log')
    $prior = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        & .\gradlew.bat @Tasks --no-configuration-cache 2>&1 | Tee-Object -FilePath $logFile
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $prior }
    Check $Name $code
}

function ResumeEvidence {
    $previous = Get-Content -LiteralPath $report -Raw -Encoding UTF8
    $inputs = @('KgyMs/app', 'KgyMs/gradle', 'KgyMs/gradle.properties', 'KgyMs/build.gradle.kts',
        'KgyMs/settings.gradle.kts', 'KgyMs/gradlew', 'KgyMs/gradlew.bat')
    $status = @(git status --porcelain -- $inputs)
    if ($LASTEXITCODE -ne 0 -or $status.Count -ne 0) { throw 'Build inputs have uncommitted changes. Run a fresh review.' }
    $epoch = git log -1 --format=%ct -- $inputs
    if ($LASTEXITCODE -ne 0 -or !$epoch) { throw 'Could not identify the checked-in build inputs.' }
    $changedAt = [DateTimeOffset]::FromUnixTimeSeconds([long]$epoch).UtcDateTime
    foreach ($name in @('debug', 'personal-plan-emulator', 'member-integration-emulator')) {
        $log = Get-Item -LiteralPath (Join-Path $out ($name + '.log'))
        if ($previous -notmatch ('(?m)^PASS ' + $name + '\s*$') -or
            (Get-Content -LiteralPath $log.FullName -Raw) -notmatch '(?m)^BUILD SUCCESSFUL\b' -or
            $log.LastWriteTimeUtc -lt $changedAt) {
            throw "Cannot reuse $name. The successful log is missing or predates the build inputs."
        }
    }
    node $runner ValidateReview $out
    Check 'existing Rules evidence and hashes' $LASTEXITCODE
    Note 'REUSED isolated Database Emulator, Debug, Personal Plan Emulator and Member Integration Emulator.'
}

function BuildReleaseAndPilot {
    Gradle 'release-tasks' @(':app:tasks', '--all', '--console=plain')
    $registered = Get-Content -LiteralPath (Join-Path $out 'release-tasks.log') -Raw
    if ($registered -notmatch '(?m)^\s*(?::?app:)?assembleRelease(?:\s|$)') {
        throw 'Gradle did not list the required assembleRelease task.'
    }
    $releaseTasks = @(':app:assembleRelease')
    if ($registered -match '(?m)^\s*(?::?app:)?testReleaseUnitTest(?:\s|$)') {
        $releaseTasks += ':app:testReleaseUnitTest'
    } else {
        Note 'NOT CONFIGURED Release unit tests (:app:testReleaseUnitTest).'
    }
    Gradle 'release-build' $releaseTasks
    $release = @(Get-ChildItem -LiteralPath '.\app\build\outputs\apk\release' -File -Filter '*.apk')
    if ($release.Count -eq 0) { throw 'Release build did not produce an APK.' }
    foreach ($apk in $release) { Note "Release APK: $($apk.FullName)" }

    $pilotTasks = @(':app:assembleDebug', '-PnutritionIntakeSync=true',
        '-PmemberRemotePhotos=true', '-PnutritionRemotePhotos=true')
    $flags = @('NUTRITION_INTAKE_SYNC', 'NUTRITION_REMOTE_PHOTOS', 'EXERCISE_REMOTE_PHOTOS')
    if ($Calendar) {
        $pilotTasks += '-PnutritionCalendarSync=true'
        $flags += 'NUTRITION_CALENDAR_SYNC'
    }
    Gradle 'pilot-apk' $pilotTasks
    $buildConfig = Get-Content -LiteralPath '.\app\build\generated\source\buildConfig\debug\com\kgyms\app\BuildConfig.java' -Raw
    foreach ($flag in $flags) {
        if ($buildConfig -notmatch ('\b' + $flag + '\s*=\s*true\s*;')) {
            throw "Pilot APK is missing required flag $flag."
        }
    }
    $pilotName = if ($Calendar) { 'app-nutrition-calendar-pilot.apk' } else { 'app-nutrition-intake-pilot.apk' }
    $pilot = Join-Path $out $pilotName
    Copy-Item -LiteralPath '.\app\build\outputs\apk\debug\app-debug.apk' -Destination $pilot
    Note "PASS pilot build flags ($($flags -join ', ')). APK: $pilot"
}

$previousHost = $env:FIREBASE_DATABASE_EMULATOR_HOST
$previousEmulators = $env:FIREBASE_EMULATORS_PATH
$previousConfig = $env:XDG_CONFIG_HOME
$previousJava = $env:JAVA_HOME
$previousPath = $env:Path
Push-Location $repo
try {
    Note "Reports: $out"
    if ($ResumeDirectory) {
        ResumeEvidence
        $env:JAVA_HOME = $Jbr
        $env:Path = (Join-Path $Jbr 'bin') + ';' + $env:Path
        Push-Location (Join-Path $repo 'KgyMs')
        try { BuildReleaseAndPilot } finally { Pop-Location }

        $preview = Join-Path $out ('rules-preview-' + [guid]::NewGuid().ToString('n'))
        node $runner Preview $out $preview
        Check 'read-only Rules Preview' $LASTEXITCODE
        Note "Rules Preview: $preview"
        return
    }
    $cli = Join-Path $repo 'firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js'
    if (-not (Test-Path -LiteralPath $cli)) { throw 'Install the pinned Firebase CLI dependencies with npm.cmd ci in firebase-tests.' }
    if (-not $RulesExport) {
        if ($env:FIREBASE_DATABASE_EMULATOR_HOST) { throw 'Use a fresh non-emulator shell to read production Rules.' }
        $RulesExport = Join-Path $out 'live-rules-export.json'
        node $cli database:get /.settings/rules --project kgyms-72c74 --instance kgyms-72c74-default-rtdb --pretty --output $RulesExport
        Check 'read-only Firebase production Rules export' $LASTEXITCODE
    }
    $RulesExport = (Resolve-Path -LiteralPath $RulesExport).Path
    $review = Join-Path $out 'rules-review'
    $builder = if ($Calendar) { 'build-nutrition-calendar-rules.mjs' } else { 'build-nutrition-intake-rules.mjs' }
    node (Join-Path $repo "firebase-tests/scripts/$builder") $RulesExport $review
    Check 'additive Nutrition Rules merge' $LASTEXITCODE
    $diff = git -c color.ui=never diff --no-index -- "$review\rules-baseline.json" "$review\nutrition-intake.rules.json"
    if ($LASTEXITCODE -ne 1) { throw 'Expected a Git diff for the added Nutrition Rules.' }
    [IO.File]::WriteAllLines((Join-Path $review 'nutrition-intake.rules.diff'), [string[]]$diff, $utf8)

    $env:JAVA_HOME = $Jbr
    $env:Path = (Join-Path $Jbr 'bin') + ';' + $env:Path
    & (Join-Path $Jbr 'bin/java.exe') -version
    Check 'Android Studio JBR' $LASTEXITCODE
    $env:FIREBASE_DATABASE_EMULATOR_HOST = '127.0.0.1:9016'
    $emulatorCache = Join-Path $repo 'firebase-tests/.emulator-cache'
    if (Test-Path -LiteralPath $emulatorCache) { $env:FIREBASE_EMULATORS_PATH = $emulatorCache }
    $env:XDG_CONFIG_HOME = Join-Path $out 'isolated-firebase-config'
    $suiteFile = Join-Path $repo 'firebase-tests/test/nutrition-intake-rules.test.mjs'
    $suite = 'node --test --test-concurrency=1 --test-reporter=tap "' + $suiteFile + '"'
    if ($Calendar) {
        $calendarSuite = Join-Path $repo 'firebase-tests/test/nutrition-calendar-rules.test.mjs'
        $suite += ' "' + $calendarSuite + '"'
        $calendarSuiteHash = (Get-FileHash -LiteralPath $calendarSuite).Hash.ToLowerInvariant()
    }
    $candidate = Join-Path $review 'nutrition-intake.rules.json'
    $candidateHash = (Get-FileHash -LiteralPath $candidate).Hash.ToLowerInvariant()
    $suiteHash = (Get-FileHash -LiteralPath $suiteFile).Hash.ToLowerInvariant()
    $emulatorLog = Join-Path $out 'firebase-emulator.log'
    $logArgs = @($emulatorLog)
    if ($Calendar) { $logArgs += 'Calendar' }
    Push-Location $review
    try {
        $prior = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        node $cli --project demo-kgyms-nutrition-intake --config firebase.json --non-interactive emulators:exec --only database $suite 2>&1 |
            Tee-Object -FilePath $emulatorLog
        $code = $LASTEXITCODE
        $ErrorActionPreference = $prior
        if ($code -ne 0) { throw "Isolated Database Emulator failed (exit $code)." }
        node $runner ValidateLog @logArgs
        Check 'isolated Database Emulator' $LASTEXITCODE
    } finally { Pop-Location }
    if ((Get-FileHash -LiteralPath $candidate).Hash.ToLowerInvariant() -cne $candidateHash -or
        (Get-FileHash -LiteralPath $suiteFile).Hash.ToLowerInvariant() -cne $suiteHash) {
        throw 'Rules or test suite changed during the Emulator run.'
    }
    $receipt = [ordered]@{
        baselineSha256 = (Get-FileHash -LiteralPath (Join-Path $review 'rules-baseline.json')).Hash.ToLowerInvariant()
        rulesSha256 = $candidateHash
        suiteSha256 = $suiteHash
        emulatorLogSha256 = (Get-FileHash -LiteralPath $emulatorLog).Hash.ToLowerInvariant()
    }
    if ($Calendar) {
        if ((Get-FileHash -LiteralPath $calendarSuite).Hash.ToLowerInvariant() -cne $calendarSuiteHash) {
            throw 'Calendar Rules suite changed during the Emulator run.'
        }
        $receipt['scope'] = 'Calendar'
        $receipt['calendarSuiteSha256'] = $calendarSuiteHash
    }
    [IO.File]::WriteAllText((Join-Path $out 'emulator-validation.json'), ($receipt | ConvertTo-Json), $utf8)

    if ($Build) {
        Push-Location (Join-Path $repo 'KgyMs')
        try {
            Gradle 'debug' @(':app:assembleDebug', ':app:testDebugUnitTest', ':app:compileDebugAndroidTestKotlin')
            Gradle 'personal-plan-emulator' @(':app:assemblePersonalPlanEmulator', ':app:testPersonalPlanEmulatorUnitTest',
                ':app:compilePersonalPlanEmulatorAndroidTestKotlin', '-PpersonalPlanEmulatorTests=true')
            Gradle 'member-integration-emulator' @(':app:assembleMemberIntegrationEmulator', ':app:testMemberIntegrationEmulatorUnitTest',
                ':app:compileMemberIntegrationEmulatorAndroidTestKotlin', '-PmemberIntegrationEmulatorTests=true')
            BuildReleaseAndPilot
        } finally { Pop-Location }
    }
    Note 'Ready for review. The script published no Rules, installed no APK, and wrote no production data.'
} catch {
    Note "STOP $($_.Exception.Message)"
    exit 1
} finally {
    $env:FIREBASE_DATABASE_EMULATOR_HOST = $previousHost
    $env:FIREBASE_EMULATORS_PATH = $previousEmulators
    $env:XDG_CONFIG_HOME = $previousConfig
    $env:JAVA_HOME = $previousJava
    $env:Path = $previousPath
    Pop-Location
}
