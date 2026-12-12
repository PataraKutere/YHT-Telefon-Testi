#!/usr/bin/env python3
"""TCDD incoming-train relay for a dedicated LTE/SIM-connected Linux gateway.

The gateway fetches TCDD data directly over its cellular connection and posts
raw station payloads to the existing Cloudflare Worker /api/relay endpoint.
No inbound port, public IP, VPN, or third-party proxy is required.
"""
from __future__ import annotations

import json
import logging
import os
import sys
import time
from datetime import datetime, timezone
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

TCDD_BASE = "https://web-api-prod-ytp.tcddtasimacilik.gov.tr"
WORKER_BASE = os.environ.get(
    "YHT_WORKER_URL",
    "https://istanbul-yht-takip.28berat28.workers.dev",
).rstrip("/")
RELAY_SECRET = os.environ.get("YHT_RELAY_SECRET", "").strip()
INTERVAL_SECONDS = max(60, int(os.environ.get("YHT_INTERVAL_SECONDS", "120")))
TIMEOUT_SECONDS = max(10, int(os.environ.get("YHT_TIMEOUT_SECONDS", "25")))

STATIONS = (
    ("BOSTANCI", "1323"),
    ("SOGUTLUCESME", "1325"),
)

COMMON_HEADERS = {
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7",
    "Origin": "https://ebilet.tcddtasimacilik.gov.tr",
    "Referer": "https://ebilet.tcddtasimacilik.gov.tr/",
    "unit-id": "3895",
    "User-Agent": (
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
        "Chrome/120.0.0.0 Mobile Safari/537.36"
    ),
}

logging.basicConfig(
    level=os.environ.get("YHT_LOG_LEVEL", "INFO").upper(),
    format="%(asctime)s %(levelname)s %(message)s",
    stream=sys.stdout,
)
log = logging.getLogger("yht-relay")


class RelayError(RuntimeError):
    pass


def http_request(url: str, headers: dict[str, str], body: bytes | None = None) -> bytes:
    request = Request(url, data=body, headers=headers, method="POST" if body else "GET")
    try:
        with urlopen(request, timeout=TIMEOUT_SECONDS) as response:
            data = response.read()
            if response.status < 200 or response.status >= 300:
                raise RelayError(f"HTTP {response.status}: {data[:300].decode('utf-8', 'replace')}")
            return data
    except HTTPError as exc:
        detail = exc.read(500).decode("utf-8", "replace")
        raise RelayError(f"HTTP {exc.code}: {detail}") from exc
    except URLError as exc:
        raise RelayError(f"Network error: {exc.reason}") from exc
    except TimeoutError as exc:
        raise RelayError("Request timed out") from exc


def find_token(value: object) -> str | None:
    keys = ("token", "accessToken", "channelToken", "access_token")
    candidates = [value]
    if isinstance(value, dict):
        candidates.extend((value.get("data"), value.get("result")))
    for candidate in candidates:
        if not isinstance(candidate, dict):
            continue
        for key in keys:
            token = candidate.get(key)
            if isinstance(token, str) and len(token) > 10 and token.lower() != "null":
                return token
    return None


def get_channel_token() -> str:
    raw = http_request(f"{TCDD_BASE}/tms/channel-token", COMMON_HEADERS)
    try:
        value = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise RelayError("TCDD channel-token response was not valid JSON") from exc
    token = find_token(value)
    if not token:
        raise RelayError("TCDD response did not contain an access token")
    return token


def fetch_station(station: str, station_id: str, token: str) -> object:
    url = (
        f"{TCDD_BASE}/pex/pex/train-status"
        f"?stationId={station_id}&type=gelen"
    )
    headers = {**COMMON_HEADERS, "Authorization": f"Bearer {token}"}
    raw = http_request(url, headers)
    try:
        return json.loads(raw)
    except json.JSONDecodeError as exc:
        raise RelayError(f"{station}: TCDD response was not valid JSON") from exc


def send_to_worker(station: str, payload: object) -> dict:
    packet = {
        "station": station,
        "fetchedAt": datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z"),
        "payload": payload,
    }
    body = json.dumps(packet, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    headers = {
        "Accept": "application/json",
        "Content-Type": "application/json; charset=utf-8",
        "Authorization": f"Bearer {RELAY_SECRET}",
    }
    raw = http_request(f"{WORKER_BASE}/api/relay", headers, body)
    try:
        result = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise RelayError(f"{station}: Worker returned invalid JSON") from exc
    if not isinstance(result, dict) or result.get("ok") is not True:
        raise RelayError(f"{station}: Worker rejected payload: {str(result)[:300]}")
    return result


def sync_once() -> None:
    started = time.monotonic()
    token = get_channel_token()
    successes = 0
    failures = 0

    for station, station_id in STATIONS:
        try:
            payload = fetch_station(station, station_id, token)
            result = send_to_worker(station, payload)
            successes += 1
            log.info(
                "%s relayed: %s source rows, %s matched YHT, %s live",
                station,
                result.get("sourceRecordCount", "?"),
                result.get("matchedRecordCount", "?"),
                result.get("liveRecordCount", "?"),
            )
        except Exception as exc:  # Continue to the other station if one fails.
            failures += 1
            log.error("%s failed: %s", station, exc)

    elapsed = time.monotonic() - started
    log.info(
        "Cycle complete: %s station(s) sent, %s failed, %.1f seconds",
        successes,
        failures,
        elapsed,
    )
    if successes == 0:
        raise RelayError("No station payload was accepted by the Worker")


def main() -> int:
    if len(RELAY_SECRET) < 32:
        log.error("Set YHT_RELAY_SECRET to the existing Worker relay key (at least 32 characters).")
        return 2

    log.info("YHT LTE relay started; interval=%ss; target=%s", INTERVAL_SECONDS, WORKER_BASE)
    while True:
        cycle_started = time.monotonic()
        try:
            sync_once()
        except Exception as exc:
            log.error("Sync cycle failed: %s", exc)
        elapsed = time.monotonic() - cycle_started
        time.sleep(max(5, INTERVAL_SECONDS - elapsed))


if __name__ == "__main__":
    raise SystemExit(main())
