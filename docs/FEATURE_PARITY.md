# Android → Desktop feature parity

This is a tracking document, not a claim that every Android feature already works on Windows.

| Area | Desktop target | Status |
|---|---|---|
| Application shell and navigation | Standalone resizable Windows app | Implemented in UI; Windows run validation pending |
| Home / Explore / Search / Library | Desktop-optimized pages | Home shows live local collection counts and quick genre search; Explore loads server-defined mood/genre grids from the anonymous WEB_REMIX browse endpoint, with local search shortcuts as a network fallback; category selection starts a guest YouTube Music song search. Search filters and persistent local playlists are integrated. Curated editorial shelves and full album/artist detail browsing are not implemented yet |
| Settings | Persist dark/light theme, initial volume, startup destination, auto-next and reduced motion; separate JSON settings file | Implemented in code; Indonesian/English UI text, language persistence, and reduced-motion toggle are implemented. Reduced motion keeps artwork static and disables animated lyric auto-scroll while leaving audio crossfade unchanged. Windows restart, readability and physical playback validation pending |
| Local audio playback | File picker, MPV playback, play/pause, seek, software volume | Implemented in code; physical Windows audio validation pending |
| Audio formats | MP3, AAC, FLAC, Opus, and MPV-supported formats | Supplied by the pinned MPV/FFmpeg runtime; sample-file matrix pending |
| YouTube Music search and playback | Guest catalogue search, direct audio URL resolution, MPV streaming | Implemented in code; Windows live-stream validation pending |
| Spotify Import | Import public playlist links without Spotify login; strict YouTube Music matching, manual replacement, and local playlist save | Implemented in code; public playlist/network and Windows validation pending |
| Local playlists and personal collection | Create, list, delete playlists; save/remove YouTube Music tracks and local file references; persistent JSON storage under the current Windows user's app-data folder | Implemented in code; Windows user-data persistence and local-file playback validation pending |
| Backup & restore | Versioned ZIP with playlist data, Spotify manual corrections, OfflineMusic index and full managed audio copies; SHA-256 validation and rollback | Implemented in code; Windows file chooser, large archive and recovery validation pending |
| Queue, playback history, shuffle, repeat | Add to queue from search, queue dialog, next/previous, automatic next on track end | Implemented in code; real Windows playback transition validation pending |
| Sleep timer | 5-minute to 12-hour countdown, stop after current track, and a 30-second volume fade | Implemented in code; playback timing and fade validation pending on Windows |
| Lyrics and translation | LRCLIB synced lines, local .lrc sidecars, seek-to-line, and on-demand Indonesian/English translation | Implemented in code; live provider, translation service and Windows sync validation pending |
| Canvas / artwork motion | Silent looping MPV surface; verified Apple Music, Tidal and community motion artwork; YouTube thumbnail fallback | Implemented in code; Windows hardware decode, loop, pause/resume and cache validation pending. Original Spotify Canvas session integration is not included yet |
| Offline library and file management | Copy user-selected audio into app-managed storage; hash-based duplicate detection; play and remove managed copies | Implemented in code; Windows file operations, storage and playback validation pending. Online-stream downloads are not implemented |
| AutoMix / crossfade | Optional equal-power 3–12 second crossfade using a preloaded second MPV player; previews and commits the exact selected queue item, including shuffle | Implemented in code; physical Windows overlap, stream prebuffer and rapid-skip/pause validation pending. Unknown/short incoming tracks and Repeat One use normal track transitions. Beat-aware mixing remains planned. A persisted 10-band MPV/FFmpeg equalizer with presets and per-band gain controls is implemented in code; physical listening and clipping/headroom validation remain pending |
| Listen Together | Existing party protocol with desktop lifecycle handling | Anonymous HTTP/WebSocket room client and room-management UI implemented. Player controls route to the shared room; each Desktop resolves its own YouTube Music stream, prepares it paused, then applies server-clock position and scheduled start with drift correction. Personal queue/file override remains separate. Android-compatible invite URL and room QR display are implemented; QR image-file import and webcam scanning are implemented in code, with local QR decoding and camera cleanup. Physical webcam compatibility and live Android↔Windows listening validation remain pending |
| Discord Rich Presence | Desktop Discord integration | Planned |
| Audio output / USB DAC | Windows device enumeration and MPV output routing | Implemented in code using MPV's native audio-device list; output IDs are applied to both active and standby players and persisted per user. USB DAC detection, hot-plug recovery, and real hardware playback validation on Windows remain pending |
| Google Cast | Evaluate a Windows-compatible sender integration | Needs assessment |
| QR join | Android-compatible room QR, image import, webcam scanning, and manual invite-code fallback | QR generation/share, PNG/JPG/BMP/GIF file import, and webcam frame decoding implemented in code. Camera device detection, open/close lifecycle and UI flow have JVM coverage where hardware-independent; real camera testing on Windows remains pending |
| Windows installer | EXE and MSI with MPV native runtime | EXE/MSI packaging, output verification, and artifact upload passed on PR CI; physical install/upgrade/uninstall testing remains pending |

## Feature acceptance rule

Mark a feature as complete only after the real behavior works, error states are handled, and an automated test or reproducible Windows validation is recorded. Compile success alone is not proof of audible playback on a physical device.
