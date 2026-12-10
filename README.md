# PAWNY X NETWORK — ENGINE 2.4.0

Android network-intelligence platform for Android 8.0+ (API 26+). VPN is an optional protection layer, not the product's only purpose.

## Development branch
codex/engine-2.3.3-polish

## Build
Requires JDK 17 and Android SDK 35:

    gradle :app:testDebugUnitTest
    gradle :app:assembleDebug

GitHub Actions runs unit tests, assembles a debug APK, and publishes SHA-256 checksums. When release signing secrets are configured, it also assembles and publishes a signed release APK.

## Configure production signing (one-time)
Create and securely retain your own Android release keystore. Do not commit it to this repository and do not share it in chat. Add these four GitHub Actions repository secrets under Settings → Secrets and variables → Actions:

- `PAWNY_RELEASE_KEYSTORE_BASE64`: Base64-encoded keystore file
- `PAWNY_RELEASE_STORE_PASSWORD`: keystore password
- `PAWNY_RELEASE_KEY_ALIAS`: key alias
- `PAWNY_RELEASE_KEY_PASSWORD`: key password

The workflow decodes the keystore only into the temporary GitHub Actions runner, builds the signed release APK, then removes the runner after the job. If the secrets are absent, tests and debug builds still run; signed release assembly is explicitly skipped. Never use a debug key for a public production release. Back up the keystore and passwords securely: losing them can prevent future updates under the same app identity.

## Current features in 2.4.0 development branch
- Liquid-glass midnight / violet dashboard and original glass-chess emblem: one pawn above the board, with queen / rook / bishop / knight possibilities reflected beneath it.
- Network Autopilot policy recommendations based on measured TCP latency, jitter, failed samples and Android metered-state.
- Game / Stream / Data Saver policy guidance; these are honest recommendations, not hidden bandwidth shaping or guaranteed ping improvements.
- Smart Browse WebView with Android's best-effort HTTP cache and user-triggered offline page archives.
- VPN Super launch helper and active VPN transport detection; no private-app Mbps scraping or tunnel takeover.

## Current features
- WireGuard userspace VPN backend (requires a valid profile and reachable compatible server).
- Up to 20 named WireGuard profiles in an AES-256-GCM Android Keystore-backed vault.
- Migration from the previous single encrypted profile file.
- Network transport, VPN transport, validated-internet, captive-portal and metered-state diagnostics.
- Optional SIM/carrier details when the user grants READ_PHONE_STATE.
- TCP reachability samples, DNS resolution timing and visible-app per-UID traffic counters.
- Gaming Mode with selected game, session controls, keep-screen-awake while PAWNY is foreground and optional Priority DND.
- Nigeria-first provider directory. Provider availability and terms are third-party controlled.

## PAWNY self-hosted WireGuard server

A first-party Ubuntu/Debian server bootstrap is available at `server/install-pawny-wg-server.sh`. It creates a WireGuard server keypair, one Android peer, IPv4 forwarding/NAT and a root-only client profile. See [the zero-budget deployment guide](docs/OWN_SERVER_ZERO_BUDGET.md).

The server bootstrap does not create cloud resources or configure cloud firewalls. `server/manage-pawny-wg-peer.sh` supports administrator-side per-device peer enrollment and revocation, with separate keys and profiles for each device. Only deploy resources explicitly marked Always Free eligible; do not enable paid upgrades. No Nigerian cloud region is assumed: Johannesburg is the first region to test for Nigeria-facing latency, with other regions as fallbacks. A foreign region must never be labelled as a Nigerian exit.

The initial server profile routes IPv4 only. IPv6 traffic is not covered by this first bootstrap, so do not claim IPv6 leak protection.

## Nexus UI direction

The Nexus UI uses a midnight / electric-violet / ion-cyan palette and a compact VPN Protection toggle rather than separate oversized connect/disconnect actions. Gaming Mode and its user-authorized DND save/restore logic are preserved; DND behavior must pass real-device regression testing before release.

## Important limitations
SSH/TLS profile validation is not a working SSH/TLS VPN tunnel. No tun2socks, per-app routing UI, bandwidth shaping, live game-server ping, throughput benchmark or packet-level DNS/IP leak test is implemented. WireGuard local interface UP is not proof of a remote handshake. Gaming Mode does not boost signal or guarantee lower latency.

See docs/CAPABILITY_STATUS.md, docs/SECURITY.md and docs/RELEASE_CHECKLIST.md.

The app does not create free mobile data, bypass carrier billing, forge carrier headers or unlock zero-rating. Never import a VPN profile from an untrusted provider.
