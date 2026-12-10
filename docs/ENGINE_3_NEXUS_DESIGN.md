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


## 2.4.0 visual and product direction
- The app is a network-intelligence controller; VPN Protection is one optional capability.
- Replace character / anime-style imagery with a plain chess-glass concept: one pawn above a reflective glass chessboard; its reflection becomes multiple stronger pieces (queen, rook, bishop and knight) to communicate potential.
- Brand line: “A PAWN CAN BE ANYTHING.” Supporting line: “THE BOARD IS YOURS. MAKE EVERY MOVE COUNT.”
- Use liquid-glass cards: deep black / aubergine gradients, restrained violet edge lighting, subtle cyan status accents, rounded translucent surfaces and soft elevation. Keep layouts clean and thumb-friendly; do not turn the dashboard into a dense text menu.
- Nexus Intelligence evaluates measured TCP latency, timing variation and failed sample rate, then recommends policies for automatic, game, stream and data-saver intent.
- Smart Browse uses Android WebView's own best-effort cache and explicit offline archives. This cache is browser-scoped; it does not cache arbitrary HTTPS traffic from other apps.
- VPN Super remains external. Android only permits one active VpnService tunnel at a time; no undocumented control API or private throughput display access is assumed.

## 2.4.0 capability boundaries
- Autopilot recommendations do not yet apply global packet shaping, radio tuning, app killing or carrier-level optimization.
- Game / Stream modes guide user choices; they do not guarantee ping, reserve bandwidth or modify third-party app quality settings.
- WebView cache is limited to Smart Browse and depends on website cache headers. Offline archive is user-triggered and may not preserve every dynamic page.
- Live throughput benchmarking, background network handover automation, and provider API integration remain future work requiring measured implementation and testing.
