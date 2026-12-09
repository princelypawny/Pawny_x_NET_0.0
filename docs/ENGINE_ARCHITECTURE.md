# PAWNY X NETWORK ENGINE — architecture

## SIM/operator compatibility
The app is operator-neutral: it uses Android's active network and subscription APIs rather than hard-coding MTN, Airtel, Glo or 9mobile. Actual access depends on the SIM's data plan, APN, radio coverage, device firmware and carrier policy. Dual-SIM Android devices normally expose one default mobile-data subscription at a time; the app cannot force every SIM/modem to carry traffic concurrently.

## Protocol independence
The VPN core is an Android `VpnService` lifecycle with pluggable protocol adapters. WireGuard is one adapter, not the definition of the product. A genuinely independent adapter needs a real userspace packet engine that consumes the TUN file descriptor and a compatible remote server/protocol. Creating a TUN interface alone is not a working VPN. Candidate adapters (OpenVPN, SSH tunnel, documented HTTP CONNECT/TLS proxy) must be selected against the server/config format before implementation. The app must never report a tunnel as connected just because the VPN permission dialog succeeded.

## Analyzer and optimizer
Network quality must be measured, not guessed from signal bars: connectivity/validation, DNS timing, latency, jitter, packet loss and throughput are separate metrics. Optimization can include network-change recovery, DNS selection, per-app routing, background-data warnings and data accounting. Android and carrier restrictions limit what a normal unrooted app can control.

## Low-data / selected-app access
Per-app VPN allowlists can route selected installed apps through a configured tunnel. Data-saving can later add accounting, shaping and blocklists. HTTPS payloads are encrypted and generally cannot be transparently compressed. Per-app routing does not create a data bundle or bypass carrier billing. An app can remain accessible after bundle expiry only when the operator explicitly zero-rates it or provides another authorized access path. No forged carrier headers, captive-portal abuse or billing bypass is supported.

## Release gates
Do not claim DNS/IPv6 leak protection, speed boost, automatic SIM switching, data shaping or a working non-WireGuard protocol until implemented and tested on real devices and compatible servers.
