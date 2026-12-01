$ErrorActionPreference = 'Stop'

# Compose Multiplatform uses the androidx.compose namespace on Desktop too.
# Block Android platform APIs and Android-only AndroidX libraries without
# rejecting the Compose artifacts required by this JVM application.
$forbidden = @(
    'com\.android\.',
    'androidx\.(activity|appcompat|biometric|browser|camera|core|credentials|fragment|lifecycle|media|media3|navigation|palette|security|work)\.',
    '\bandroid\.'
)

$files = Get-ChildItem -Path . -Recurse -File -Include *.kt,*.kts |
    Where-Object { $_.FullName -notmatch '[\\/]build[\\/]' }

if (-not $files) {
    throw 'No Kotlin or Gradle source files found to validate.'
}

$matches = Select-String -Path $files.FullName -Pattern $forbidden -AllMatches -CaseSensitive
if ($matches) {
    $matches | ForEach-Object { Write-Host "$($_.Path):$($_.LineNumber): $($_.Line.Trim())" }
    throw 'Android-specific reference detected in Desktop source/build files.'
}

Write-Host 'Separation check passed: Compose Multiplatform is allowed; Android platform APIs and Android-only AndroidX libraries are absent.'
