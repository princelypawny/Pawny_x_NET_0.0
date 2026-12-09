# Security model and release gates

- Never commit real WireGuard profiles, private keys, credentials, device identifiers or diagnostic exports containing personal data.
- WireGuard profiles and profile names are stored together in an app-private AES-256-GCM vault using a non-exportable Android Keystore key.
- Vault writes use Android AtomicFile. Legacy single-profile data is migrated only after successful decrypt and successful new-vault write.
- Android VpnService consent is mandatory. Users must be able to disconnect.
- Do not report a secure/healthy tunnel solely from local Tunnel.State.UP; a peer handshake and traffic verification are required.
- DNS and IPv4/IPv6 leak protection claims require on-device packet-level tests and are not asserted.
- SIM metadata is optional and guarded by READ_PHONE_STATE. Network status should remain useful without that permission.
- Gaming DND requires explicit Android Notification Policy access; the previous interruption filter is saved before the app changes it.
- Key loss, factory reset or app data clearing may make the vault unrecoverable. This is intentional: do not silently fall back to plaintext.
- Do not ship a production APK until backend lifecycle, network handover, routing, DNS/IPv6, process death, reboot and permission-revocation recovery pass on target hardware.
