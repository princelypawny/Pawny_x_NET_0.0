# Release checklist

## Automated
- [ ] CI green: unit tests and debug APK assembly
- [ ] Configure the four PAWNY_RELEASE_* GitHub Actions secrets using a user-owned release keystore
- [ ] CI signed release APK assembly succeeds
- [ ] SHA-256 checksum generated and verified for each APK
- [ ] No credentials, private profiles or keystore material in source/artifacts

## On-device — target Android 11 / Infinix
- [ ] Install/upgrade path and existing single-profile migration
- [ ] Create, select, overwrite, delete and re-open multiple encrypted profiles
- [ ] Keystore loss/corrupt vault produces a clear recoverable error without plaintext fallback
- [ ] WireGuard connect/disconnect, peer handshake and bidirectional traffic verified
- [ ] Full IPv4 and IPv6 routes, DNS and leak checks
- [ ] Wi-Fi/mobile handover, dual-SIM behaviour and captive portal reporting
- [ ] Reboot, force-stop, crash and permission-revocation recovery
- [ ] Gaming Mode start/stop and DND restoration after process death/reboot
- [ ] Game-specific latency measured against the actual game endpoint
- [ ] Accessibility, screen sizes and status text readability

## Explicitly out of scope until implemented
- [ ] SSH/TLS packet tunnel and tun2socks
- [ ] Per-app VPN routing and enforceable bandwidth shaping
- [ ] Throughput benchmark and packet-level leak diagnostics
