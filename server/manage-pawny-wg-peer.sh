#!/usr/bin/env bash
set -Eeuo pipefail

# PAWNY X NETWORK — add/revoke individual WireGuard device peers.
# Run on the provisioned Ubuntu/Debian VPN server as root.
# Add:    sudo WG_ENDPOINT=PUBLIC_IP bash manage-pawny-wg-peer.sh add PHONE_2 10.66.66.3/32
# Revoke: sudo bash manage-pawny-wg-peer.sh revoke PHONE_2

WG_IF="${WG_IF:-wg0}"
WG_PORT="${WG_PORT:-51820}"
WG_ENDPOINT="${WG_ENDPOINT:-}"
OUT_DIR="${OUT_DIR:-/root/pawny-wireguard}"
CONFIG="/etc/wireguard/${WG_IF}.conf"
ACTION="${1:-}"
CLIENT_NAME="${2:-}"

fail() { echo "ERROR: $*" >&2; exit 1; }
[[ "${EUID}" -eq 0 ]] || fail "Run as root."
command -v wg >/dev/null 2>&1 || fail "WireGuard tools are not installed."
[[ -f "$CONFIG" ]] || fail "Missing $CONFIG. Install the PAWNY server first."
[[ "$CLIENT_NAME" =~ ^[A-Za-z0-9_.-]{1,48}$ ]] || fail "Client name must use letters, numbers, dot, underscore or hyphen."
[[ "$CLIENT_NAME" != "." && "$CLIENT_NAME" != ".." ]] || fail "Invalid client name."
install -d -m 700 "$OUT_DIR/peers"
umask 077

case "$ACTION" in
  add)
    CLIENT_ADDR="${3:-}"
    [[ -n "$WG_ENDPOINT" && "$WG_ENDPOINT" =~ ^[A-Za-z0-9.-]+$ ]] || fail "Set WG_ENDPOINT to the server's public IPv4 or DNS hostname."
    [[ "$CLIENT_ADDR" =~ ^10\.66\.66\.(2|[3-9]|[1-9][0-9]|1[0-9]{2}|2[0-4][0-9]|25[0-4])/32$ ]] || fail "Use an unused address in 10.66.66.2/32 through 10.66.66.254/32."
    [[ "$CLIENT_NAME" != "pawny-android" ]] || fail "pawny-android is reserved for the first profile."
    PEER_DIR="$OUT_DIR/peers/$CLIENT_NAME"
    [[ ! -e "$PEER_DIR" ]] || fail "That client name already exists. Revoke it first if this is intentional."
    if grep -Fq "AllowedIPs = $CLIENT_ADDR" "$CONFIG"; then fail "That client address is already assigned."; fi

    install -d -m 700 "$PEER_DIR"
    CLIENT_PRIVATE="$(wg genkey)"
    CLIENT_PUBLIC="$(printf '%s' "$CLIENT_PRIVATE" | wg pubkey)"
    PSK="$(wg genpsk)"
    SERVER_PUBLIC="$(wg show "$WG_IF" public-key)"
    printf '%s\n' "$CLIENT_PRIVATE" > "$PEER_DIR/private.key"
    printf '%s\n' "$CLIENT_PUBLIC" > "$PEER_DIR/public.key"
    printf '%s\n' "$PSK" > "$PEER_DIR/preshared.key"
    chmod 600 "$PEER_DIR"/*.key

    cat >> "$CONFIG" <<EOF

[Peer]
# PAWNY device: $CLIENT_NAME
PublicKey = $CLIENT_PUBLIC
PresharedKey = $PSK
AllowedIPs = $CLIENT_ADDR
EOF
    if ! wg set "$WG_IF" peer "$CLIENT_PUBLIC" preshared-key "$PEER_DIR/preshared.key" allowed-ips "$CLIENT_ADDR"; then
      tmp="$(mktemp)"
      awk -v key="$CLIENT_PUBLIC" 'BEGIN { RS=""; ORS="\n\n" } !(index($0, "[Peer]") == 1 && index($0, "PublicKey = " key) > 0) { print }' "$CONFIG" > "$tmp"
      cat "$tmp" > "$CONFIG"
      rm -f "$tmp"
      rm -rf "$PEER_DIR"
      fail "Could not add peer to the running WireGuard interface."
    fi

    cat > "$PEER_DIR/$CLIENT_NAME.conf" <<EOF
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
    chmod 600 "$PEER_DIR/$CLIENT_NAME.conf"
    echo "PAWNY DEVICE PEER CREATED"
    echo "Name: $CLIENT_NAME"
    echo "Address: $CLIENT_ADDR"
    echo "Profile: $PEER_DIR/$CLIENT_NAME.conf"
    echo "Transfer the profile securely. Never commit or message it."
    ;;
  revoke)
    if [[ "$CLIENT_NAME" == "pawny-android" ]]; then
      PUBLIC_FILE="$OUT_DIR/client_public.key"
      PEER_DIR="$OUT_DIR"
      PROFILE="$OUT_DIR/pawny-android.conf"
    else
      PEER_DIR="$OUT_DIR/peers/$CLIENT_NAME"
      PUBLIC_FILE="$PEER_DIR/public.key"
      PROFILE="$PEER_DIR/$CLIENT_NAME.conf"
    fi
    [[ -s "$PUBLIC_FILE" ]] || fail "No public-key record found for $CLIENT_NAME."
    CLIENT_PUBLIC="$(cat "$PUBLIC_FILE")"
    wg set "$WG_IF" peer "$CLIENT_PUBLIC" remove
    tmp="$(mktemp)"
    awk -v key="$CLIENT_PUBLIC" 'BEGIN { RS=""; ORS="\n\n" } !(index($0, "[Peer]") == 1 && index($0, "PublicKey = " key) > 0) { print }' "$CONFIG" > "$tmp"
    cat "$tmp" > "$CONFIG"
    chmod 600 "$CONFIG"
    rm -f "$tmp" "$PROFILE"
    if [[ "$CLIENT_NAME" == "pawny-android" ]]; then
      rm -f "$OUT_DIR/client_private.key" "$OUT_DIR/client_public.key" "$OUT_DIR/client_psk.key"
    else
      rm -rf "$PEER_DIR"
    fi
    echo "REVOKED: $CLIENT_NAME"
    echo "The peer was removed from the running interface and persistent config."
    ;;
  *)
    echo "Usage:"
    echo "  WG_ENDPOINT=PUBLIC_IP $0 add CLIENT_NAME 10.66.66.3/32"
    echo "  $0 revoke CLIENT_NAME"
    exit 2
    ;;
esac
