# PAWNY X NETWORK — own-server, zero-budget deployment plan

## What "own server" means

PAWNY runs its own WireGuard endpoint on a Linux VM. The Android app remains a WireGuard client; it does not create a public server by itself. Server keys are generated on the VM, and each phone receives a unique client profile. Never commit private keys or generated .conf files.

## Strictly-free hosting reality

The first candidate is Oracle Cloud Infrastructure Always Free compute. Oracle currently documents Always Free AMD micro instances and Ampere A1 capacity, plus up to 10 TB/month outbound transfer. Instances must be Always Free-eligible and in the tenancy's home region. Oracle warns that capacity can be unavailable and idle instances may be reclaimed. Public IPv4, a public subnet, internet gateway, route table and security rules are required for an internet-reachable VPN endpoint.

Official references:
- https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm
- https://docs.oracle.com/en-us/iaas/Content/Network/Tasks/managingpublicIPs.htm
- https://docs.oracle.com/en/learn/cloud_free_tier/

Oracle's current public-region list includes Johannesburg (South Africa), but not Nigeria. For a Nigeria-first test, check whether Johannesburg can be selected as the tenancy home region and whether Always Free capacity is available there; then measure latency from the user's MTN/Airtel/Glo/9mobile connection. If Johannesburg is unavailable for the account or lacks free capacity, compare Mumbai and Singapore. Do not assume the geographically closest region has the lowest carrier-specific latency, and never label any of these foreign endpoints as Nigerian. A genuinely Lagos-hosted server requires a free local host with a public/reachable IP and inbound UDP, or a sponsor/partner; CGNAT or carrier filtering can prevent home hosting.

Oracle signup may require a payment card for identity verification. Do not upgrade to Pay As You Go, enable paid resources, or accept paid shapes. If the console cannot clearly guarantee Always Free eligibility, stop before creating the resource.

## Provisioning checklist (human action required)

1. Create/sign in to an OCI Free Tier account: https://www.oracle.com/cloud/free/
2. Select the home region carefully. No Nigerian OCI region is currently offered. Check Johannesburg first for a Nigeria-first latency trial, then Mumbai or Singapore if unavailable. The selected home region cannot be changed later without creating a new tenancy.
3. Create an Ubuntu 22.04/24.04 VM using a shape explicitly marked **Always Free eligible**. Start small (1 OCPU / 6 GB A1 if available, or the free AMD micro).
4. Assign a public IPv4 address in a public subnet. Confirm internet gateway and route table.
5. In the cloud security list/NSG, allow inbound UDP 51820 from 0.0.0.0/0. Keep SSH restricted to your own IP. Do not expose admin ports.
6. SSH into the VM and copy `server/install-pawny-wg-server.sh` to it.
7. Run the installer with the VM's public IPv4 or DNS name:
   `sudo WG_ENDPOINT=YOUR_PUBLIC_IP bash install-pawny-wg-server.sh`
8. Download `/root/pawny-wireguard/pawny-android.conf` securely to the phone. Do not paste its contents into chat, GitHub issues, or screenshots.
9. In PAWNY: Import WireGuard profile → choose the imported profile → connect.
10. On the VM, run `sudo wg show`. Confirm a recent latest-handshake value and transfer counters that increase when the phone loads a webpage.
11. On the phone, verify public IP changed, DNS works, and normal web traffic works. Test both mobile data and Wi-Fi. If the handshake is absent, inspect UDP ingress, public IP, endpoint, time sync and carrier UDP handling.

## Device enrollment and revocation

The bootstrap creates the first peer, `pawny-android`. After the server is running, copy `server/manage-pawny-wg-peer.sh` to the VM and run it as root.

Add another device with a unique unused address:
`sudo WG_ENDPOINT=YOUR_PUBLIC_IP bash manage-pawny-wg-peer.sh add DEVICE_NAME 10.66.66.3/32`

The generated profile is stored under `/root/pawny-wireguard/peers/DEVICE_NAME/DEVICE_NAME.conf`. Transfer it securely and import it on that device. Assign each additional device a different address from `10.66.66.3/32` through `10.66.66.254/32`.

Revoke a lost or retired device immediately:
`sudo bash manage-pawny-wg-peer.sh revoke DEVICE_NAME`

The first profile can be revoked with:
`sudo bash manage-pawny-wg-peer.sh revoke pawny-android`

This is a server-side administrator utility, not a public customer self-service control plane. Keep SSH private and protect the root-only peer key directory.

## What the bootstrap does

- Installs WireGuard tools on Ubuntu/Debian.
- Generates a server key, one Android client key and a preshared key locally.
- Enables IPv4 forwarding and NAT for the WireGuard subnet.
- Opens UDP 51820 in UFW only if UFW is already active.
- Creates an IPv4 full-tunnel client config and starts wg-quick. IPv6 is not routed by this initial bootstrap; IPv6-capable networks may still use the device's native IPv6 path. Do not describe this initial profile as IPv6 leak-protected.
- Stores all keys and the client config under root-only permissions in /root/pawny-wireguard.

The cloud firewall must still be configured in the cloud console. The script intentionally does not create cloud resources, change billing plans, or expose SSH.

## Important constraints

- A successful app build or local WireGuard interface-UP state is not proof of a remote connection. A recent handshake plus increasing peer transfer counters is required.
- This initial bootstrap provisions one client only. Before public release, implement per-device key issuance/revocation, client isolation, server monitoring, backups, rate/abuse controls and a secure profile delivery flow.
- Do not reuse one client profile across customers. If a profile leaks, revoke that peer and issue a new one.
- No free tier promises permanent uptime or a Nigerian exit IP. Free compute can be reclaimed or capacity-constrained.
- The installer refuses to overwrite an existing WireGuard config or private keys. Back up and deliberately remove an existing installation before a fresh bootstrap.
- Never enable paid resources. Set cloud budget alerts if available, but alerts are not a hard spending cap.
