# Third-party notices

## MediaMP

MusikKu Desktop uses MediaMP (Apache License 2.0) as its Compose Multiplatform playback API and MPV backend.

- Project: https://github.com/open-ani/mediamp
- License: https://www.apache.org/licenses/LICENSE-2.0

## MPV native runtime

The Windows x64 runtime is provided by `org.openani.mediamp:mediamp-mpv-runtime-windows-x64`. The upstream project identifies the bundled MPV runtime as LGPL-2.1-or-later (with the JNI wrapper under Apache-2.0).

- MPV project: https://github.com/mpv-player/mpv
- LGPL v2.1: https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html
- MediaMP runtime and licensing notes: https://github.com/open-ani/mediamp#license

When distributing installers, retain the applicable notices and comply with the LGPL requirements for the native runtime, including the ability to replace the dynamically loaded library and access to the corresponding source or written offer where required. Review the exact contents and notices of the pinned runtime artifact before publishing a release.

## Scope

The Windows x64 native runtime is intentionally selected instead of MediaMP's all-platform MPV runtime aggregator. The aggregator includes a Linux runtime that the upstream project identifies as GPL-3.0; it is not needed by this Windows-only release target.
