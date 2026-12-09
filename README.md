# PAWNY X NETWORK ENGINE

Android network utility and WireGuard VPN client foundation for Android 8.0+ (API 26+).

## Development branch
codex/engine-2.3.3-polish

## Build
Requires JDK 17 and Android SDK 35:

    gradle :app:testDebugUnitTest
    gradle :app:assembleDebug

GitHub Actions runs unit tests and assembles a debug APK artifact. A debug APK is not a signed production release.

## Current features
- WireGuard userspace VPN backend (requires a valid profile and reachable compatible server).
- Up to 20 named WireGuard profiles in an AES-256-GCM Android Keystore-backed vault.
- Migration from the previous single encrypted profile file.
- Network transport, VPN transport, validated-internet, captive-portal and metered-state diagnostics.
- Optional SIM/carrier details when the user grants READ_PHONE_STATE.
- TCP reachability samples, DNS resolution timing and visible-app per-UID traffic counters.
- Gaming Mode with selected game, session controls, keep-screen-awake while PAWNY is foreground and optional Priority DND.
- Nigeria-first provider directory. Provider availability and terms are third-party controlled.

## Important limitations
SSH/TLS profile validation is not a working SSH/TLS VPN tunnel. No tun2socks, per-app routing UI, bandwidth shaping, live game-server ping, throughput benchmark or packet-level DNS/IP leak test is implemented. WireGuard local interface UP is not proof of a remote handshake. Gaming Mode does not boost signal or guarantee lower latency.

See docs/CAPABILITY_STATUS.md, docs/SECURITY.md and docs/RELEASE_CHECKLIST.md.

The app does not create free mobile data, bypass carrier billing, forge carrier headers or unlock zero-rating. Never import a VPN profile from an untrusted provider.
