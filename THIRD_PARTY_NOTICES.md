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


## YouTube Music stream extraction

The Desktop YouTube Music playback path uses the following pinned dependencies:

- [InnerTubeX](https://github.com/MetrolistGroup/innertubex), version `v0.13.0`, licensed under GPL-3.0: https://github.com/MetrolistGroup/innertubex/blob/v0.13.0/LICENSE
- [QuackJS](https://github.com/MetrolistGroup/quackjs), version `0.1.4`, used by InnerTubeX for player signature and throttling transforms and licensed under GPL-3.0: https://github.com/MetrolistGroup/quackjs/blob/v0.1.4/LICENSE

These dependencies are used for guest playback extraction. MusikKu Desktop does not provide them with a Google account cookie, session token, or OAuth credential.

**Distribution impact:** InnerTubeX and QuackJS are GPL-3.0 components. Distributing a combined MusikKu Desktop executable that links these components requires a GPL-3.0-compliant source and notice distribution strategy for the combined work. Before publishing MSI/EXE installers, review the exact dependency graph, provide the corresponding source and required notices under the applicable GPL terms, and obtain legal review if needed. The current CI artifact is for development/testing, not a public release.
