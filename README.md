# PAWNY X NETWORK ENGINE

Android network utility and VPN client foundation for Android 8.0+ (API 26+).

## Development branch

`codex/engine-2.0-complete`

## Build

Requires JDK 17 and Android SDK 35:

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

GitHub Actions runs these checks and uploads a debug APK artifact after a successful build.

## Features currently in code

- WireGuard userspace VPN adapter (requires a valid profile and reachable compatible WireGuard server).
- Imported WireGuard profiles encrypted with Android Keystore AES-GCM.
- Network transport, validated-internet and metered-state dashboard.
- Active SIM/carrier metadata when Android permissions and device firmware expose it.
- TCP reachability diagnostics and visible-app per-UID traffic counters.
- SSH/TLS-SNI gateway profile validation (configuration validation only; no SSH/TLS packet tunnel yet).
- Gaming Mode with game selection, session start/stop, an in-app keep-screen-awake flag, and optional Android Priority Do Not Disturb. The screen flag applies only while PAWNY is foreground.

See [docs/CAPABILITY_STATUS.md](docs/CAPABILITY_STATUS.md) for exact limitations.

## Safety and carrier limits

This app does not create free internet, bypass data-plan billing, forge carrier headers, or unlock carrier zero-rating. Selected-app access without a normal data bundle requires an operator-authorized sponsored/zero-rated plan. Root is not required for the normal WireGuard VPN path. SIM Toolkit actions and changing the default data SIM are restricted by Android/carrier privileges.

Gaming Mode does not promise ping reduction or game performance boosts. It uses only user-authorized Android controls and diagnostics.

Do not use an untrusted VPN profile. The gateway operator can observe traffic metadata and traffic not protected by end-to-end encryption.


## Nigeria-first free provider directory (2.3.2)

The app includes a provider directory for two publicly advertised Nigerian options:
- **GrokSSH Nigeria**: advertises a free, downloadable WireGuard .conf account valid for 7 days. Import the generated file into PAWNY. Accounts are single-device and availability is provider-controlled.
- **VPNmine Lagos**: advertises a free Lagos WireGuard location through its own app. Its public documentation does not establish a standard configuration export path for third-party clients, so PAWNY links to the provider rather than pretending it can import VPNmine credentials.

Provider terms, availability, privacy practices and server status can change. These are independent third-party services, not PAWNY-operated infrastructure. A free VPN does not mean free mobile data; normal carrier data charges may still apply. Never share a WireGuard private key or reuse a one-device profile across devices.
