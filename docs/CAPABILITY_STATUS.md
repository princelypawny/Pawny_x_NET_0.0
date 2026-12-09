# PAWNY X NETWORK — Capability status

This document distinguishes working code from planned integration.

## Implemented in this branch
- Android app foundation (min SDK 26) and WireGuard userspace adapter using the upstream embeddable WireGuard tunnel library.
- Android Keystore AES-GCM encryption for the imported WireGuard profile.
- Active network / validated-internet / metered status and visible active subscription metadata when Android grants permission.
- TCP reachability sampling with min/average/max connection time, mean absolute timing delta, and failed-sample percentage.
- Per-UID traffic counters for launcher-visible apps where Android exposes counters. These are since-boot counters, not carrier billing records.
- Validation model for SSH and TLS/SNI gateway profile fields.
- Unit tests for custom profile validation and probe result reporting.

## Not implemented yet — do not treat as available
- SSH transport connected to a TUN interface.
- TLS/SNI payload transport, HTTP CONNECT or WebSocket tunnel implementation.
- tun2socks / packet forwarding engine for non-WireGuard profiles.
- Per-app VPN routing controls and actual bandwidth shaping / compression.
- SIM Toolkit (STK) commands. Third-party apps cannot assume privileged access to carrier SIM Toolkit functions.
- Changing the device's default mobile-data SIM. Android generally reserves that control to system/carrier-privileged components.
- Root-only firewall/routing integration.
- Carrier-sponsored or zero-rated access.

## Important limits
A VPN cannot create internet service or make expired data bundles work. Access to selected apps without consuming a normal bundle requires an explicit carrier-sponsored / zero-rated arrangement. SNI and HTTP payload fields are only valid when supported and authorized by the gateway operator; this app does not forge billing headers or bypass carrier charging.

The TCP probe is not an ICMP ping, throughput test, or guarantee that a VPN server is healthy. Android per-UID counters may be unavailable or incomplete and must not be presented as carrier usage.

## Release gate
Do not label this project production-ready or publish a release APK until the GitHub Actions build passes and the app has been installed and tested on a real Android device with a real compatible server profile.
