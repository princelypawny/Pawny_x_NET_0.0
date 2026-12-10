# PAWNY X NETWORK — Capability status

This document distinguishes implemented code from capabilities still requiring protocol engineering or real-device validation.

## Implemented in ENGINE 2.3.3 development branch
- Android VPN client foundation (minimum API 26) using the WireGuard userspace backend.
- Named WireGuard profile vault: up to 20 profiles, encrypted configuration and names, select/delete, and migration of the previous single-profile file.
- AES-256-GCM encryption with a non-exportable Android Keystore key and atomic file writes.
- Active network, Wi-Fi/mobile/VPN transport classification, Android validated-internet/captive-portal status and metered-state reporting.
- Optional SIM/carrier metadata only when the user grants READ_PHONE_STATE.
- TCP connection-time samples with min/average/max, mean successive timing delta and failed-sample percentage.
- System resolver DNS lookup timing and returned addresses. This is not a DNS leak test.
- Per-UID traffic counters for launcher-visible apps where Android exposes them. Values are since-boot counters, not carrier billing totals.
- SSH and TLS/SNI gateway profile validation models only.
- Gaming Mode: selected launcher app, start/stop, in-app keep-screen-awake while PAWNY is foreground, optional Android Priority DND with saved prior filter and restoration attempt.

## Not implemented — do not advertise as working
- SSH transport connected to a TUN interface.
- TLS/SNI, HTTP CONNECT or WebSocket packet tunnel.
- tun2socks or a packet-forwarding engine for non-WireGuard profiles.
- UI-managed per-app VPN allow/deny routing.
- Background-app bandwidth shaping, firewall rules or carrier data control.
- Live game-server ping/packet-loss monitoring. The gaming check is TCP reachability to a diagnostic endpoint.
- Throughput benchmark, DNS leak detection, independent resolver-path verification or packet-level IPv4/IPv6 leak testing.
- Android/OEM CPU/GPU boost, radio boost, bandwidth reservation or automatic app killing.
- SIM Toolkit actions or changing the default mobile-data SIM; these require privileged/system/carrier support.
- Carrier-sponsored/zero-rated access.

## Known release risks
- Tunnel.State.UP means the local backend interface is up; it is not proof of a successful remote peer handshake or internet routing.
- WireGuard handshake age and peer transfer counters are not yet surfaced in the UI.
- Android Keystore key loss/reset can make the encrypted vault unrecoverable. There is no cloud backup or plaintext recovery path by design.
- Split routing, per-app routing, always-on/lockdown, reboot recovery, network handover and DNS/IPv6 leak behaviour require on-device tests.
- Gaming keep-screen-awake applies only while PAWNY's activity is foreground. DND restoration can remain pending if Android revokes policy access.

## Gaming and carrier limits
Gaming Mode does not overclock the phone, boost cellular signal, guarantee lower ping, reserve bandwidth or kill background apps. It applies only documented Android controls. DND is optional and restores the previous interruption filter where Android permits it.
A VPN cannot create internet service or make expired bundles work. A selected app can work without a normal bundle only through an operator-authorized sponsored/zero-rated plan. The app does not forge billing headers or bypass carrier charging.

## Release gate
Do not label the app production-ready until CI passes and the APK is installed on target Android 11 hardware with a real compatible WireGuard server. Validate handshake/traffic, profile migration, network handover, reboot/process death, DND restoration, routing, DNS, IPv4/IPv6 and failure recovery on device.


## Added in 2.4.0 development branch
- Evidence-based NetworkIntelligence policy engine: maps measured TCP latency, mean timing delta, failed sample percentage and Android metered state to explicit Auto, Game, Stream, Browse and Data Saver recommendations.
- Smart Browse activity: isolated WebView with JavaScript and DOM storage disabled by default, WebView-managed repeat-visit cache, user-triggered MHTML offline archives, saved-page list and clear action.
- New unit tests cover metered Auto policy, weak-link classification, honest Game-mode limits and Stream-mode recommendations.
- Original chess-glass identity: pawn above the board and four distinct higher-piece silhouettes below the glass.

## Still not implemented
- Global traffic interception, transparent cross-app compression/cache, packet-level shaping, radio/signal boosting, or carrier data bypass.
- Direct integration with VPN Super's private throughput readout or controls; only Android VPN transport detection and best-effort app launching are available.
- Automatic changes to streaming quality in third-party apps, game-server-specific latency, and background auto-reconnect policy selection.
- Production validation of Smart Browse offline archives and real-device network-policy behavior.
