# Nigeria-first provider research — 9 December 2026

## Decision

PAWNY's zero-budget Nigeria-first test path is **GrokSSH Nigeria WireGuard**, because its public Nigeria page advertises a downloadable WireGuard .conf, a seven-day account, and free renewal. Its server list currently shows ng-wg.grokssh.com as online. These are provider claims and a point-in-time status listing, not an uptime or privacy guarantee.

- Nigeria server page: https://grokssh.com/wireguard/nigeria/
- Account/config generator: https://grokssh.com/create/wireguard/nigeria/ng-wg-1/
- Provider says one account per device, 7-day expiry, and slots reset twice daily (GMT+7).
- Import the complete generated .conf into PAWNY. Never share the private key. Test handshake, assigned route, DNS, IP location, and real traffic on the user's own carrier connection.

## Availability re-check — 10 December 2026

The public GrokSSH Nigeria WireGuard page showed the server as online but displayed **0 / 100 account slots** when checked. Treat this as a live availability constraint: users may be unable to create a profile until slots reset or become available. The provider page is the authority for current slots; PAWNY does not claim to reserve or verify an account.

## Alternative: VPNmine Lagos

VPNmine's Nigeria location page advertises a free Lagos WireGuard location and its own Android app. The public docs reviewed describe connecting through VPNmine's app but do not establish that a standard WireGuard .conf can be exported for third-party clients. PAWNY therefore links to VPNmine as a provider-native option and does not claim its profile can be imported.

- https://vpnmine.com/locations/nigeria
- https://vpnmine.com/about

## Not eligible

- LunoVPN: Lagos WireGuard config is available during a 7-day trial, then a subscription is required.
- Hostnali: Nigeria WireGuard VPS plans are paid (listed from ₦18,500/month).

## Security / product boundaries

- Third-party VPN operators can observe connection metadata and traffic not protected by end-to-end encryption. Evaluate privacy policy, ownership, logging, and terms before use.
- Free VPN access does not provide free mobile data and does not remove carrier billing.
- A provider endpoint can go offline, fill its account slots, change its terms, or change its config format. The app must not hard-code credentials or represent provider status as verified in real time.
- PAWNY's WireGuard UP state alone is not proof of a successful peer handshake or working internet route. Validate handshake and traffic on-device.
- SSH/TLS and other tunnel types remain unimplemented as packet-forwarding transports; this provider integration only uses native WireGuard .conf import.
