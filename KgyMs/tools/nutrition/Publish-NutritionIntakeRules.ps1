#Requires -Version 5.1
[CmdletBinding(SupportsShouldProcess = $true, ConfirmImpact = 'High')]
param(
    [ValidateSet('Preview', 'Publish', 'Verify', 'Rollback')]
    [string] $Mode = 'Preview',
    [Parameter(Mandatory = $true)]
    [string] $InputDirectory
)

$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$inputPath = (Resolve-Path -LiteralPath $InputDirectory).Path
$outputPath = Join-Path ([IO.Path]::GetTempPath()) ('KgyMs-M4-rules-' + $Mode.ToLowerInvariant() + '-' + [guid]::NewGuid().ToString('n'))

if ($Mode -in @('Publish', 'Rollback') -and -not $PSCmdlet.ShouldProcess('kgyms-72c74-default-rtdb Rules', $Mode)) { return }
$runner = Join-Path $root 'firebase-tests/scripts/nutrition-intake-production.mjs'
node $runner $Mode $inputPath $outputPath
if ($LASTEXITCODE -ne 0) { throw "Rules $Mode stopped. See the message above and any files written to $outputPath." }
