#Requires -Version 5.1
[CmdletBinding()]
param(
    [string] $RulesExport,
    [switch] $Build,
    [string] $Jbr = 'C:\Program Files\Android\Android Studio\jbr'
)

$ErrorActionPreference = 'Stop'
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$out = Join-Path ([IO.Path]::GetTempPath()) ('KgyMs-M4-review-' + [guid]::NewGuid().ToString('n'))
$null = New-Item -ItemType Directory -Path $out
$report = Join-Path $out 'report.txt'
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

$previousHost = $env:FIREBASE_DATABASE_EMULATOR_HOST
$previousEmulators = $env:FIREBASE_EMULATORS_PATH
$previousConfig = $env:XDG_CONFIG_HOME
$previousJava = $env:JAVA_HOME
$previousPath = $env:Path
Push-Location $repo
try {
    Note "Reports: $out"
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
    node .\firebase-tests\scripts\build-nutrition-intake-rules.mjs $RulesExport $review
    Check 'additive two-branch merge' $LASTEXITCODE
    $diff = git -c color.ui=never diff --no-index -- "$review\rules-baseline.json" "$review\nutrition-intake.rules.json"
    if ($LASTEXITCODE -ne 1) { throw 'Expected a Git diff containing only the two added branches.' }
    [IO.File]::WriteAllLines((Join-Path $review 'nutrition-intake.rules.diff'), [string[]]$diff, [Text.UTF8Encoding]::new($false))

    $env:JAVA_HOME = $Jbr
    $env:Path = (Join-Path $Jbr 'bin') + ';' + $env:Path
    & (Join-Path $Jbr 'bin/java.exe') -version
    Check 'Android Studio JBR' $LASTEXITCODE
    $env:FIREBASE_DATABASE_EMULATOR_HOST = '127.0.0.1:9016'
    $emulatorCache = Join-Path $repo 'firebase-tests/.emulator-cache'
    if (Test-Path -LiteralPath $emulatorCache) { $env:FIREBASE_EMULATORS_PATH = $emulatorCache }
    $env:XDG_CONFIG_HOME = Join-Path $out 'isolated-firebase-config'
    $suite = 'node --test "' + (Join-Path $repo 'firebase-tests/test/nutrition-intake-rules.test.mjs') + '"'
    Push-Location $review
    try {
        $prior = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        node $cli --project demo-kgyms-nutrition-intake --config firebase.json --non-interactive emulators:exec --only database $suite 2>&1 |
            Tee-Object -FilePath (Join-Path $out 'firebase-emulator.log')
        $code = $LASTEXITCODE
        $ErrorActionPreference = $prior
        Check 'isolated Database Emulator' $code
    } finally { Pop-Location }

    if ($Build) {
        Push-Location (Join-Path $repo 'KgyMs')
        try {
            Gradle 'debug' @(':app:assembleDebug', ':app:testDebugUnitTest', ':app:compileDebugAndroidTestKotlin')
            Gradle 'personal-plan-emulator' @(':app:assemblePersonalPlanEmulator', ':app:testPersonalPlanEmulatorUnitTest',
                ':app:compilePersonalPlanEmulatorAndroidTestKotlin', '-PpersonalPlanEmulatorTests=true')
            Gradle 'member-integration-emulator' @(':app:assembleMemberIntegrationEmulator', ':app:testMemberIntegrationEmulatorUnitTest',
                ':app:compileMemberIntegrationEmulatorAndroidTestKotlin', '-PmemberIntegrationEmulatorTests=true')
            Gradle 'release' @(':app:assembleRelease', ':app:testReleaseUnitTest')
            Gradle 'pilot-apk' @(':app:assembleDebug', '-PnutritionIntakeSync=true')
            Copy-Item -LiteralPath '.\app\build\outputs\apk\debug\app-debug.apk' -Destination (Join-Path $out 'app-nutrition-intake-pilot.apk')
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
