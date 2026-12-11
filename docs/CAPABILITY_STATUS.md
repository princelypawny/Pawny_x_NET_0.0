# PAWNY X NETWORK — Capability status (3.3.1)

This document separates implemented source behaviour from limits and real-device release gates.

## Implemented
- Android VPN client foundation (minimum API 26) using the WireGuard userspace backend.
- Up to 20 named WireGuard profiles in an AES-256-GCM Android Keystore-backed vault, with encrypted names/configuration, atomic writes and legacy-profile migration.
- Active network, Wi-Fi/mobile/VPN transport across visible Android networks, Android validated-internet/captive-portal and metered-state reporting; PAWNY's own WireGuard service is reported separately.
- Live default-network callbacks refresh the dashboard after network and VPN transport transitions.
- TCP connection-time samples: min/average/max, mean successive timing delta and failed-sample percentage.
- UDP DNS request/response samples to Cloudflare DNS with response time, timing variation and failed-response percentage. This is an application-level resolver-path estimate, not pure IP packet loss.
- System resolver DNS lookup timing and returned addresses; not a DNS leak test.
- Five-second device-wide RX/TX traffic-rate sample from Android TrafficStats; this is observed traffic during the sample, not a controlled throughput benchmark.
- Per-UID traffic counters for launcher-visible apps where Android exposes them; since-boot counters, not carrier billing totals.
- Evidence-based Auto, Game, Stream, Browse and Data Saver policy recommendations.
- Nexus Smart Browse with keyboard Go/Search actions, shared text-link intake, metered/unvalidated/slow-link cache-first adaptation, JavaScript/DOM storage enabled for modern sites, with local file access disabled, WebView Safe Browsing, best-effort host-based ad/tracker filtering with persistent per-site allowlist and user toggle, persistent image-loading data-saver toggle, user-triggered MHTML archives, and HTTPS downloads delegated to Android Download Manager with progress status and retry for failures.
- Nexus offline vault capped at 50 pages / 50 MiB, oldest-first cleanup, cache usage statistics, empty-archive recovery and saved-page clearing.
- Gaming Mode selected app, session timer, keep-screen-awake while PAWNY is foreground, and optional Priority DND with saved previous filter and restoration attempt.
- VPN Super launch helper where Android package visibility permits, and Android active VPN transport detection.
- Floating Home / Boost / Nexus / Security liquid-glass navigation with selected-state styling, six-piece pawn-reflection hero artwork, animated purple/lavender ambient background with visibility-aware pause, persistent motion toggle, system / light / dark appearance selection, and purple/black adaptive launcher identity. Main dashboard cards, controls and Nexus browser share the same rounded violet-glass design language.
- Nexus browser toolbar with back / forward / home / reload, tab management, overflow menu, bookmarks, history, desktop-site request, clear-browsing-data control, direct public-media download action, queue/retry/cancel, and Android Download Manager integration. On Android 10+, MIME/extension-aware downloads route into public Movies, Pictures, Music or Download collections under a PAWNY X NETWORK subfolder; Android 8/9 use app-specific external storage to avoid unrequested legacy storage permissions.
- Download policy unit tests reject insecure URLs, credentials in URLs, blob streams, segmented playlists and unsupported file types.

- Shared social URLs are accepted by Nexus. Only normal public HTTPS download responses are downloaded; no DRM, login, private stream, blob URL or platform restriction bypass.

## Universal Link Downloader (3.3.1)\n- yt-dlp Android wrapper 0.18.1 with stable-channel updater, one retry for transient failures and post-update version verification.\n- Public media extraction and quality selection are supported only where the current Android runtime and source permit it. WorkManager jobs use per-job output folders, report a preparing state separately from byte-transfer progress, verify non-empty output, and only report success after publishing to Android Downloads.\n- TikTok browser impersonation is not yet supported by this packaged Android runtime: curl-cffi is not bundled as an Android-compatible dependency. A yt-dlp script update does not install it. This remains an explicit compatibility/release gate, not a claimed fix.\n- DRM, private/login-gated, paid, geo-restricted or otherwise access-controlled media are not bypassed.\n\n## Visual update (3.3.1)\n- Liquid-glass surfaces and ambient highlights are brighter; background artwork and animated contours have increased visibility. Purple primary actions use translucent gradients and reduced elevation rather than opaque fills.\n\n## Explicit limits — do not advertise as working
- No signal/radio boost, carrier route control, bandwidth reservation, cross-app traffic shaping, arbitrary background-app killing, or forced Wi-Fi/mobile handover.
- TCP failed samples are not ICMP ping or packet loss.
- UDP DNS response failures are not pure IP packet loss; resolver filtering and port blocking affect results.
- No controlled maximum-throughput speed test. TrafficStats reports observed device-wide bytes during a sample window.
- No private VPN Super Mbps scraping, app-private reconnect controls, or VPN takeover. Android VPN transport state does not identify the owning app or prove a peer handshake.
- No SSH/TLS packet tunnel, tun2socks, UI-managed per-app VPN routing, or global cross-app compression/cache.
- No automatic quality adjustment inside third-party streaming or game apps.
- Host-based WebView ad/tracker filtering is best effort only; WebView request interception does not observe every request or redirect and cannot provide system-wide blocking. Safe Browsing depends on the installed WebView provider.
- MHTML offline archives cannot guarantee full offline behaviour for dynamic or authenticated sites. Download Manager retries are subject to Android/network policy; authenticated downloads may fail if a site requires transient headers or session state.
- No packet-level DNS/IPv4/IPv6 leak verification.

## Known release risks
- Tunnel.State.UP means the local backend interface is up; it is not proof of a successful remote peer handshake or internet routing.
- WireGuard handshake age and peer transfer counters are not yet surfaced.
- Android Keystore key loss/reset may make the encrypted vault unrecoverable; there is no plaintext fallback.
- Split routing, per-app routing, always-on/lockdown, reboot recovery, network handover, and DNS/IPv6 leak behaviour require on-device tests.
- DND restoration may remain pending if Android revokes Notification Policy access.
- Android 11 physical-device acceptance and VPN Super reconnect behaviour have not been certified remotely.

## Release gate
Require green CI, a verified signed release APK, a same-key in-place update test, and installation on target Android 11 hardware. Validate VPN handshake and traffic, profile migration, network handover, process death/reboot, DND restoration, WebView archive recovery, storage limits, permissions, battery use and failure recovery on device.


## 2.8.0 additions
- Network Booster & Optimizer computes a profile from Android's metered/validated state, estimated downstream bandwidth and PAWNY TCP reachability samples.
- When the user applies the plan, Nexus Browser adapts image loading and cache-first behaviour; tracker filtering remains best-effort and browser-scoped.
- Permission Center exposes notification permission (Android 13+), optional SIM/carrier details, DND special access, battery settings and the app permission page. Permissions are requested only when the related feature is used.
- No location permission, all-files access, broad storage permission, accessibility service or device-admin permission is requested.


## 2.8.0 additions
- Local dashboard history retains at most 48 app-private connection snapshots and records no more than once per minute while the dashboard is active.
- Stream Mode provides TCP reachability, UDP DNS response and observed device-traffic diagnostics. It does not inspect third-party playback buffers.
- Nexus prevents duplicate active download URLs and allows cancellation of active Android Download Manager entries.
- System theme backdrop selection is corrected. Data Saver settings intent is guarded for OEM compatibility.

## 2.8.0 VPN and battery notes
- User-triggered HTTPS egress check queries a public-IP endpoint through the current default route and displays the response transiently; it does not persist the address or prove DNS/IPv6 leak protection.
- Manual reconnect is available for PAWNY's own active WireGuard tunnel only. It does not control or reconnect the separate VPN Super app.
- Network history sampling is scheduled while MainActivity is started and stopped in onStop; the ambient animator also pauses when the Activity is not visible.


## 2.9.1 download storage
- Video, image and audio files are routed by MIME type or recognized filename/URL extension into Android public media collections on Android 10+.
- Documents and unknown files are routed to the public Download collection.
- The Android 11 target path uses scoped storage and does not request MANAGE_EXTERNAL_STORAGE or broad READ/WRITE storage permissions.
- Android 8/9 use app-specific external storage because public-folder writes require legacy runtime storage permission; this fallback avoids a surprise permission prompt.
- Unit tests cover MIME-first and extension-based classification, including opaque filenames.


## Corrective audit — 3.3.1
- The supplied `drawable-nodpi/ic_pawny_crowned_pawn.webp` is the source artwork for the launcher foreground, dashboard icon and animated backdrop. Do not replace these with the simplified vector mark.
- Media Hub remains a foreground local-file player. A persistent background playback service, media notification controls, durable playlists/queue restoration, PiP and full-screen video are not implemented or verified.
- WireGuard tunnel interface-up is not remote peer success. Peer handshake age/counters, IPv4/IPv6/DNS leak proof, split/per-app routing acceptance, reboot recovery and network handover remain device-level release gates.
- WebView host filtering is best effort and not a complete popup/clickbait/ad-blocking solution. Safe Browsing depends on the installed WebView provider.
- TikTok browser impersonation is not supported by the packaged runtime without an Android-compatible curl-cffi dependency.
- The current CI verifies compilation, unit tests, APK metadata/signature and checksums. It does not perform physical Android 11 device acceptance, visual comparison, network carrier testing or real social-site extraction.
