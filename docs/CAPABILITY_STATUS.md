# PAWNY X NETWORK — Capability status

This document separates implemented app code from protocol and device integration still required.

## Implemented in the development branch
- Android app foundation (min SDK 26) and WireGuard userspace adapter.
- Imported WireGuard profiles encrypted with Android Keystore AES-GCM.
- Active network / validated-internet / metered-state and visible SIM metadata where Android grants permission.
- TCP reachability sampling with min/average/max connection time, timing variation and failed-sample percentage.\n- System-resolver DNS lookup timing and returned address display (diagnostic only; not a DNS leak test).
- Per-UID traffic counters for launcher-visible apps where Android exposes them. Counters are since-boot and are not carrier billing totals.
- SSH and TLS/SNI gateway profile validation model.
- Gaming Mode: selected launcher app/game, session start/stop, keep-screen-awake flag while PAWNY's own activity is foreground, optional Android Priority Do Not Disturb when the user grants Notification Policy access, and a TCP reachability check.
- Unit tests for profile validation, probe formatting and gaming session duration formatting.

## Not implemented — not to be advertised as working
- SSH transport connected to a TUN interface.
- TLS/SNI payload transport, HTTP CONNECT or WebSocket tunnel implementation.
- tun2socks / packet forwarding engine for non-WireGuard profiles.
- Per-app VPN routing and enforceable background-app bandwidth shaping.
- Live game-server latency/packet-loss monitoring (the current test is TCP reachability to a fixed diagnostic endpoint).\n- DNS leak detection or independent resolver-path verification (the DNS lookup uses Android's configured resolver).
- Android/OEM game performance APIs, CPU/GPU boosting or radio/bandwidth reservation.
- SIM Toolkit (STK) actions; third-party apps cannot assume privileged access.
- Changing the device's default mobile-data SIM; Android reserves this to system/carrier-privileged components.
- Root-only firewall/routing integration.
- Carrier-sponsored or zero-rated access.

## Gaming Mode limits
Gaming Mode does not overclock the phone, boost cellular signal, guarantee lower ping, reserve network bandwidth, or kill background apps. It only applies the Android controls documented above. Do Not Disturb is optional and is restored to the prior interruption filter where Android permits it. If Android revokes access before restoration, the app retains a pending restore state and asks the user to grant access and press Stop again. The screen-awake flag applies only while PAWNY's own activity is foreground; it does not force another app's game window to stay awake. The user can stop the mode at any time.

## Important carrier limits
A VPN cannot create internet service or make expired data bundles work. Access to selected apps without a normal bundle requires an explicit carrier-sponsored / zero-rated arrangement. SNI and HTTP payload fields are only valid when supported and authorized by the gateway operator; this app does not forge billing headers or bypass carrier charging.

The TCP probe is not an ICMP ping, throughput test, or guarantee that a VPN server is healthy. Android per-UID counters may be unavailable or incomplete and must not be presented as carrier usage.

## Release gate
Do not label this project production-ready or publish a release APK until CI passes and the app has been installed and tested on a real Android device with a real compatible server profile. Verify Gaming Mode behaviour on Android 11 and the target Infinix firmware, including DND restoration after app process death/reboot.
