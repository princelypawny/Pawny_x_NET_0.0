# PAWNY X NETWORK ENGINE

Android network utility and VPN client foundation for Android 8.0+ (API 26+).

## Current branch

Development branch: `codex/engine-2.0-complete`

## Build

Open this project in Android Studio with JDK 17 and Android SDK 35, or run:

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

The CI workflow runs the same checks and publishes a debug APK artifact when successful.

## Current working features

- WireGuard userspace VPN adapter (requires a valid profile and reachable compatible WireGuard server).
- Imported WireGuard profiles encrypted with Android Keystore AES-GCM.
- Network transport, validated-internet and metered-state dashboard.
- Active SIM/carrier metadata when Android permissions and device firmware expose it.
- TCP reachability diagnostics and visible-app per-UID traffic counters.
- SSH/TLS-SNI profile validation model (configuration validation only; no SSH/TLS packet tunnel yet).

See [docs/CAPABILITY_STATUS.md](docs/CAPABILITY_STATUS.md) before using the build. It lists what is not yet implemented.

## Safety and carrier limits

This app does not create free internet, bypass data-plan billing, forge carrier headers, or unlock carrier zero-rating. Selected-app access without a normal data bundle requires an operator-authorized sponsored/zero-rated plan. Root is not required for the normal WireGuard VPN path. SIM Toolkit actions and changing the default data SIM are restricted by Android/carrier privileges.

Do not use an untrusted VPN profile. The gateway operator can observe traffic metadata and any traffic not protected by end-to-end encryption.
