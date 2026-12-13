#Requires -Version 5.1
[CmdletBinding()]
param(
    [string] $ReviewDirectory = (Join-Path $env:TEMP 'KgyMs-M4-review-30224a5032ce4312bd2fb7c8e7ef4750'),
    [string] $VerifyDirectory = (Join-Path $env:TEMP 'KgyMs-M4-rules-verify-aefee1aa6f2843ec96961c6682f1b3c6'),
    [string] $ResumeDirectory,
    [string] $Sdk,
    [string] $Jbr = 'C:\Program Files\Android\Android Studio\jbr',
    [switch] $EvidenceOnly
)

$ErrorActionPreference = 'Stop'
$repo = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$android = Join-Path $repo 'KgyMs'
$baseline = 'cd5e5616796916d3e9a135b7c5e6e29a9f1aaea7'
$pilotHash = 'E59D7E673831017E6CCA7AABEA856F123FA4FF0EC6F077C5D9BA160101A2748E'
$package = 'com.kgyms.app'
$out = if ($ResumeDirectory) { (Resolve-Path -LiteralPath $ResumeDirectory).Path } else {
    (New-Item -ItemType Directory -Path (Join-Path $env:TEMP ('KgyMs-Member-Acceptance-' + [guid]::NewGuid().ToString('n')))).FullName
}
$reportFile = Join-Path $out 'acceptance.json'
$report = if ($ResumeDirectory) { Get-Content -LiteralPath $reportFile -Raw | ConvertFrom-Json } else {
    [pscustomobject]@{ input = ''; commit = ''; git = ''; pilotSha256 = $pilotHash; hostInfo = $null; devices = @(); stages = @() }
}
function Record($name, $status, $detail) {
    $report.stages = @($report.stages | Where-Object { $_.name -ne $name }) + @(
        [pscustomobject]@{ name = $name; status = $status; detail = $detail; utc = [DateTime]::UtcNow.ToString('o') })
    $report | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $reportFile -Encoding UTF8
    Write-Host "$status $name - $detail"
}
function IsPass($name) { return @($report.stages | Where-Object { $_.name -eq $name -and $_.status -eq 'PASS' }).Count -eq 1 }
function Hash($path) { return (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash }
function CaptureDigest {
    $files = @(Get-ChildItem -LiteralPath $out -File | Where-Object {
        $_.Name -match '(-media|-metrics|-crash-anr|-meminfo|-gfxinfo|-media-checks|^firebase-(?:before|after-online|after-reconnect))\.(?:json|txt)$'
    } | Sort-Object Name)
    if (-not $files.Count) { throw 'No pilot capture files.' }
    return ($files | ForEach-Object { "$($_.Name) $(Hash $_.FullName)" }) -join "`n"
}

# Windows argument quoting for ProcessStartInfo.Arguments, available in PowerShell 5.1.
function QuoteArg([string]$value) {
    if ($value -match '^[^\s"]+$') { return $value }
    return '"' + (($value -replace '(\\*)"', '$1$1\"') -replace '(\\+)$', '$1$1') + '"'
}
function Native($exe, [string[]]$arguments, [int]$seconds = 30, [string]$cwd = $repo) {
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = $exe
    $info.Arguments = ($arguments | ForEach-Object { QuoteArg $_ }) -join ' '
    $info.WorkingDirectory = $cwd
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.StandardOutputEncoding = [Text.Encoding]::UTF8
    $proc = [Diagnostics.Process]::Start($info)
    try {
        $stdout = $proc.StandardOutput.ReadToEndAsync()
        $stderr = $proc.StandardError.ReadToEndAsync()
        if (-not $proc.WaitForExit($seconds * 1000)) {
            # Kill only the process tree started by this invocation.
            & "$env:SystemRoot\System32\taskkill.exe" /PID $proc.Id /T /F *> $null
            throw "Timed out after ${seconds}s: $([IO.Path]::GetFileName($exe))"
        }
        if ($proc.ExitCode -ne 0) {
            throw "Exit $($proc.ExitCode): $([IO.Path]::GetFileName($exe)). Raw output omitted."
        }
        return $stdout.GetAwaiter().GetResult()
    } finally { $proc.Dispose() }
}
function Adb($serial, [string[]]$arguments, [int]$seconds = 30) {
    return Native $adb (@('-s', $serial) + $arguments) $seconds
}
function SaveText($name, $text) {
    Set-Content -LiteralPath (Join-Path $out $name) -Encoding UTF8 -Value $text
}
function GuardPorts([int[]]$ports) {
    $listeners = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue)
    if (@($listeners | Where-Object { $_.LocalPort -in $ports }).Count) {
        throw 'A demo Firebase port is already in use. Existing emulators left untouched.'
    }
}
function GetRunningAvds {
    foreach ($line in ((Native $adb @('devices', '-l')) -split '\r?\n')) {
        if ($line -match '^(emulator-\d+)\s+device\b') {
            $serial = $Matches[1]
            try {
                $name = ((Adb $serial @('emu','avd','name')) -split '\r?\n')[0].Trim()
                if ($name -and $name -ne 'OK') { [pscustomobject]@{ name = $name; serial = $serial } }
            } catch { Write-Host "Waiting for AVD console on $serial" }
        }
    }
}
function Network($serial) {
    $values = @{}
    foreach ($setting in @('airplane_mode_on','wifi_on','mobile_data')) {
        $value = (Adb $serial @('shell','settings','get','global',$setting)).Trim()
        if ($value -notmatch '^[0-3]$') { throw "Cannot safely restore $setting on $serial." }
        $values[$setting] = $value
    }
    return $values
}
function Offline($serial) {
    $null = Adb $serial @('shell','cmd','connectivity','airplane-mode','enable')
    $null = Adb $serial @('shell','svc','wifi','disable')
    $null = Adb $serial @('shell','svc','data','disable')
    $until = [DateTime]::UtcNow.AddSeconds(25)
    do {
        $network = Adb $serial @('shell','dumpsys','connectivity')
        if ($network -match 'Active default network: none\b') { return }
        Start-Sleep -Seconds 2
    } while ([DateTime]::UtcNow -lt $until)
    throw "Offline mode not confirmed on $serial."
}
function RestoreNetwork($serial, $saved) {
    $flight = if ($saved.airplane_mode_on -eq '1') { 'enable' } else { 'disable' }
    $wifi = if ($saved.wifi_on -in @('1','2')) { 'enable' } else { 'disable' }
    $data = if ($saved.mobile_data -eq '1') { 'enable' } else { 'disable' }
    $null = Adb $serial @('shell','cmd','connectivity','airplane-mode',$flight)
    $null = Adb $serial @('shell','svc','wifi',$wifi)
    $null = Adb $serial @('shell','svc','data',$data)
    $check = Network $serial
    if ($check.airplane_mode_on -ne $saved.airplane_mode_on -or
        ($check.wifi_on -in @('1','2')) -ne ($saved.wifi_on -in @('1','2')) -or $check.mobile_data -ne $saved.mobile_data) {
        throw "Network restoration could not be verified on $serial."
    }
}
function RecoverNetwork($device, $saved) {
    $checkpoint = Join-Path $out "network-$($device.name).json"
    SaveText "network-$($device.name).json" (ConvertTo-Json -InputObject $saved)
    return $checkpoint
}
function ConfirmNetworkRestored($device, $saved, $checkpoint) {
    RestoreNetwork $device.serial $saved
    Remove-Item -LiteralPath $checkpoint
}
function LaunchPilot($serial) {
    $result = Adb $serial @('shell','am','start','-W','-n',"$package/.MainActivity")
    if ($result -notmatch '(?m)^Status: ok\s*$') { throw "Pilot could not start on $serial." }
    return $result
}
function CollectDevice($serial, $label, $phase, [long]$since = $script:mediaSince) {
    $metrics = [ordered]@{ sampledUtc = [DateTime]::UtcNow.ToString('o'); scope = 'Android Emulator only'; phase = $phase }
    foreach ($item in @('meminfo','gfxinfo')) {
        $parts = @('shell','dumpsys',$item,$package)
        if ($item -eq 'gfxinfo') { $parts += 'framestats' }
        $text = Adb $serial $parts
        # Filter meminfo to summary lines and discard unrelated windows from other packages.
        if ($item -eq 'meminfo') {
            if ($text -match 'TOTAL PSS:\s*(\d+)') { $metrics.pssKiB = [int]$Matches[1] }
            if ($text -match 'TOTAL RSS:\s*(\d+)') { $metrics.rssKiB = [int]$Matches[1] }
            $text = ($text -split '\r?\n' | Where-Object { $_ -match 'TOTAL|Pss|Rss|Heap|Graphics' }) -join "`n"
        } else {
            if ($text -match 'Total frames rendered:\s*(\d+)') { $metrics.framesCumulative = [int]$Matches[1] }
            if ($text -match 'Janky frames:\s*(\d+)') { $metrics.jankyCumulative = [int]$Matches[1] }
            if ($text -match '95th percentile:\s*(\d+)ms') { $metrics.frameP95MsCumulative = [int]$Matches[1] }
        }
        SaveText "$label-$phase-$item.txt" $text
    }
    $logs = Adb $serial @('logcat','-d','-v','epoch','-s','MemberMedia:V')
    $media = @($logs -split '\r?\n' | Where-Object {
        $_ -match 'MemberMedia\s*:\s*(NETWORK|MEMORY_CACHE|DISK_CACHE|LOCAL_FALLBACK|CATALOG_CACHE)\b' -and
        $_ -notmatch 'https?://|@|token|secret|password|authorization|uid=' -and
        $_ -match '^\d+' -and [long]$Matches[0] -ge $since
    })
    SaveText "$label-$phase-media.txt" $media
    $metrics.mediaEvents = [ordered]@{}
    foreach ($tag in @('NETWORK','MEMORY_CACHE','DISK_CACHE','LOCAL_FALLBACK')) {
        $metrics.mediaEvents[$tag] = @($media | Where-Object { $_ -match "MemberMedia\s*:\s*$tag\b" }).Count
    }
    $starts = @{}
    $durations = @(
        foreach ($line in $media) {
            if ($line -match '^(\d+(?:\.\d+)?).*?MemberMedia\s*:\s*NETWORK phase=(START|RECEIVED) id=(\S+) width=(\d+)') {
                $stamp = [double]::Parse($Matches[1],[Globalization.CultureInfo]::InvariantCulture)
                $key = "$($Matches[3])/$($Matches[4])"
                if ($Matches[2] -eq 'START') { $starts[$key] = $stamp }
                elseif ($starts.ContainsKey($key)) {
                    [math]::Round(($stamp - $starts[$key]) * 1000, 1)
                    $starts.Remove($key)
                }
            }
        }
    )
    $metrics.networkStartToReceiveMs = $durations
    SaveText "$label-$phase-metrics.json" (ConvertTo-Json -InputObject $metrics -Depth 5)
    $crash = Adb $serial @('logcat','-d','-b','events','-v','epoch','-s','am_crash:I','am_anr:I')
    # Keep only timestamp and event class. Do not persist crash messages or account data.
    SaveText "$label-$phase-crash-anr.txt" @($crash -split '\r?\n' | Where-Object {
        $_ -match '\bcom\.kgyms\.app\b' -and $_ -notmatch '\bcom\.kgyms\.app\.'
    } | ForEach-Object { if ($_ -match '^(\d+)(?:\.\d+)?.*?\b(am_crash|am_anr)\b' -and [long]$Matches[1] -ge $since) {
        "$($Matches[1]) $($Matches[2])"
    } })
}
function CheckMedia($device) {
    $online = Get-Content -LiteralPath (Join-Path $out "$($device.name)-online-media.txt") -Raw
    $offline = Get-Content -LiteralPath (Join-Path $out "$($device.name)-offline-media.txt") -Raw
    $checks = [ordered]@{}
    foreach ($kind in @('nutrition','exercise')) {
        $prefix = if ($kind -eq 'nutrition') { '(?:fdc|meal):' } else { 'exercise:' }
        $checks["$kind-network"] = $online -match "NETWORK phase=READY id=$prefix"
        $checks["$kind-memory"] = $online -match "MEMORY_CACHE phase=HIT id=$prefix"
        $checks["$kind-offline-disk"] = $offline -match "DISK_CACHE phase=HIT id=$prefix"
        $fallbacks = [regex]::Matches($offline, "LOCAL_FALLBACK id=($prefix\S+) width=(\d+) reason=REMOTE_LOAD_FAILED")
        $checks["$kind-offline-fallback"] = @($fallbacks | Where-Object {
            $id = [regex]::Escape($_.Groups[1].Value)
            $width = $_.Groups[2].Value
            $offline -match "DISK_CACHE phase=MISS id=$id width=$width\b"
        }).Count -gt 0
    }
    SaveText "$($device.name)-media-checks.json" (ConvertTo-Json -InputObject $checks)
    if ($checks.Values -notcontains $false) { Record "media-paths-$($device.name)" PASS 'Network, memory, offline disk and uncached fallback observed in both catalogs.' }
    else { Record "media-paths-$($device.name)" 'NOT RUN' 'One or more expected source events were not observed. See media checks.' }
}
function ReadTestScope($uid, $day, $phase) {
    $parsedDay = [DateTime]::MinValue
    if ($uid -cnotmatch '^[A-Za-z0-9_-]{16,128}$' -or -not [DateTime]::TryParseExact($day,'yyyy-MM-dd',
        [Globalization.CultureInfo]::InvariantCulture,[Globalization.DateTimeStyles]::None,[ref]$parsedDay)) {
        throw 'Invalid test UID or date.'
    }
    if ($env:FIREBASE_DATABASE_EMULATOR_HOST -or $env:FIREBASE_AUTH_EMULATOR_HOST -or
        $env:FIREBASE_REALTIME_URL -or $env:FIREBASE_TOKEN) {
        throw 'Use the normal signed-in Firebase CLI session without emulator vars or a legacy token for scoped readback.'
    }
    $groups = [ordered]@{ calendar = "memberNutritionCalendar/$uid/days/$day";
        intake = "memberNutritionIntakes/$uid/days/$day"; goal = "memberNutritionGoals/$uid" }
    $view = [ordered]@{ phase = $phase; utc = [DateTime]::UtcNow.ToString('o') }
    foreach ($group in $groups.Keys) {
        $cliOutput = Join-Path $out 'readback-cli'
        if (-not (Test-Path -LiteralPath $cliOutput)) { $null = New-Item -ItemType Directory -Path $cliOutput }
        try {
            $raw = Native node @($cli,'database:get',('/' + $groups[$group]),'--project','kgyms-72c74',
                '--instance','kgyms-72c74-default-rtdb','--non-interactive') 45 $cliOutput
        } finally {
            # The CLI can leave an unsanitized debug log on failure. Only the scoped summary is evidence.
            $debugLog = Join-Path $cliOutput 'firebase-debug.log'
            if (Test-Path -LiteralPath $debugLog) { Remove-Item -LiteralPath $debugLog -Force }
        }
        try { $data = ConvertFrom-Json -InputObject $raw }
        catch { throw "Firebase returned invalid JSON for $group. Response omitted." }
        $entries = if ($null -eq $data) { @() } elseif ($group -eq 'goal') {
            @([pscustomobject]@{ Name = 'goal'; Value = $data })
        } else { @($data.PSObject.Properties | Sort-Object Name) }
        $view[$group] = @(
            foreach ($entry in $entries) {
                $row = $entry.Value
                if ($row.schemaVersion -ne 1 -or [int]$row.revision -lt 1 -or $row.writeId -cnotmatch '^[A-Za-z0-9_-]{1,80}$') {
                    throw "Invalid revision envelope in $group."
                }
                $digest = [Security.Cryptography.SHA256]::Create()
                try {
                    # Per-run pseudonyms let reviewers match records across checkpoints without retaining IDs or values.
                    $fingerprints = @($entry.Name, $row.writeId, (ConvertTo-Json -InputObject $row.amounts -Depth 4 -Compress)) |
                        ForEach-Object { [Convert]::ToBase64String($digest.ComputeHash([Text.Encoding]::UTF8.GetBytes($script:salt + $_))) }
                } finally { $digest.Dispose() }
                [pscustomobject]@{ record = $fingerprints[0]; revision = $row.revision; write = $fingerprints[1];
                    planned = ($group -eq 'intake' -and $entry.Name.StartsWith('plan_'));
                    tombstone = ($row.deleted -eq $true -or $row.cleared -eq $true); amounts = $fingerprints[2];
                    pilotGoal = ($group -eq 'goal' -and $row.kcal -eq 2197) }
            }
        )
    }
    SaveText "firebase-$phase.json" (ConvertTo-Json -InputObject $view -Depth 7)
    return $view
}

Write-Host "Acceptance reports: $out"
$step = 'release-evidence'
$savedEnv = @{}
foreach ($key in @('JAVA_HOME','Path','ANDROID_HOME','ANDROID_SERIAL','GCLOUD_PROJECT','FIREBASE_DATABASE_EMULATOR_HOST',
        'FIREBASE_AUTH_EMULATOR_HOST','FIREBASE_EMULATORS_PATH','XDG_CONFIG_HOME','KGYMS_MEMBER_TEST_REPORT')) {
    $savedEnv[$key] = [Environment]::GetEnvironmentVariable($key,'Process')
}
try {
    $head = (Native git @('rev-parse','HEAD')).Trim()
    $branch = (Native git @('branch','--show-current')).Trim()
    if ($branch -cne 'TruongTanKiet') { throw 'Wrong branch.' }
    $null = Native git @('merge-base','--is-ancestor',$baseline,'HEAD')
    $inputs = @('KgyMs/app','KgyMs/gradle','KgyMs/gradle.properties','KgyMs/build.gradle.kts',
        'KgyMs/settings.gradle.kts','KgyMs/gradlew','KgyMs/gradlew.bat')
    $changed = Native git (@('diff','--name-only',$baseline,'--') + $inputs)
    $new = Native git (@('ls-files','--others','--exclude-standard','--') + $inputs)
    if ($changed.Trim() -or $new.Trim()) { throw 'App/build inputs differ from the pilot baseline.' }
    $report.commit = $head
    $report.git = (Native git @('status','-sb','--untracked-files=no')).Trim()
    $pilot = Join-Path $ReviewDirectory 'app-nutrition-calendar-pilot.apk'
    if ((Hash $pilot) -cne $pilotHash) { throw 'Pilot APK SHA-256 does not match the released artifact.' }
    $validator = Join-Path $repo 'firebase-tests/scripts/nutrition-intake-production.mjs'
    $null = Native node @($validator,'ValidateReview',$ReviewDirectory)
    $candidate = Join-Path $ReviewDirectory 'rules-review/nutrition-intake.rules.json'
    # Verify uses JSON serialization with LF; compare the deployed readback semantically to the candidate.
    $compare = Join-Path $PSScriptRoot 'member-acceptance-verify.mjs'
    $null = Native node @($compare,$candidate,(Join-Path $VerifyDirectory 'live-after.json'),(Join-Path $VerifyDirectory 'proposed.json'))
    $receipt = Join-Path $ReviewDirectory 'emulator-validation.json'
    $inputId = "$head/$(Hash $receipt)/$(Hash $PSCommandPath)/$(Hash $compare)"
    if ($ResumeDirectory -and $report.input -cne $inputId) { throw 'Resume inputs differ. Start a fresh report directory.' }
    $report.input = $inputId
    $releaseLog = Get-Content -LiteralPath (Join-Path $ReviewDirectory 'report.txt') -Raw
    foreach ($required in @('debug','personal-plan-emulator','member-integration-emulator','release-build','pilot-apk')) {
        if ($releaseLog -notmatch ('(?m)^PASS ' + $required + '\s*$') -or
            (Get-Content -LiteralPath (Join-Path $ReviewDirectory "$required.log") -Raw) -notmatch '(?m)^BUILD SUCCESSFUL\b') {
            throw "Release evidence missing for $required."
        }
    }
    if ($releaseLog -notmatch 'PASS pilot build flags \(NUTRITION_INTAKE_SYNC, NUTRITION_REMOTE_PHOTOS, EXERCISE_REMOTE_PHOTOS, NUTRITION_CALENDAR_SYNC\)') {
        throw 'Pilot flags are missing from the release evidence.'
    }
    Record $step PASS 'Pilot hash, Rules readback, Emulator 8/8 and five release build logs verified. Reused.'
    if ($releaseLog -match 'NOT CONFIGURED Release unit tests') { Record 'release-unit-test' 'NOT CONFIGURED' 'Release task absent.' }
    if ($EvidenceOnly) { return }

    $step = 'android-environment'
    if (-not $Sdk) {
        $properties = Join-Path $android 'local.properties'
        if (Test-Path -LiteralPath $properties) {
            $entry = Get-Content -LiteralPath $properties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
            if ($entry) { $Sdk = ($entry -replace '^sdk\.dir=', '') -replace '\\:', ':' -replace '\\\\', '\' }
        }
        if (-not $Sdk) { $Sdk = $env:ANDROID_HOME }
        if (-not $Sdk) { $Sdk = $env:ANDROID_SDK_ROOT }
        if (-not $Sdk) { $Sdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
    }
    $adb = (Resolve-Path -LiteralPath (Join-Path $Sdk 'platform-tools/adb.exe')).Path
    $emulator = (Resolve-Path -LiteralPath (Join-Path $Sdk 'emulator/emulator.exe')).Path
    $env:JAVA_HOME = (Resolve-Path -LiteralPath $Jbr).Path
    $env:Path = (Join-Path $Jbr 'bin') + ';' + $env:Path
    $env:ANDROID_HOME = $Sdk
    $null = Native (Join-Path $Jbr 'bin/java.exe') @('-version')
    $adbVersion = Native $adb @('version')
    $avds = @((Native $emulator @('-list-avds')) -split '\r?\n' | Where-Object { $_ -match '^[A-Za-z0-9_.-]+$' })
    $avdHome = if ($env:ANDROID_AVD_HOME) { $env:ANDROID_AVD_HOME } else { Join-Path $env:USERPROFILE '.android/avd' }
    $descriptions = @(
        foreach ($name in $avds) {
            $descriptor = Join-Path $avdHome "$name.ini"
            $metadata = @{}
            if (Test-Path -LiteralPath $descriptor) {
                $pathLine = Get-Content -LiteralPath $descriptor | Where-Object { $_ -match '^path=' } | Select-Object -First 1
                if ($pathLine) {
                    $avdPath = $pathLine.Substring(5)
                    $metadata = ConvertFrom-StringData ((Get-Content -LiteralPath (Join-Path $avdPath 'config.ini') | Where-Object {
                        $_ -match '^(avd.ini.displayname|hw.device.name|hw.ramSize|hw.cpu.ncore)='
                    }) -join "`n")
                }
            }
            [pscustomobject]@{ name = $name; labels = @($name,$metadata['avd.ini.displayname'],$metadata['hw.device.name']);
                ramMiB = $metadata['hw.ramSize']; cores = $metadata['hw.cpu.ncore'] }
        }
    )
    $names = @()
    foreach ($pattern in @('^Pixel8(?:API\d+|\d{2})?$', '^MediumPhone(?:API\d+|\d{2})?$')) {
        $matchesAvd = @($descriptions | Where-Object { @($_.labels | Where-Object { ($_ -replace '[\s_.-]','') -match $pattern }).Count })
        if ($matchesAvd.Count -ne 1) { throw "Ambiguous or missing AVD. Installed AVDs: $($avds -join ', ')." }
        $names += $matchesAvd[0].name
    }
    $os = Get-CimInstance -ClassName Win32_OperatingSystem
    $cpu = Get-CimInstance -ClassName Win32_ComputerSystem
    $drive = Get-Item -LiteralPath $env:USERPROFILE
    $hostFreeGiB = [math]::Round($os.FreePhysicalMemory / 1MB, 1)
    $diskFreeGiB = [math]::Round($drive.PSDrive.Free / 1GB, 1)
    $report.hostInfo = @{ sdk = $Sdk; jbr = $Jbr; adb = ($adbVersion -split '\r?\n')[0]; freeRamGiB = $hostFreeGiB;
        logicalProcessors = $cpu.NumberOfLogicalProcessors; freeProfileDiskGiB = $diskFreeGiB }
    $running = @(GetRunningAvds)
    $missing = @($names | Where-Object { $_ -notin $running.name })
    $launchedNames = @(Get-CimInstance Win32_Process -Filter "Name='emulator.exe' OR Name='qemu-system-x86_64.exe'" |
        ForEach-Object { if ($_.CommandLine -match '(?:^|\s)(?:-avd\s+|@)"?([A-Za-z0-9_.-]+)') { $Matches[1] } })
    $missing = @($missing | Where-Object { $_ -notin $launchedNames })
    $ramRequired = 2
    foreach ($name in $missing) {
        $ram = ($descriptions | Where-Object name -ceq $name).ramMiB
        $ramRequired += if ($ram -match '^\d+$') { [math]::Max(3, [int]$ram / 1024 + 1) } else { 3 }
    }
    if ($missing.Count -and ($hostFreeGiB -lt $ramRequired -or $diskFreeGiB -lt 10 -or $cpu.NumberOfLogicalProcessors -lt 4)) {
        throw 'Host lacks headroom to boot both existing AVDs safely. Running AVDs were left alone.'
    }
    foreach ($name in $missing) {
        Start-Process -FilePath $emulator -ArgumentList @('-avd',$name) -WindowStyle Normal
    }
    $until = [DateTime]::UtcNow.AddMinutes(5)
    do {
        $running = @(GetRunningAvds)
        $ready = @()
        foreach ($name in $names) {
            $device = @($running | Where-Object name -ceq $name)
            if ($device.Count -gt 1) { throw "Multiple running instances of $name." }
            if ($device.Count -eq 1 -and (Adb $device[0].serial @('shell','getprop','sys.boot_completed') 10).Trim() -eq '1' -and
                (Adb $device[0].serial @('shell','pm','path','android') 10) -match 'package:') { $ready += $device[0] }
        }
        if ($ready.Count -eq 2) { break }
        Start-Sleep -Seconds 3
    } while ([DateTime]::UtcNow -lt $until)
    if ($ready.Count -ne 2) { throw 'Two AVDs did not reach Android package-manager readiness.' }
    $a,$b = $ready
    foreach ($device in $ready) {
        $profile = $descriptions | Where-Object name -ceq $device.name
        $device | Add-Member -NotePropertyName api -NotePropertyValue ((Adb $device.serial @('shell','getprop','ro.build.version.sdk')).Trim())
        $device | Add-Member -NotePropertyName display -NotePropertyValue ((Adb $device.serial @('shell','wm','size')).Trim())
        $device | Add-Member -NotePropertyName guestRam -NotePropertyValue ((Adb $device.serial @('shell','head','-n','1','/proc/meminfo')).Trim())
        $device | Add-Member -NotePropertyName configuredCores -NotePropertyValue $profile.cores
    }
    $report.devices = $ready
    foreach ($device in $ready) {
        $checkpoint = Join-Path $out "network-$($device.name).json"
        if (Test-Path -LiteralPath $checkpoint) {
            $before = Get-Content -LiteralPath $checkpoint -Raw | ConvertFrom-Json
            ConfirmNetworkRestored $device $before $checkpoint
        }
    }
    Record $step PASS 'Pixel 8 and Medium Phone uniquely mapped, running and ready.'

    $step = 'isolated-member-regression'
    $testApk = Join-Path $android 'app/build/outputs/apk/androidTest/memberIntegrationEmulator/app-memberIntegrationEmulator-androidTest.apk'
    $demoApk = Join-Path $android 'app/build/outputs/apk/memberIntegrationEmulator/app-memberIntegrationEmulator.apk'
    $runner = Join-Path $android 'tools/run-member-integration-emulator.mjs'
    $cli = Join-Path $repo 'firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js'
    $config = Join-Path $repo 'firebase.member-integration.json'
    $regressionEvidence = Join-Path $out 'isolated-member.json'
    $regressionStamp = Join-Path $out 'isolated-member.sha256'
    $validDemoArtifacts = (Test-Path -LiteralPath $testApk) -and (Test-Path -LiteralPath $demoApk)
    $reuse = $validDemoArtifacts -and (IsPass $step) -and (Test-Path -LiteralPath $regressionEvidence) -and
        (Test-Path -LiteralPath $regressionStamp) -and ((Get-Content -LiteralPath $regressionStamp -Raw).Trim() -ceq
            "$(Hash $testApk)/$(Hash $demoApk)/$(Hash $regressionEvidence)/$($b.name)")
    if ($reuse) { Write-Host "REUSED $step" } else {
        # The release job compiled instrumentation but did not necessarily package its current APK.
        $runFrom = (Get-Item -LiteralPath (Join-Path $ReviewDirectory 'member-integration-emulator.log')).LastWriteTimeUtc
        if (-not $validDemoArtifacts -or (Get-Item -LiteralPath $testApk).LastWriteTimeUtc -lt $runFrom) {
            $shell = Join-Path $env:SystemRoot 'System32/cmd.exe'
            $null = Native $shell @('/d','/c','gradlew.bat :app:assembleMemberIntegrationEmulatorAndroidTest -PmemberIntegrationEmulatorTests=true --no-configuration-cache') 900 $android
        }
        GuardPorts @(9226,9296,4460,4560)
        $networkBefore = Network $b.serial
        $checkpoint = RecoverNetwork $b $networkBefore
        try {
            Offline $b.serial
            $env:ANDROID_SERIAL = $b.serial
            $env:GCLOUD_PROJECT = 'demo-kgyms-member-integration'
            $env:FIREBASE_DATABASE_EMULATOR_HOST = '127.0.0.1:9226'
            $env:FIREBASE_AUTH_EMULATOR_HOST = '127.0.0.1:9296'
            $env:FIREBASE_EMULATORS_PATH = Join-Path $repo 'firebase-tests/.emulator-cache'
            $env:XDG_CONFIG_HOME = Join-Path $out 'isolated-cli-config'
            $attemptDir = (New-Item -ItemType Directory -Path (Join-Path $out ('isolated-' + [guid]::NewGuid().ToString('n')))).FullName
            $currentEvidence = Join-Path $attemptDir 'isolated-member.json'
            $env:KGYMS_MEMBER_TEST_REPORT = $currentEvidence
            $suite = 'node "' + $runner + '" com.kgyms.app.integration.MemberAuthEmulatorTest com.kgyms.app.ui.member.home.MemberHomeIntegrationTest com.kgyms.app.ui.member.home.MemberDashboardUiTest com.kgyms.app.ui.member.plan.PersonalPlanUiTest com.kgyms.app.ui.member.workout.MemberWorkoutTest com.kgyms.app.ui.member.progress.MemberProgressUiTest com.kgyms.app.ui.member.nutrition.NutritionUiTest com.kgyms.app.ui.member.nutrition.NutritionTrackingUiTest'
            $runError = $null
            try { $null = Native node @($cli,'--project',$env:GCLOUD_PROJECT,'--config',$config,'--non-interactive','emulators:exec','--only','auth,database',$suite) 2100 $out }
            catch { $runError = $_ }
            # Retain test names and numeric outcomes only; discard failure text that can contain test data.
            $rows = @()
            if (Test-Path -LiteralPath $currentEvidence) {
                $rows = @(Get-Content -LiteralPath $currentEvidence -Raw | ConvertFrom-Json | ForEach-Object {
                    [pscustomobject]@{ selector = $_.selector; aborted = $_.aborted; cases = @($_.cases | Select-Object test,code,frames) }
                })
                $clean = ConvertTo-Json -InputObject $rows -Depth 8
                Set-Content -LiteralPath $currentEvidence -Encoding UTF8 -Value $clean
                SaveText 'isolated-member.json' $clean
            }
            $failed = @($rows | Where-Object { @($_.cases | Where-Object { $_.code -in @(-1,-2) }).Count })
            if ($failed.Count) {
                Record $step FAIL 'An instrumented selector reported a failed assertion or error. See isolated-member.json.'
                return
            }
            if ($runError -or $rows.Count -ne 8 -or @($rows | Where-Object {
                $_.aborted -or @($_.cases | Where-Object { $_.code -eq 0 }).Count -eq 0 -or
                @($_.cases | Where-Object { $_.code -lt 0 }).Count
            }).Count) { throw 'Isolated suite did not report eight completed selectors without errors or skips.' }
            SaveText 'isolated-member.sha256' "$(Hash $testApk)/$(Hash $demoApk)/$(Hash $regressionEvidence)/$($b.name)"
            Record $step PASS 'Eight instrumentation selectors completed on Medium Phone against the local demo project.'
        } finally {
            foreach ($key in @('ANDROID_SERIAL','GCLOUD_PROJECT','FIREBASE_DATABASE_EMULATOR_HOST','FIREBASE_AUTH_EMULATOR_HOST','XDG_CONFIG_HOME','KGYMS_MEMBER_TEST_REPORT')) {
                [Environment]::SetEnvironmentVariable($key,$savedEnv[$key],'Process')
            }
            ConfirmNetworkRestored $b $networkBefore $checkpoint
        }
    }

    $step = 'production-pilot'
    $captureStamp = Join-Path $out 'pilot-capture.sha256'
    if ((IsPass 'pilot-capture') -and (Test-Path -LiteralPath $captureStamp) -and
        (Get-Content -LiteralPath $captureStamp -Raw).Trim() -ceq (CaptureDigest)) {
        Write-Host 'REUSED pilot-capture. Unverified scenarios remain open.'
        return
    }
    Write-Host 'Before pilot install: both existing production app sessions must be signed out or use only the authorized test account.'
    Write-Host 'Keep the older local fixture on Pixel 8. Do not clear the app. Identify a test date and the second authorized UID privately.'
    if ((Read-Host 'Type TEST-ONLY to confirm both AVDs are safe for the production pilot') -cne 'TEST-ONLY') {
        Record $step BLOCKED 'Operator has not confirmed safe pilot accounts.'
        return
    }
    $script:mediaSince = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    foreach ($device in $ready) {
        $installed = Adb $device.serial @('install','-r',$pilot) 180
        if ($installed -notmatch '(?m)^Success\s*$') { throw "Pilot install not confirmed on $($device.serial)." }
        SaveText "pilot-launch-$($device.name).txt" (LaunchPilot $device.serial)
    }
    Record $step PASS 'Exact pilot installed in place on both AVDs and launched. This does not validate sync.'
    Write-Host 'Sign in directly with the same authorized test UID on both AVDs. Keep credentials off the terminal.'
    if ((Read-Host 'Type READY once signed in with the test UID on both AVDs') -cne 'READY') { return }
    $step = 'pilot-capture'
    $script:salt = [guid]::NewGuid().ToString('n')
    $uid = Read-Host 'Authorized shared test UID for read-only Firebase evidence (Enter to omit)'
    $testDay = if ($uid) { Read-Host 'Test calendar and diary date (YYYY-MM-DD)' } else { '' }
    if ($uid) {
        $beforeOnline = ReadTestScope $uid $testDay 'before'
        Record 'firebase-test-scope-readback' PASS 'Only one test day and the approved shared goal read. Evidence contains pseudonyms and revisions.'
    } else { Record 'firebase-test-scope-readback' 'NOT RUN' 'No explicit test UID supplied.' }
    foreach ($device in $ready) { CollectDevice $device.serial $device.name 'startup' }
    Write-Host 'Run the guided checks in NUTRITION_CALENDAR.md. Include same-slot conflict, duplicate logging, deletion/re-log, goal, legacy fixtures and cross-UID isolation.'
    Write-Host 'For scoped server assertions: on the test day use an empty diary, log the same single planned dish on both AVDs and set the test goal to 2197 kcal. Keep that entry until CAPTURE.'
    Write-Host 'Scroll food, meal and exercise lists twice. Use unseen assets for cold loads. Return both AVDs to the approved shared UID before continuing.'
    if ((Read-Host 'Type CAPTURE after the online scenarios, or press Enter to stop') -cne 'CAPTURE') { return }
    if ($uid) {
        $afterOnline = ReadTestScope $uid $testDay 'after-online'
        $fresh = @($beforeOnline.intake | Where-Object planned).Count -eq 0
        $applied = Read-Host 'Type BOTH only if both AVDs attempted the same planned dish and both show the test goal (otherwise Enter)'
        if ($applied -ceq 'BOTH' -and $fresh) {
            $planned = @($afterOnline.intake | Where-Object { $_.planned -and -not $_.tombstone })
            $dedup = if ($planned.Count -eq 1) { 'PASS' } else { 'FAIL' }
            $goal = if (@($afterOnline.goal | Where-Object pilotGoal).Count -eq 1) { 'PASS' } else { 'FAIL' }
            Record 'pilot-single-planned-intake' $dedup "Live linked records after both attempts: $($planned.Count)."
            Record 'pilot-goal-readback' $goal 'Test goal matched both visible AVDs and the scoped Firebase readback only on PASS.'
        } else {
            Record 'pilot-single-planned-intake' 'NOT RUN' 'Fresh test day or dual AVD attempt not confirmed.'
            Record 'pilot-goal-readback' 'NOT RUN' 'Dual AVD goal not confirmed.'
        }
    }
    foreach ($device in $ready) { CollectDevice $device.serial $device.name 'online' }
    foreach ($device in $ready) {
        $networkBefore = Network $device.serial
        $checkpoint = RecoverNetwork $device $networkBefore
        try {
            Offline $device.serial
            Write-Host "On $($device.name), make a pending edit on the test date. Leave the other emulator online."
            if ((Read-Host 'Type RESTART after the local edit appears, or Enter to stop') -cne 'RESTART') { return }
            $null = Adb $device.serial @('shell','am','force-stop',$package)
            $offlineSince = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() + 1
            Start-Sleep -Seconds 1
            SaveText "$($device.name)-offline-launch.txt" (LaunchPilot $device.serial)
            Write-Host "On $($device.name), check a previously opened image and an unseen asset, and inspect the pending Nutrition change."
            $answer = Read-Host 'Type CAPTURE to collect the offline evidence'
            if ($answer -cne 'CAPTURE') { return }
            CollectDevice $device.serial $device.name 'offline' $offlineSince
            CheckMedia $device
        } finally { ConfirmNetworkRestored $device $networkBefore $checkpoint }
    }
    $null = Read-Host 'Confirm reconnect on both AVDs and inspect the other device for pending changes; press Enter to record final diagnostics'
    if ($uid) { $null = ReadTestScope $uid $testDay 'after-reconnect' }
    foreach ($device in $ready) { CollectDevice $device.serial $device.name 'reconnected' }
    SaveText 'pilot-capture.sha256' (CaptureDigest)
    Record $step PASS 'Raw device diagnostics collected. Scenario verdicts require corroborating UI/Firebase evidence.'
} catch {
    if ($step -eq 'release-evidence' -and $ResumeDirectory -and $report.input -and $report.input -cne $inputId) { throw }
    Record $step BLOCKED $_.Exception.Message
    throw
} finally {
    foreach ($key in $savedEnv.Keys) { [Environment]::SetEnvironmentVariable($key,$savedEnv[$key],'Process') }
    if (-not $EvidenceOnly -and $report.input -and (Test-Path -LiteralPath $reportFile)) {
        foreach ($item in @('calendar-and-legacy-migration','intake-goal-and-legacy-migration','two-device-sync-conflicts',
            'offline-persistence-and-uid-isolation','media-cache-and-performance','production-workout-history-restore')) {
            if (-not @($report.stages | Where-Object name -eq $item).Count) {
                Record $item 'NOT RUN' 'Requires scenario evidence. Build, instrumentation or successful capture do not by themselves establish this verdict.'
            }
        }
    }
    Write-Host "Acceptance reports: $out"
}
