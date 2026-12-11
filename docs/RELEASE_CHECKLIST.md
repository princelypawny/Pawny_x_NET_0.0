# PAWNY X NETWORK 3.3.1 release checklist

## Corrective icon regression
- [ ] Install launcher icon on Android 11 and confirm the original crowned pawn / fallen king artwork is visible and not clipped by adaptive-icon masking.
- [ ] Confirm dashboard mark and full-screen animated backdrop use the same supplied artwork; verify the animation remains battery-aware and respects motion-off.

## Automated CI
- [ ] Unit tests pass.
- [ ] Debug APK assembles and verifies.
- [ ] Signed release APK assembles using the existing user-owned keystore.
- [ ] Both APKs report application ID `com.pawny.network`, version code `221`, version name `3.3.1`.
- [ ] Release signature verifies and certificate SHA-256 fingerprint is recorded.
- [ ] SHA-256 checksums are generated and published for both APKs.
- [ ] No credentials, private VPN profiles or keystore material appear in source or artifacts.

## 3.3.1 downloader and visual acceptance
- [ ] yt-dlp stable update succeeds on a normal network; installed version is re-read and displayed after update.
- [ ] Simulated/transient updater failure leaves the existing extractor usable and reports failure without claiming an update.
- [ ] TikTok links that require curl-cffi are identified as an Android runtime limitation, not reported as a successful extraction.
- [ ] Change the input URL while analysis is running; stale analysis must never enable Download for the new URL.
- [ ] Analysis failure never leaves a stale Download action enabled.
- [ ] WorkManager shows PREPARING before byte-transfer progress; 0% is not labelled as an active download.
- [ ] A metadata-only/empty-output job fails; it cannot report Download complete.
- [ ] A job cannot mistake a previous job's file for its own output.
- [ ] Failed MediaStore publication reports failure and preserves the private recovery copy.
- [ ] Test the brighter liquid-glass surfaces, more visible ambient artwork, transparent purple buttons, and light/dark/system themes on target Android 11 hardware.
- [ ] Verify text contrast, button disabled states, animations, scrolling and battery use after the brighter visual treatment.

## Update compatibility
- [ ] Install the signed release APK over the currently installed PAWNY X NETWORK release without uninstalling.
- [ ] Confirm Android accepts the update and retains app data/settings.
- [ ] Confirm encrypted WireGuard profiles remain readable after the update.
- [ ] If Android reports UPDATE_INCOMPATIBLE, compare installed and new signing-certificate fingerprints; do not uninstall or clear data until the cause is understood.
- [ ] Use `app-release.apk` for production updates; debug APK is debug-signed.

## On-device — target Android 11 / Infinix
- [ ] First install and in-place update path.
- [ ] System / light / dark themes, purple/black liquid-glass dashboard and Nexus browser, floating selected-state navigation, six-piece pawn-reflection hero, adaptive launcher icon, motion pause, text contrast and small-screen layout.
- [ ] Create, select, overwrite, delete and re-open multiple encrypted WireGuard profiles.
- [ ] Keystore loss/corrupt vault gives a clear error without plaintext fallback.
- [ ] WireGuard connect/disconnect, peer handshake and bidirectional traffic.
- [ ] Wi-Fi/mobile handover, dual-SIM behaviour and captive portal reporting.
- [ ] External VPN Super connect/disconnect/reconnect detection; confirm visible VPN transports are detected without falsely inferring app ownership.
- [ ] Nexus back / forward / home / refresh, address search, multi-tab management and Android system back behaviour.
- [ ] Nexus overflow menu, bookmarks, history, desktop-site request, page progress and clear-browsing-data controls.
- [ ] Shared social links open in Nexus; direct public HTTPS media download works where exposed, and restricted/blob/segmented streams are rejected.
- [ ] WebView Safe Browsing threat interstitial, HTTPS pages, SSL error cancellation and blocked-domain filter.
- [ ] Ad/tracker allowlist, disable toggle, false-positive review on banking/payment/login websites.
- [ ] Confirm social platforms that do not expose public download responses are not falsely reported as downloadable.
- [ ] Gaming Mode start/stop, session diagnostics and DND restoration after process death/reboot.
- [ ] TCP and UDP DNS response diagnostics compared with a known stable connection.
- [ ] Five-second traffic counters and per-app UID counter availability.
- [ ] Nexus save/open/clear, 50-page / 50 MiB limits, oldest-first cleanup and recovery.
- [ ] HTTPS download queue, background progress, failed-download retry, file-open action and device Downloads folder visibility (Android 10+).
- [ ] Android 11 permissions, battery use, background lifecycle and reconnect behaviour.
- [ ] Accessibility, screen sizes and status text readability.

## Known platform limitations
- No cross-app bandwidth shaping, forced network switching, radio boost or carrier data bypass.
- TCP/UDP DNS response failures are diagnostics, not pure packet loss.
- TrafficStats sample is observed traffic, not maximum throughput.
- VPN transport detection does not prove handshake or DNS/IP leak protection.


## 2.9.0 permission and optimizer acceptance
- [ ] Notification runtime prompt appears on Android 13+ and the app Settings shortcut works after denial.
- [ ] Optional READ_PHONE_STATE prompt appears only when SIM/carrier details are requested.
- [ ] DND special access opens Android's Notification Policy screen; no silent DND change.
- [ ] Battery settings shortcut opens the system battery-optimization page; no automatic exemption request.
- [ ] Network Booster selects data-saver/cache-first on metered or unvalidated networks and balanced mode on healthy unmetered links.
- [ ] Applying the optimizer changes Nexus Browser only; verify image loading and cache mode on Wi-Fi and mobile data.
- [ ] Denied permissions do not crash the app or block unrelated features.


## 2.9.0 acceptance
- [ ] Network history remains app-private, retains no more than 48 snapshots and records no more than once per minute.
- [ ] History remains readable after process restart and with SIM permission denied.
- [ ] Stream Mode clearly labels TCP, DNS and TrafficStats measurements and does not claim player-buffer QoE.
- [ ] Duplicate active HTTPS URLs are not enqueued twice.
- [ ] Active Download Manager items can be cancelled; failed items can still be retried.
- [ ] Data Saver shortcut falls back gracefully on OEM Settings implementations.

- [ ] HTTPS egress check displays the current route's public IP transiently and never stores it.
- [ ] Manual reconnect is available only for PAWNY's own active WireGuard tunnel and reports failures clearly.
- [ ] History scheduler runs only while MainActivity is started and is removed in onStop/onDestroy.


## 2.9.1 media storage acceptance
- [ ] On Android 11, download a video and confirm it appears in Files and the Movies/PAWNY X NETWORK collection.
- [ ] Download an image and confirm it appears in Gallery/Photos and Pictures/PAWNY X NETWORK.
- [ ] Download audio and confirm it appears in Music/PAWNY X NETWORK.
- [ ] Download a PDF and confirm it appears in Download/PAWNY X NETWORK.
- [ ] Confirm the app requests no all-files or broad storage permission.
- [ ] Confirm Android 8/9 fallback remains app-specific and does not crash when legacy storage permission is absent.


## Additional acceptance gates before calling the app complete
- [ ] Media Hub background audio, notification controls, queue persistence, full-screen video and PiP are implemented or clearly excluded from the release scope.
- [ ] WireGuard peer handshake age and transfer counters are displayed only when sourced from the backend; verify actual bidirectional traffic.
- [ ] Test IPv4/IPv6 routing and DNS behaviour with independent leak-test endpoints; do not label a simple egress IP lookup as a leak test.
- [ ] Test Android 11 install/update, storage publication, notifications, battery restrictions, process death and reboot on the target Infinix.
- [ ] Test popup, redirect, clickbait and tracker filtering across real sites; verify banking/login sites remain usable and document the WebView limitations.
- [ ] Test TikTok, Facebook and Instagram links individually; report unsupported extractor/runtime cases without false success.
