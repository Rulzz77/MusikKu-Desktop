$ErrorActionPreference = 'Stop'

$forbidden = @(
    'com\.android\.',
    'androidx\.',
    '\bandroid\.'
)

$files = Get-ChildItem -Path . -Recurse -File -Include *.kt,*.kts |
    Where-Object { $_.FullName -notmatch '[\\/]build[\\/]' }

$matches = Select-String -Path $files.FullName -Pattern $forbidden -AllMatches
if ($matches) {
    $matches | ForEach-Object { Write-Host "$($_.Path):$($_.LineNumber): $($_.Line.Trim())" }
    throw 'Android-specific reference detected in Desktop source/build files.'
}

Write-Host 'Separation check passed: no Android/AndroidX references found.'
