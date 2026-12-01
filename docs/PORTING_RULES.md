# Desktop porting rules

## Repository boundary

`MusikKu-Desktop` is an independent application. It must build without checking out, configuring, or including the Android repository.

## Allowed sharing

- Port algorithms and data contracts after checking their dependencies and license obligations.
- Re-implement Android-owned behavior using JVM or Windows APIs.
- Keep desktop-specific persistence, playback, media-session integration, device routing, and packaging in this repository.

## Not allowed

- `include(":app")`, Android Gradle plugins, Android SDK configuration, or `android.*` imports.
- AndroidX, Media3 Android, WorkManager, Android camera APIs, Android Cast APIs, or Android-only native libraries.
- A live Gradle project dependency or Git submodule pointing at `Rulzz77/Musikku`.
- Changes to the Android repository as a side effect of Desktop work.

## Porting process

1. Identify the Android feature's behavior and tests.
2. Separate platform-independent rules from Android integration.
3. Port/adapt the platform-independent part into the Desktop project.
4. Implement a JVM/Windows adapter.
5. Add automated tests and verify on Windows before marking the feature complete.

A feature is not complete merely because its screen or button is visible.
