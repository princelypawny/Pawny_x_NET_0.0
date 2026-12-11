#!/usr/bin/env bash
set -Eeuo pipefail

# PAWNY X NETWORK — self-hosted WireGuard server bootstrap
# Supported: Ubuntu 22.04/24.04 on a public IPv4 VM.
# Run as root after opening UDP 51820 in the cloud firewall.
# Usage: WG_ENDPOINT=YOUR_PUBLIC_IP_OR_DNS bash install-pawny-wg-server.sh

WG_IF="${WG_IF:-wg0}"
WG_PORT="${WG_PORT:-51820}"
WG_NET="${WG_NET:-10.66.66.0/24}"
SERVER_ADDR="${SERVER_ADDR:-10.66.66.1/24}"
CLIENT_ADDR="${CLIENT_ADDR:-10.66.66.2/32}"
WG_ENDPOINT="${WG_ENDPOINT:-}"
CLIENT_NAME="${CLIENT_NAME:-pawny-android}"
OUT_DIR="${OUT_DIR:-/root/pawny-wireguard}"

if [[ "${EUID}" -ne 0 ]]; then echo "Run as root: sudo -E bash $0"; exit 1; fi
if [[ -z "$WG_ENDPOINT" || ! "$WG_ENDPOINT" =~ ^[A-Za-z0-9.-]+$ ]]; then
  echo "Set WG_ENDPOINT to a public IPv4 address or DNS hostname (IPv6 literals are not supported by this bootstrap)."
  exit 1
fi
if [[ ! "$WG_PORT" =~ ^[0-9]+$ ]] || (( WG_PORT < 1 || WG_PORT > 65535 )); then
  echo "WG_PORT must be an integer from 1 to 65535."
  exit 1
fi
if [[ ! "$WG_IF" =~ ^[A-Za-z0-9_.-]{1,15}$ ]]; then echo "WG_IF must be a valid Linux interface name."; exit 1; fi
if [[ ! "$CLIENT_NAME" =~ ^[A-Za-z0-9_.-]{1,48}$ ]]; then echo "CLIENT_NAME may contain only letters, numbers, dot, underscore and hyphen."; exit 1; fi
if [[ -e "/etc/wireguard/$WG_IF.conf" || -e "$OUT_DIR/server_private.key" || -e "$OUT_DIR/client_private.key" ]]; then
  echo "An existing PAWNY/WireGuard installation was detected. Refusing to overwrite keys or profiles."
  echo "Back up and deliberately remove the existing installation before reinstalling."
  exit 1
fi
if ! command -v apt-get >/dev/null 2>&1; then echo "This bootstrap currently supports Ubuntu/Debian apt systems."; exit 1; fi

export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y wireguard-tools iptables curl

WAN_IF="$(ip -4 route list default | awk 'NR==1 {print $5}')"
if [[ -z "$WAN_IF" ]]; then echo "Could not detect the default-route interface."; exit 1; fi

install -d -m 700 "$OUT_DIR" /etc/wireguard
umask 077

SERVER_PRIVATE="$(wg genkey)"
SERVER_PUBLIC="$(printf '%s' "$SERVER_PRIVATE" | wg pubkey)"
CLIENT_PRIVATE="$(wg genkey)"
CLIENT_PUBLIC="$(printf '%s' "$CLIENT_PRIVATE" | wg pubkey)"
PSK="$(wg genpsk)"

printf '%s\n' "$SERVER_PRIVATE" > "$OUT_DIR/server_private.key"
printf '%s\n' "$SERVER_PUBLIC" > "$OUT_DIR/server_public.key"
printf '%s\n' "$CLIENT_PRIVATE" > "$OUT_DIR/client_private.key"
printf '%s\n' "$CLIENT_PUBLIC" > "$OUT_DIR/client_public.key"
printf '%s\n' "$PSK" > "$OUT_DIR/client_psk.key"
chmod 600 "$OUT_DIR"/*.key

cat > "/etc/wireguard/$WG_IF.conf" <<EOF
[Interface]
Address = $SERVER_ADDR
ListenPort = $WG_PORT
PrivateKey = $SERVER_PRIVATE
SaveConfig = false
PostUp = iptables -C FORWARD -i $WG_IF -o $WAN_IF -s $WG_NET -j ACCEPT || iptables -A FORWARD -i $WG_IF -o $WAN_IF -s $WG_NET -j ACCEPT; iptables -C FORWARD -i $WAN_IF -o $WG_IF -d $WG_NET -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT || iptables -A FORWARD -i $WAN_IF -o $WG_IF -d $WG_NET -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT; iptables -t nat -C POSTROUTING -s $WG_NET -o $WAN_IF -j MASQUERADE || iptables -t nat -A POSTROUTING -s $WG_NET -o $WAN_IF -j MASQUERADE
PostDown = iptables -D FORWARD -i $WG_IF -o $WAN_IF -s $WG_NET -j ACCEPT || true; iptables -D FORWARD -i $WAN_IF -o $WG_IF -d $WG_NET -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT || true; iptables -t nat -D POSTROUTING -s $WG_NET -o $WAN_IF -j MASQUERADE || true

[Peer]
PublicKey = $CLIENT_PUBLIC
PresharedKey = $PSK
AllowedIPs = $CLIENT_ADDR
EOF
chmod 600 "/etc/wireguard/$WG_IF.conf"

cat > /etc/sysctl.d/99-pawny-wireguard.conf <<'EOF'
net.ipv4.ip_forward=1
EOF
sysctl --system >/dev/null

if command -v ufw >/dev/null 2>&1 && ufw status 2>/dev/null | grep -q "Status: active"; then
  ufw allow "$WG_PORT/udp"
fi

cat > "$OUT_DIR/$CLIENT_NAME.conf" <<EOF
[Interface]
PrivateKey = $CLIENT_PRIVATE
Address = $CLIENT_ADDR
DNS = 1.1.1.1
MTU = 1280

[Peer]
PublicKey = $SERVER_PUBLIC
PresharedKey = $PSK
Endpoint = $WG_ENDPOINT:$WG_PORT
AllowedIPs = 0.0.0.0/0
PersistentKeepalive = 25
EOF
chmod 600 "$OUT_DIR/$CLIENT_NAME.conf"

systemctl enable --now "wg-quick@$WG_IF"
sleep 2
if ! wg show "$WG_IF" >/dev/null 2>&1; then
  echo "WireGuard service did not start. Inspect: systemctl status wg-quick@$WG_IF"
  exit 1
fi

echo
echo "PAWNY WIREGUARD SERVER INSTALLED"
echo "Server public key: $SERVER_PUBLIC"
echo "Listen UDP: $WG_PORT"
echo "WAN interface: $WAN_IF"
echo "Client profile: $OUT_DIR/$CLIENT_NAME.conf"
echo
echo "NEXT: Download the client profile securely, import it into PAWNY, then verify"
echo "wg show for a recent handshake and increasing transfer counters."
echo "Never share server_private.key, client_private.key, client_psk.key, or the client .conf."
