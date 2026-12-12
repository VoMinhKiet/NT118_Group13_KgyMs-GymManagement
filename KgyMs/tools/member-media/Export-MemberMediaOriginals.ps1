#Requires -Version 5.1
[CmdletBinding()]
param(
    [string] $OutputDirectory = (Join-Path ([IO.Path]::GetTempPath()) ('KgyMs-member-media-originals-' + [guid]::NewGuid().ToString('n')))
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$destination = [IO.Path]::GetFullPath($OutputDirectory)
if ($destination.Equals($root, [StringComparison]::OrdinalIgnoreCase) -or
    $destination.StartsWith($root + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase) -or
    (Test-Path -LiteralPath $destination)) {
    throw 'Choose a new output directory outside the worktree.'
}

$inventory = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'assets.json') -Raw -Encoding UTF8 | ConvertFrom-Json
$revision = $inventory.originalRevision
$files = @($inventory.assets | ForEach-Object { $_.file })
if ($revision -cnotmatch '^[a-f0-9]{40}$' -or $files.Count -ne 104 -or
    @($files | Sort-Object -Unique).Count -ne 104 -or
    @($files | Where-Object { $_ -cnotmatch '^KgyMs/app/src/main/res/drawable-nodpi/(food|meal|exercise)_[a-z0-9_]+\.jpg$' }).Count -ne 0) {
    throw 'Unexpected image archive inventory.'
}

git -C $root cat-file -e ($revision + '^{commit}')
if ($LASTEXITCODE -ne 0) { throw 'Original media revision is absent. Fetch the commit recorded in assets.json.' }
$null = New-Item -ItemType Directory -Path $destination
$zip = Join-Path $destination 'originals.zip'
git -C $root archive --format=zip "--output=$zip" $revision -- $files
if ($LASTEXITCODE -ne 0) { throw 'Could not archive the original images.' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$originals = Join-Path $destination 'files'
[IO.Compression.ZipFile]::ExtractToDirectory($zip, $originals)
foreach ($asset in $inventory.assets) {
    $file = Join-Path $originals $asset.file
    if ((Get-Item -LiteralPath $file).Length -ne $asset.bytes -or
        (Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant() -cne $asset.sha256) {
        throw "Original does not match inventory: $($asset.file)"
    }
}
Write-Output $originals
