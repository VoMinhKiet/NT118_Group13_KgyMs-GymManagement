#Requires -Version 5.1
[CmdletBinding()]
param(
    [switch] $DryRun,
    [switch] $Upload,
    [switch] $DynamicFolders,
    [string[]] $OnlyId = @(),
    [string] $OriginalsDirectory,
    [string] $OutputDirectory = (Join-Path ([IO.Path]::GetTempPath()) 'KgyMs-member-media')
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if ($DryRun -and $Upload) { throw 'Choose -DryRun or -Upload.' }

$cloud = 'lmt9bi0c'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$destination = [IO.Path]::GetFullPath($OutputDirectory)
if ($destination.Equals($root, [StringComparison]::OrdinalIgnoreCase) -or
    $destination.StartsWith($root + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Use an output directory outside the worktree.'
}
$inputManifest = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'assets.json') -Encoding UTF8 -Raw | ConvertFrom-Json
if ($inputManifest.schemaVersion -ne 1 -or $inputManifest.cloudName -ne $cloud) { throw 'Unexpected inventory version or cloud.' }
$originals = if ($OriginalsDirectory) { (Resolve-Path -LiteralPath $OriginalsDirectory).Path }
    else { & (Join-Path $PSScriptRoot 'Export-MemberMediaOriginals.ps1') }
Add-Type -AssemblyName System.Drawing
$files = @{}
$hashes = @{}
$publicIds = @{}
$assets = @{}
foreach ($row in $inputManifest.assets) {
    switch -CaseSensitive ($row.kind) {
        'food' {
            if ($row.id -cnotmatch '^[1-9][0-9]{0,9}$') { throw 'Invalid food ID.' }
            $key = "fdc:$($row.id)"
            $public = "nutrition/fdc_$($row.id)"
        }
        'meal' {
            if ($row.id -cnotmatch '^[a-z0-9_]{1,80}$') { throw 'Invalid meal ID.' }
            $key = "meal:$($row.id)"
            $public = "nutrition/meal_$($row.id)"
        }
        'exercise' {
            if ($row.id -cnotmatch '^[a-z0-9-]{1,80}$') { throw 'Invalid exercise ID.' }
            $key = "exercise:$($row.id)"
            $public = "exercise-images/$($row.id)"
        }
        default { throw 'Invalid content kind.' }
    }
    if ($row.publicId -cne $public -or $row.file -cnotmatch '^KgyMs/app/src/main/res/drawable-nodpi/(food|meal|exercise)_[a-z0-9_]+\.jpg$') {
        throw "Unexpected upload mapping for $key."
    }
    if ($assets.ContainsKey($key) -or $files.ContainsKey($row.file) -or $publicIds.ContainsKey($public)) {
        throw "Duplicate catalog id, file or public id for $key."
    }
    $path = Join-Path $originals $row.file
    $item = Get-Item -LiteralPath $path
    $hash = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($item.Length -ne $row.bytes -or $hash -cne $row.sha256 -or $hashes.ContainsKey($hash)) {
        throw "Changed or duplicate image for $key."
    }
    $image = [Drawing.Image]::FromFile($path)
    try {
        if ($image.RawFormat.Guid -ne [Drawing.Imaging.ImageFormat]::Jpeg.Guid -or
            $image.Width -ne $row.width -or $image.Height -ne $row.height -or
            $image.Width * 3 -ne $image.Height * 4) { throw "Unexpected JPEG for $key." }
    } finally { $image.Dispose() }
    $assets[$key] = $row
    $hashes[$hash] = $true
    $files[$row.file] = $true
    $publicIds[$public] = $true
}
$counts = @{}
foreach ($group in ($inputManifest.assets | Group-Object kind)) { $counts[$group.Name] = $group.Count }
if ($assets.Count -ne 104 -or $counts['food'] -ne 47 -or $counts['meal'] -ne 31 -or $counts['exercise'] -ne 26) {
    throw 'The inventory must account for 104 content photos.'
}
if (@($inputManifest.localOnlyHeroes).Count -ne 4) { throw 'Expected four local-only hero images.' }
foreach ($hero in $inputManifest.localOnlyHeroes) {
    if ($hero.file -cnotmatch '^KgyMs/app/src/main/res/drawable-nodpi/plan_hero_(workout|rest)(_dark)?\.jpg$') {
        throw 'Invalid local hero path.'
    }
    $path = Join-Path $root $hero.file
    if ((Get-Item -LiteralPath $path).Length -ne $hero.bytes -or
        (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash.ToLowerInvariant() -cne $hero.sha256) {
        throw "Changed local hero: $($hero.file)"
    }
}
foreach ($selected in $OnlyId) {
    if (-not $assets.ContainsKey($selected)) { throw "Unknown catalog ID: $selected" }
}
$queue = @($assets.Keys | Sort-Object | Where-Object { $OnlyId.Count -eq 0 -or $_ -cin $OnlyId })
if ($queue.Count -eq 0) { throw 'No images selected.' }
if (-not $Upload) {
    $queue | ForEach-Object { "$_ -> $($assets[$_].publicId) ($($assets[$_].bytes) bytes)" }
    Write-Output "Dry-run verified 104 content photos and 4 local hero images. Selected $($queue.Count) uploads. No network calls."
    return
}

Add-Type -AssemblyName System.Net.Http
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$apiKey = Read-Host "Cloudinary API key for $cloud"
$secretInput = Read-Host 'Cloudinary API secret' -AsSecureString
if ([string]::IsNullOrWhiteSpace($apiKey) -or $secretInput.Length -eq 0) { throw 'Cloudinary credentials are required.' }
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secretInput)
try { $secret = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer); $secretInput.Dispose() }
$utf8 = [Text.UTF8Encoding]::new($false)
$basic = [Convert]::ToBase64String($utf8.GetBytes("$($apiKey):$secret"))
$run = Join-Path $destination ('run-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + ([guid]::NewGuid().ToString('n').Substring(0,8)))
$null = New-Item -ItemType Directory -Path $run -Force
$api = "https://api.cloudinary.com/v1_1/$cloud"
$handler = [Net.Http.HttpClientHandler]::new()
$handler.AllowAutoRedirect = $false
$client = [Net.Http.HttpClient]::new($handler)
$client.Timeout = [TimeSpan]::FromSeconds(45)
$results = New-Object 'System.Collections.Generic.List[object]'
$nutrition = [ordered]@{}
$exercise = [ordered]@{}

function Send-CloudinaryRequest([Net.Http.HttpRequestMessage] $Request) {
    $response = $null
    try {
        $response = $client.SendAsync($Request).GetAwaiter().GetResult()
        $status = [int]$response.StatusCode
        $body = if ($status -ge 200 -and $status -le 299) {
            $response.Content.ReadAsStringAsync().GetAwaiter().GetResult() | ConvertFrom-Json
        } else { $null }
        return [pscustomobject]@{ Status=$status; Body=$body }
    } finally {
        if ($null -ne $response) { $response.Dispose() }
        $Request.Dispose()
    }
}

function Get-Sha256([byte[]] $Bytes) {
    $algorithm = [Security.Cryptography.SHA256]::Create()
    try { return ([BitConverter]::ToString($algorithm.ComputeHash($Bytes))).Replace('-','').ToLowerInvariant() }
    finally { $algorithm.Dispose() }
}

function Send-Photo($Row) {
    $bytes = [IO.File]::ReadAllBytes((Join-Path $originals $Row.file))
    if ((Get-Sha256 $bytes) -cne $Row.sha256) { throw 'Source changed since preflight.' }
    for ($attempt = 1; $attempt -le 4; $attempt++) {
        $timestamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
        $context = "kgyms_sha256=$($Row.sha256)"
        $signed = "context=$context&overwrite=false&public_id=$($Row.publicId)&timestamp=$timestamp"
        $body = [Net.Http.MultipartFormDataContent]::new()
        $fields = [ordered]@{
            context=$context; overwrite='false'; public_id=$Row.publicId; timestamp=[string]$timestamp
            api_key=$apiKey
        }
        if ($DynamicFolders) {
            $fields['asset_folder'] = $Row.publicId.Split('/')[0]
            $signed = "asset_folder=$($fields['asset_folder'])&$signed"
        }
        $fields['signature'] = Get-Sha256 ($utf8.GetBytes($signed + $secret))
        foreach ($field in $fields.Keys) { $body.Add([Net.Http.StringContent]::new([string]$fields[$field]), $field) }
        $media = [Net.Http.ByteArrayContent]::new($bytes)
        $media.Headers.ContentType = [Net.Http.Headers.MediaTypeHeaderValue]::new('image/jpeg')
        $body.Add($media,'file',[IO.Path]::GetFileName($Row.file))
        $request = [Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::Post, "$api/image/upload")
        $request.Content = $body
        $retry = $false
        try {
            $outcome = Send-CloudinaryRequest $request
            $retry = $outcome.Status -in @(408,420,429,500,502,503,504)
            if (-not $retry) { return $outcome }
        } catch [Net.Http.HttpRequestException], [Threading.Tasks.TaskCanceledException] {
            $retry = $true
        }
        if ($attempt -lt 4 -and $retry) { Start-Sleep -Seconds ([Math]::Pow(2,$attempt)) }
    }
    throw 'Upload response unavailable after retries. It is safe to rerun the same public ID.'
}

function Confirm-ExistingPhoto($Row) {
    $encoded = [Uri]::EscapeDataString($Row.publicId)
    $request = [Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::Get, "$api/resources/image/upload/${encoded}?context=true")
    $request.Headers.Authorization = [Net.Http.Headers.AuthenticationHeaderValue]::new('Basic',$basic)
    $existing = Send-CloudinaryRequest $request
    if ($existing.Status -ne 200) { throw "Existing asset verification failed (HTTP $($existing.Status))." }
    $remote = $existing.Body
    if ($null -eq $remote.PSObject.Properties['context'] -or
        $null -eq $remote.context.PSObject.Properties['custom'] -or
        $null -eq $remote.context.custom.PSObject.Properties['kgyms_sha256'] -or
        $remote.context.custom.kgyms_sha256 -cne $Row.sha256) {
        throw 'Existing asset has an unverified fingerprint. The asset was left unchanged.'
    }
    return $remote
}

function Get-Metadata($Row, $Remote) {
    $urlPattern = '^https://res\.cloudinary\.com/lmt9bi0c/image/upload/v[1-9][0-9]{0,18}/' + [regex]::Escape($Row.publicId) + '\.jpg$'
    if ($Remote.public_id -cne $Row.publicId -or $Remote.secure_url -cnotmatch $urlPattern -or
        $Remote.width -ne $Row.width -or $Remote.height -ne $Row.height) { throw 'Unexpected Cloudinary delivery URL or image dimensions.' }
    return [ordered]@{
        url=$Remote.secure_url; publicId=$Row.publicId; sha256=$Row.sha256
        width=$Row.width; height=$Row.height; bytes=$Row.bytes
        updatedAt=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
    }
}

function Save-Json([string] $Name, [object] $Data) {
    $file = Join-Path $run $Name
    $temp = $file + '.tmp'
    [IO.File]::WriteAllText($temp, ((ConvertTo-Json -InputObject $Data -Depth 7) + [Environment]::NewLine), $utf8)
    if ([IO.File]::Exists($file)) {
        [IO.File]::Replace($temp,$file,[System.Management.Automation.Language.NullString]::Value)
    }
    else { [IO.File]::Move($temp,$file) }
}

try {
    foreach ($key in $queue) {
        $row = $assets[$key]
        $status = 'failed'
        $message = $null
        $metadata = $null
        try {
            $response = Send-Photo $row
            if ($response.Status -eq 409 -or ($response.Body -and $response.Body.PSObject.Properties['existing'] -and $response.Body.existing)) {
                $metadata = Get-Metadata $row (Confirm-ExistingPhoto $row)
                $status = 'verified-existing'
            } elseif ($response.Status -ge 200 -and $response.Status -le 299) {
                $metadata = Get-Metadata $row $response.Body
                $status = 'created'
            } else {
                throw "Cloudinary rejected upload (HTTP $($response.Status))."
            }
            if ($row.kind -eq 'exercise') { $exercise[$row.id] = $metadata }
            else { $nutrition[$key] = $metadata }
        } catch {
            # Safe status only. HTTP bodies, Authorization and signing fields are never saved.
            if ($_.FullyQualifiedErrorId -eq $_.Exception.Message -and $_.Exception.GetType() -eq [System.Management.Automation.RuntimeException]) {
                $message = $_.Exception.Message
            }
            else { $message = 'Request or response validation failed.' }
        }
        $results.Add([ordered]@{ catalogId=$key; publicId=$row.publicId; status=$status; message=$message; metadata=$metadata })
        Save-Json 'upload-results.json' ([ordered]@{cloudName=$cloud; planned=$queue.Count; results=$results.ToArray()})
        Save-Json 'nutritionImageCatalog.json' $nutrition
        Save-Json 'exerciseImageCatalog.json' $exercise
        Write-Output "$key $status"
    }
} finally {
    $client.Dispose()
    $basic = $null
    $secret = $null
}
$created = @($results | Where-Object { $_.status -eq 'created' }).Count
$verified = @($results | Where-Object { $_.status -eq 'verified-existing' }).Count
$failed = $results.Count - $created - $verified
Write-Output "Reports: $run"
Write-Output "Created: $created. Verified existing: $verified. Failed: $failed. Firebase writes: 0."
if ($failed -gt 0) { exit 1 }
