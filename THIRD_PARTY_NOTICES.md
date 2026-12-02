# Third-party notices

## Lisensi source code MusikKu Desktop

Kode asli yang ditulis untuk repository ini dilisensikan di bawah **GNU General Public License v3.0 only (GPL-3.0-only)**. Salinan lengkap lisensi ada di [LICENSE](LICENSE). Pemberitahuan hak cipta ada di [COPYRIGHT.md](COPYRIGHT.md).

Lisensi ini tidak mengubah lisensi komponen pihak ketiga yang tetap berada di bawah lisensinya masing-masing.

## YouTube Music stream extraction

The Desktop YouTube Music playback path uses these GPL-3.0 components:

- [InnerTubeX](https://github.com/MetrolistGroup/innertubex), version `v0.13.0`, GPL-3.0.
  - Pinned source: https://github.com/MetrolistGroup/innertubex/tree/v0.13.0
  - License: https://github.com/MetrolistGroup/innertubex/blob/v0.13.0/LICENSE
- [QuackJS](https://github.com/MetrolistGroup/quackjs), version `0.1.4`, GPL-3.0.
  - Pinned source: https://github.com/MetrolistGroup/quackjs/tree/0.1.4
  - License: https://github.com/MetrolistGroup/quackjs/blob/0.1.4/LICENSE

These dependencies are used for guest playback extraction. MusikKu Desktop does not provide them with a Google account cookie, session token, or OAuth credential.

## MediaMP and Windows MPV runtime

- [MediaMP](https://github.com/open-ani/mediamp), version `0.5.3`, Apache-2.0. Source: https://github.com/open-ani/mediamp/tree/v0.5.3
- The selected Windows x64 MPV runtime is built with MPV's `-Dgpl=false` configuration. The upstream MediaMP project identifies its Windows runtime as Apache-2.0 (JNI wrapper) plus LGPL-2.1-or-later (native libraries).
- [MPV source](https://github.com/mpv-player/mpv/tree/41f6a645068483470267271e1d09966ca3b9f413), pinned commit `41f6a645068483470267271e1d09966ca3b9f413`.
- [FFmpeg source](https://github.com/FFmpeg/FFmpeg/tree/449453a9713aa1af31a12e148fb0caba80ed02d7), pinned commit `449453a9713aa1af31a12e148fb0caba80ed02d7`.
- [dav1d source](https://github.com/videolan/dav1d/tree/54706fc6bc0cdecab7e9593974a4039cc038fca7), pinned commit `54706fc6bc0cdecab7e9593974a4039cc038fca7`.

MediaMP build scripts and the Windows dependency matrix are in its pinned source tree, especially [mediamp-mpv/dependency.md](https://github.com/open-ani/mediamp/blob/v0.5.3/mediamp-mpv/dependency.md) and [.gitmodules](https://github.com/open-ani/mediamp/blob/v0.5.3/.gitmodules). The Windows runtime also includes supporting MSYS2 UCRT64 libraries; their upstream project names and build integration are documented in that dependency matrix.

## Webcam QR scanning and QR decoding

The optional Desktop webcam QR scanner uses these third-party components:

- [Webcam Capture](https://github.com/sarxos/webcam-capture), version `0.3.12`, MIT. The project license is included in [licenses/MIT-webcam-capture.txt](licenses/MIT-webcam-capture.txt).
- [Webcam Capture Native Driver](https://github.com/eduramiba/webcam-capture-driver-native), version `1.3.1`, Apache-2.0. Its Windows runtime uses Microsoft Media Foundation by default and includes a DirectShow fallback.
- [ZXing](https://github.com/zxing/zxing), version `3.5.3`, Apache-2.0, for QR generation and decoding.
- [JNA](https://github.com/java-native-access/jna), version `5.18.1`, Apache-2.0, and JNA Platform, used by the native webcam driver.

The camera is not opened during application startup. The user explicitly starts scanning from the Listen Together page; the camera is closed when the scan succeeds, fails, is cancelled, or the dialog closes. QR data is decoded locally and is not uploaded to a third-party QR service.

## Other licenses

- The MediaMP wrapper, Webcam Capture Native Driver, ZXing, and JNA are Apache-2.0. A copy is in [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).
- Webcam Capture is MIT. Its license text is in [licenses/MIT-webcam-capture.txt](licenses/MIT-webcam-capture.txt).
- LGPL-2.1 text is in [licenses/LGPL-2.1.txt](licenses/LGPL-2.1.txt).
- The project GPL-3.0-only text is in [LICENSE](LICENSE).

## Corresponding source with releases

Each Windows release workflow creates these source assets alongside the MSI and EXE installers:

1. `MusikKu-Desktop-Source-<version>.zip`: exact source tree for the release commit.
2. `MusikKu-Desktop-Third-Party-Sources-<version>.zip`: pinned upstream source snapshots for InnerTubeX, QuackJS, MediaMP, MPV, FFmpeg, and dav1d.

The source archives are published on the same GitHub Release page as the installers, without charge. The included MPV/FFmpeg source snapshots, MediaMP build scripts, and dependency matrix provide the corresponding-source trail for the LGPL Windows media runtime. The Windows runtime libraries are dynamically loaded by MediaMP; users should retain the ability to replace those libraries as provided by the upstream runtime design.

This notice is informational and does not replace the license texts. Review the pinned upstream files and release source assets when redistributing modified builds.
