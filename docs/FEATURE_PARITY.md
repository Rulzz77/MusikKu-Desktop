# Android → Desktop feature parity

This is a tracking document, not a claim that these features already work on Windows.

| Area | Desktop target | Status |
|---|---|---|
| Application shell and navigation | Standalone resizable Windows app | Shell implemented; Windows run validation pending |
| Home / Explore / Search / Library | Desktop-optimized pages | UI scaffolds implemented; data integration pending |
| Settings | Desktop-only preferences | Information layout implemented; persistence pending |
| Player dock | Persistent desktop player controls | Visual placeholder only; playback not active |
| YouTube Music search and playback | JVM-compatible source layer + Windows playback engine | Planned |
| Spotify Import | Playlist import and persistent matching | Planned |
| Local playlists and personal collection | Desktop filesystem/database storage | Planned |
| Queue, history, shuffle, sleep timer | Desktop playback controller | Planned |
| Lyrics and translation | JVM-compatible provider logic | Planned |
| Canvas / artwork motion | Desktop video decoding and rendering | Planned |
| Downloads and offline library | Desktop download manager and file storage | Planned |
| Equalizer / AutoMix / crossfade | Windows audio pipeline | Planned |
| Listen Together | Existing party protocol with desktop lifecycle handling | Planned |
| Discord Rich Presence | Desktop Discord integration | Planned |
| Audio output / USB DAC | Windows device enumeration and output engine | Planned |
| Google Cast | Evaluate a Windows-compatible sender integration | Needs assessment |
| QR join | Webcam scan or manual invite-code fallback | Planned |
| Windows installer | EXE and MSI | Packaging configured; validation pending |

## Feature acceptance rule

Mark a feature as complete only after the real behavior works, error states are handled, and an automated test or reproducible Windows validation is recorded.
