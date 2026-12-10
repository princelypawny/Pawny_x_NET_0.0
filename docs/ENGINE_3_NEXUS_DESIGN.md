# PAWNY X NETWORK — Nexus Edition design and release requirements

## Product direction

Build a premium, original anime-inspired cyberpunk network command centre. The visual personality should feel bold, self-assured, playful, technically sharp and uncluttered. Use atmospheric original artwork rather than copied anime characters, logos or franchise assets.

### Visual system
- Midnight/near-black surfaces with electric violet and ion-cyan accents.
- Strong readable typography, compact information hierarchy and deliberate spacing.
- Subtle motion for state changes; respect Android reduced-motion/accessibility expectations.
- Original PAWNY insignia and visual motifs; no generic stock VPN-dashboard look.
- Avoid excessive gradients, decorative meters that do not represent real measurements, and fake live data.

### Interaction rules
- VPN control is a compact, clearly labelled ON/OFF toggle. Do not use oversized Connect/Disconnect hero buttons.
- Toggle ON requests Android VPN permission when needed, then starts the selected WireGuard profile.
- Toggle OFF stops the active WireGuard tunnel.
- Reflect actual backend state; never show connected based only on a local interface-UP state.
- Keep profile import, profile management, Nigeria server directory, network diagnostics and Gaming Mode accessible.
- Show latency, traffic, handshake age and server health only when real measurements are available. Otherwise show an honest unavailable/unknown state.
- Keep navigation simple and thumb-friendly on small Android phones.

## Non-regression requirements
- Preserve the existing Gaming Mode / Do Not Disturb implementation and its notification-policy permission flow.
- Preserve DND restoration behavior when Gaming Mode stops, the app resumes, or the session is interrupted.
- Do not alter notification policy access or DND state as part of VPN connect/disconnect.
- Preserve encrypted WireGuard profile storage, import validation and profile selection.
- Do not represent SSH/TLS validation as a functioning packet tunnel.

## Own-server architecture

- Android app: WireGuard userspace client, encrypted per-device profile vault, toggle-driven lifecycle.
- Control plane (future): authenticated device enrollment, per-device key issuance/revocation and server inventory. Do not put server private keys or shared customer credentials in the APK.
- First server: one Ubuntu 22.04/24.04 VM with WireGuard, IPv4 forwarding, NAT and UDP 51820.
- Client: unique key pair and preshared key per device; full-tunnel IPv4 route; persistent keepalive.
- Verification: recent peer handshake, increasing transfer counters, public-IP change, DNS resolution, and real web traffic on Wi-Fi and mobile data.

## Strict-zero-budget deployment boundary

The initial self-hosted deployment candidate is an explicitly Always Free eligible cloud VM only. Availability, public IPv4 eligibility and provider terms must be checked before creation. Never enable paid resources or Pay-As-You-Go upgrades. A free cloud VM outside Nigeria is not a Nigerian VPN endpoint and must be labelled with its actual region. Do not promise permanent uptime or capacity.

A genuinely Nigeria-hosted endpoint requires a free local host with a publicly reachable IP and inbound UDP access, or a sponsor/partner. If no such resource is available at zero cost, keep Nigeria marked as unavailable rather than inventing a location or silently charging the user.

## Release gates

1. Android unit tests and debug APK build pass.
2. DND regression tests pass and manual DND restore is verified on the target Infinix / Android 11 device.
3. VPN toggle starts/stops the selected profile without duplicate services.
4. A provisioned server reports a recent handshake and increasing transfer counters.
5. Device public IP and DNS checks confirm the intended tunnel behavior.
6. Wi-Fi/mobile-data reconnect tests pass.
7. No production release claim until real-device tunnel verification is complete.
