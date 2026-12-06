#!/bin/sh
# Keeps the public MuviMatchr containers away from the home network and the Pi itself.
# Same approach as FatFork's scripts/pi-isolate-public.sh. Run as root after Docker starts
# (muvimatchr-isolation.service). Safe to run repeatedly.
#
# "muvimatchr-public" (172.32.0.0/24: Tailscale + app) may reach the internet (TMDB) and the
# internal "backend" network (172.33.0.0/24, app + PostgreSQL, no internet by itself), but not:
#   - the home network and other private ranges (router, Home Assistant, the Mac, ...)
#   - other Docker networks on the Pi (FatFork, Immich, Home Assistant, ...)
#   - the tailnet (100.64.0.0/10) and link-local addresses (cloud metadata)
#   - any service on the Pi itself (SSH, host-network containers)
# Only DNS to the router is allowed, because Docker's resolver forwards there.
set -eu

PUBLIC_NETS="172.32.0.0/24 172.33.0.0/24"
ROUTER_DNS="${ROUTER_DNS:-192.168.178.1}"
BLOCKED="10.0.0.0/8 172.16.0.0/12 192.168.0.0/16 100.64.0.0/10 169.254.0.0/16"

add() { # chain, rule... — insert only if missing
  chain="$1"; shift
  iptables -C "$chain" "$@" 2>/dev/null || iptables -I "$chain" "$@"
}

for net in $PUBLIC_NETS; do
  # Inserted in reverse: the last insert ends up first.
  for dst in $BLOCKED; do
    add DOCKER-USER -s "$net" -d "$dst" -j DROP
  done
  add DOCKER-USER -s "$net" -d "$ROUTER_DNS" -p tcp --dport 53 -j RETURN
  add DOCKER-USER -s "$net" -d "$ROUTER_DNS" -p udp --dport 53 -j RETURN
  for other in $PUBLIC_NETS; do
    add DOCKER-USER -s "$net" -d "$other" -j RETURN
  done
  add DOCKER-USER -s "$net" -m conntrack --ctstate ESTABLISHED,RELATED -j RETURN

  add INPUT -s "$net" -j DROP
  add INPUT -s "$net" -m conntrack --ctstate ESTABLISHED,RELATED -j ACCEPT
done
echo "MuviMatchr isolation rules active."
