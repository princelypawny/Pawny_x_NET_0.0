# PAWNY X NETWORK — ENGINE 3.3.1

Android network-intelligence app for Android 8.0+ (API 26+). The product is a network diagnostics and supported local adaptation app; VPN is an optional protection layer.

## Active development branch
`codex/pawny-network-master-issue-13`

## Build and release
Requires JDK 17 and Android SDK 35:

    gradle :app:testDebugUnitTest
    gradle :app:assembleDebug
    gradle :app:assembleRelease

GitHub Actions runs unit tests, assembles both APK variants, verifies the application ID and version metadata, verifies APK signatures, and publishes SHA-256 checksums. The signed release APK is the update/install package. The debug APK uses Android's debug signing key and is not interchangeable with the signed release APK.

## Update compatibility
- Stable application ID: `com.pawny.network`.
- Current corrective build: `3.3.1`, version code `221`.
- The release workflow uses the existing user-owned `PAWNY_RELEASE_*` GitHub secrets and does not generate a new signing key.
- To update an installed release, install the new `app-release.apk` over the existing app. Do not uninstall first: a normal signed update retains app-private settings and encrypted VPN profiles.
- Android rejects an update if the signing certificate differs, or if the new version code is lower. If installation reports an update/signature conflict, stop and inspect the installed app's signing certificate; do not clear app data as a workaround.
- Debug APKs are debug-signed. Install the signed release APK for the production update path.

## Implemented features
- Liquid-glass dashboard with system / light / dark themes, an animated purple/lavender liquid-glass ambience with a manual motion toggle and visibility-aware pause, a floating four-destination glass navigation bar, a redesigned six-piece pawn-reflection hero artwork, and a purple/black adaptive launcher identity. The dashboard, Nexus browser, cards, controls and navigation share one violet glass visual system.
- Network Autopilot diagnostics plus automatic adaptation of PAWNY Smart Browse cache policy when the default network is metered, unvalidated, or Android estimates a low downstream link rate.
- Game Mode session timer, TCP reachability latency/jitter/failed-sample diagnostics, and UDP DNS response timing/failure estimate.
- Stream and Data Saver guidance, plus a persistent Smart Browse image-loading toggle to reduce browser data use.
- Nexus Browser with independent back / forward / home / reload controls, multi-tab management, an overflow menu, bookmarks, history, desktop-site request, clear-browsing-data privacy control, WebView Safe Browsing, host-based ad/tracker filtering with per-site trust allowlist, local MHTML offline saves, 50-page / 50 MiB storage limits, oldest-first cleanup, cache statistics and empty-archive recovery.
- Dashboard five-second device-wide RX/TX traffic-rate sample and per-app UID counters where Android exposes them.
- Live default-network callback refresh and VPN detection across Android's visible network list, separate from PAWNY's own WireGuard service state. VPN Super can be opened when visible to Android, but its private app state and throughput are not read.
- WireGuard userspace VPN backend and up to 20 named encrypted profiles in Android Keystore-backed storage.
- Gaming Mode with keep-screen-awake while PAWNY is foreground and optional user-authorized Priority DND with previous-setting restoration.

- Universal Link Downloader powered by yt-dlp Android wrapper 0.18.1: supports public media where the installed extractor can access it; includes quality selection, persistent WorkManager jobs, isolated per-job output directories, verified non-empty output before success, Android Downloads publishing and extractor update retry/version checks. TikTok browser impersonation is not claimed as supported until an Android-compatible curl-cffi runtime is bundled.\n- Shared TikTok / Instagram / other social links open inside Nexus. The movable edge-mounted Nexus Download Assistant scans the active page for exposed video, audio, image, document, archive and direct file links, then lets users download individual items or queue all detected items. Downloads use Android Download Manager, retain browser cookies and referrer where available, allow metered networks, report progress/status, and support retry and opening completed files. Android 10+ scoped storage routes videos to Movies/PAWNY X NETWORK, images to Pictures/PAWNY X NETWORK, audio to Music/PAWNY X NETWORK and other files to Download/PAWNY X NETWORK. Android 11+ requires no broad all-files permission. Android 8/9 use app-specific external storage to avoid requesting legacy broad storage access. Android 13+ notification permission is requested for download notifications. DRM, private, login-gated, blob-based, segmented and platform-restricted streams are not extracted or bypassed.

## Downloader compatibility notes\n- The current Android yt-dlp wrapper does not bundle a compatible curl-cffi browser-impersonation target. Updating the Python yt-dlp script alone cannot add a missing native dependency. Some TikTok links therefore remain unsupported until an Android/ARM64-compatible curl-cffi build and compatible Python runtime are integrated and tested.\n- The extractor updater retries one transient failure and verifies the installed version; a failed update retains the existing extractor. No updater success is claimed without version confirmation.\n- Download jobs use isolated work directories and cannot report success unless a non-empty output file is found and published to Android Downloads.\n\n## Honest platform limits
- Android does not let an ordinary app boost radio signal, reserve carrier bandwidth, shape another app's traffic, kill arbitrary background apps, or force a Wi-Fi/mobile handover.
- TCP failed samples are reachability failures, not true packet loss. UDP DNS response failures are application-level estimates and can be affected by resolver filtering. Neither is a substitute for packet capture or a game-server measurement.
- Device-wide RX/TX rates are observed traffic during the sample window, not maximum line speed or a controlled speed test.
- Nexus ad/tracker filtering is a best-effort host denylist for WebView requests. WebView request interception does not see every request or redirect, so this is not system-wide ad blocking or a complete malware/phishing detector. Android WebView Safe Browsing provides the browser threat interstitial when supported by the installed WebView provider.
- Nexus offline archives depend on WebView and site behaviour; they do not guarantee that every dynamic page works offline.
- VPN transport detection does not prove a remote peer handshake, absence of DNS/IP leaks, or which VPN app owns the tunnel.
- Android 11 physical-device acceptance, VPN Super reconnect behaviour, visual acceptance, and Secure Browse false-positive testing remain release gates.

## Production signing
Create and securely retain one Android release keystore. Do not commit it or share it in chat. Configure these GitHub Actions secrets once:
- `PAWNY_RELEASE_KEYSTORE_BASE64`
- `PAWNY_RELEASE_STORE_PASSWORD`
- `PAWNY_RELEASE_KEY_ALIAS`
- `PAWNY_RELEASE_KEY_PASSWORD`

The workflow decodes the keystore only into the temporary GitHub Actions runner. Keep a secure backup: losing the original signing key can prevent future in-place updates.

See `docs/CAPABILITY_STATUS.md`, `docs/SECURITY.md` and `docs/RELEASE_CHECKLIST.md`.


## 2.8.0 — Network Booster & Optimizer
- Adds a user-invoked, measured network optimization profile for Nexus Browser.
- Applies cache-first loading on metered, unvalidated, weak or estimated low-bandwidth links.
- Automatically adjusts Nexus page-image loading only after the user enables the optimizer.
- Adds an Android permission center with runtime notification and optional SIM-details requests, DND special-access settings, battery settings and the app-permissions shortcut.
- No fake radio boost, carrier bypass, cross-app traffic shaping or hidden permission escalation.


## 2.8.0 additions
- Local network history stores up to 48 snapshots, no more than one per minute while the dashboard is active.
- Stream Mode now has a dedicated short diagnostic using TCP reachability, UDP DNS response timing and observed device traffic. It does not inspect third-party player buffers.
- Nexus download queue prevents duplicate active URLs and supports cancelling pending, running or paused Download Manager entries.
- System appearance now applies the correct light/dark backdrop state. The Data Saver Settings shortcut uses a guarded action string with an OEM fallback.

- VPN tools include a user-triggered HTTPS public-egress check and a manual reconnect action for PAWNY's own active WireGuard tunnel. The public IP is not persisted; the check does not prove DNS/IPv6 leak protection or remote handshake age.
- Network history sampling is scheduled only while the dashboard Activity is visible and is stopped when it leaves the foreground.


## 2.9.1 — public media downloads
- Nexus classifies downloads using response MIME type and recognized file extensions.
- Android 10+ saves into public Movies, Pictures, Music or Download collections under PAWNY X NETWORK, allowing the system media provider and file pickers to index completed files.
- Android 8/9 retain an app-specific external-storage fallback so the app does not silently request broad storage access.
- A focused unit-test suite covers video, image, audio, document and unknown-file routing.


## Corrective release audit (3.3.1)
- The adaptive launcher icon, dashboard mark and animated backdrop use the supplied crowned-pawn / toppled-king WebP artwork. The simplified vector is no longer used for those image placements.
- The release workflow now fails if the user-owned release-signing secrets are unavailable; it must not silently produce a debug-only artifact while appearing to be a release build.
- Automated CI is not device acceptance. Background audio service, persistent playlists, PiP/full-screen media, peer-handshake telemetry, packet-level DNS/IPv6 leak testing, VPN handover/reboot recovery, Android 11 device permissions and real-site download compatibility remain unverified until tested on target hardware.
- TikTok browser impersonation remains unsupported by the current packaged Android runtime because Android-compatible curl-cffi is not bundled. DRM, private/login-gated and access-controlled content are not bypassed.
