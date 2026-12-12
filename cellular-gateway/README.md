# YHT Cellular Gateway

This is the always-on replacement for the Android phone relay. It is designed
for a small Linux computer (Raspberry Pi, mini PC, or similar) connected to the
internet through a **real 4G/5G SIM connection**.

## Why cellular internet is required

The TCDD endpoint returns `403 IP_BLOCKED` from ordinary hosted-server egress.
We verified this from both the Cloudflare Worker and a GitHub-hosted Azure runner.
The Android relay works over a mobile connection. A SIM-connected gateway gives
the collector its own independent cellular connection, so the user's everyday
phone can be switched off.

Do not use a VPN or third-party proxy. Connect the gateway directly through a
Turkcell, Vodafone, or Türk Telekom SIM using a 4G/5G router or USB modem.

## Data flow

1. The gateway requests a fresh TCDD channel token.
2. It requests incoming trains for Bostancı (station ID 1323) and
   Söğütlüçeşme (station ID 1325).
3. It posts the raw public TCDD payloads to the existing Worker
   `/api/relay` endpoint.
4. The Worker normalizes the train numbers, expected arrival times, and delay
   minutes, stores the current records, and updates the public read endpoints.

The gateway only makes outbound HTTPS requests. It does not need a public IP,
port forwarding, a static IP, or inbound firewall rules.

## Install (Debian / Raspberry Pi OS / Ubuntu)

1. Connect the Linux device to a working SIM-based 4G/5G router or USB modem.
2. Copy `yht_relay.py` to `/opt/yht-relay/yht_relay.py`.
3. Create a service user and install the service file:

   ```bash
   sudo useradd --system --home /nonexistent --shell /usr/sbin/nologin yht-relay
   sudo mkdir -p /opt/yht-relay
   sudo chown -R root:root /opt/yht-relay
   sudo chmod 755 /opt/yht-relay
   sudo chmod 755 /opt/yht-relay/yht_relay.py
   sudo cp yht-relay.service /etc/systemd/system/yht-relay.service
   sudo cp yht-relay.env.example /etc/yht-relay.env
   sudo chown root:yht-relay /etc/yht-relay.env
   sudo chmod 640 /etc/yht-relay.env
   ```

4. Edit `/etc/yht-relay.env` and replace
   `PASTE_THE_EXISTING_RELAY_KEY_HERE` with the same relay key currently
   configured in the Cloudflare Worker.
5. Enable the collector:

   ```bash
   sudo systemctl daemon-reload
   sudo systemctl enable --now yht-relay
   sudo systemctl status yht-relay
   journalctl -u yht-relay -f
   ```

The process requests both stations every two minutes. It continues after
reboots and restarts automatically if it exits.

## Security and operational notes

- Keep `/etc/yht-relay.env` private; it contains the relay key.
- Do not commit a real relay key into Git.
- If TCDD changes its public endpoint or headers, update this collector.
- TCDD live status is informational; confirm critical travel details through
  official TCDD channels.
