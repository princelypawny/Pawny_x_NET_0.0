# Security model and release gates

- Never commit real WireGuard profiles, private keys, credentials, or device identifiers.
- Production profile storage must be app-private and Android Keystore encrypted; exclude profile material from backups and logs.
- Android VpnService consent is mandatory; users must be able to disconnect at any time.
- A service process is not proof of a working tunnel. Verify handshake and transfer counters before reporting connected.
- DNS and IPv4/IPv6 leak claims require on-device packet-level tests and are not asserted by this bootstrap.
- Do not ship a production APK until backend lifecycle, always-on/lockdown, reboot, network handover, split routing, DNS, IPv6 and recovery pass on target hardware.
