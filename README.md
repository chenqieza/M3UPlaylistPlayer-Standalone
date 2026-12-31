# M3U Playlist Player — Standalone CloudStream Edition

Independent implementation for the official/original CloudStream plugin API. It does **not** reuse the XR-locked plugin bytecode, `p.bin`, signature checks, XR Vault, or XR attestation components.

## Current implementation

- Multiple saved M3U/M3U8 playlist URLs.
- Add, edit, delete, enable and disable playlists in the plugin settings dialog.
- One CloudStream Live provider is registered for each enabled playlist.
- `#EXTINF` metadata: channel title, `tvg-id`, `tvg-name`, `tvg-logo`, and `group-title`.
- `#EXTGRP`, relative stream URLs, per-channel pipe-style headers (`|User-Agent=...&Referer=...`), `#EXTVLCOPT` User-Agent/Referer/Origin/Cookie, common `#EXTHTTP` JSON headers and Kodi stream-header metadata.
- Search by channel name, group, or EPG ID.
- XMLTV EPG URL (manual setting or `url-tvg` / `x-tvg-url` / `tvg-url` in the M3U header); the channel detail page displays Now/Next when matching programme data exists.
- M3U8, DASH and direct-video link type detection, passed to the CloudStream player with playlist headers.
- Short in-memory playlist and EPG caches, plus persisted group-name cache.

## Important limitations in this first build

- This is an independent first implementation, not a byte-for-byte or feature-for-feature copy. The XR plugin's actual inner implementation is hidden in `p.bin`, so features that are not visible in the published metadata/DEX cannot be confirmed.
- The first version accepts remote `http://` or `https://` playlist URLs. Local file picking and Xtream Codes login are not implemented.
- XMLTV is shown on a channel's detail page; this is not yet a full-grid electronic programme guide.
- Settings changes are saved immediately, but CloudStream registers provider instances at plugin load. Reopen CloudStream after adding, changing, enabling, or deleting a playlist.
- The project has **not yet been compiled against the CloudStream artifacts** in this environment because Gradle/Android build tools are not installed and the dependency hosts cannot be reached from the build container. The standalone M3U parser has passed a local Kotlin smoke test. The included GitHub Actions workflow is configured to build the `.cs3` after this source project is pushed to a GitHub repository. Until a successful CI build is produced and tested in CloudStream, this ZIP is source code, not an installable plugin.

## Build

The Gradle configuration follows the current `recloudstream/extensions` build layout and the `recloudstream/TestPlugins` template. With Java 17 and Gradle 8.12 installed:

```bash
gradle :M3UPlaylistPlayer:make
```

The plugin Gradle task creates the `.cs3` artifact under the module build directory. The GitHub Actions workflow runs the same build and uploads the resulting `.cs3` as an Actions artifact.

## Install in CloudStream

After the `.cs3` is built, install it using CloudStream's local plugin installation/import flow. Open the provider selector from the Home screen to choose the provider for the playlist you added.
