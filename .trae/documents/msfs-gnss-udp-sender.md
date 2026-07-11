# Plan: MSFS GNSS → UDP Sender (Python)

## Summary
Create a Python program that connects to Microsoft Flight Simulator (MSFS 2020/2024) via the SimConnect interface, reads a full set of GPS/GNSS simulation variables at 10 Hz, and pushes them as JSON datagrams over UDP to a configurable target (default `127.0.0.1:29900`). This is the data-source side for a future Android virtual-GPS app that will receive the stream over the LAN.

## Current State Analysis
- Working directory `f:\Files\MSFS` is empty — this is a from-scratch build.
- No prior project memory exists.
- Target library: `SimConnect` PyPI package (odwd/Python-SimConnect), the de-facto standard wrapper. Confirmed via forum examples (MSFS 2020 & 2024 compatible). Usage pattern:
  ```python
  from SimConnect import SimConnect, AircraftRequests
  sm = SimConnect()
  aq = AircraftRequests(sm, _time=2000)
  val = aq.get("GPS_POSITION_LAT")  # returns float or None
  ```
- Relevant GPS SimVars (verified names from MSFS SDK SimVars list):
  - `GPS_POSITION_LAT` — latitude, degrees
  - `GPS_POSITION_LON` — longitude, degrees
  - `GPS_POSITION_ALT` — altitude, meters
  - `GPS_GROUND_SPEED` — knots
  - `GPS_GROUND_TRUE_TRACK` — degrees true
  - `GPS_GROUND_MAGNETIC_TRACK` — degrees magnetic
  - `GPS_VERTICAL_SPEED` — feet/second
  - `GPS_UTC_TIME` — seconds since UTC midnight (float)
  - `GPS_MAGVAR` — magnetic variation, degrees

## Decisions (confirmed with user)
| Decision | Choice |
|---|---|
| GNSS fields | Full GPS set (lat/lon/alt/ground speed/track/vertical speed/UTC/magvar) |
| UDP format | JSON text, default target `127.0.0.1:29900` |
| Update rate | 10 Hz (100 ms loop) |
| UDP model | Push: Python sends datagrams to configurable host:port (CLI-arg overridable for LAN/Android) |
| Scope | Data reading + UDP sender only; Android receiver is out of scope for now |

## Proposed Changes

### File 1: `f:\Files\MSFS\gnss_udp_sender.py` (new — main program)
Single-file, dependency-light. Responsibilities:
1. Parse CLI args: `--host` (default `127.0.0.1`), `--port` (default `29900`), `--rate` (default `10` Hz), `--timeout` (SimConnect request timeout ms, default `2000`).
2. Open one UDP socket (`socket.AF_INET` / `SOCK_DGRAM`) bound to nothing (send-only).
3. Connect to SimConnect with retry loop (up to N retries, sleep 2s between) — handles MSFS not-yet-running case.
4. Build an `AircraftRequests` object.
5. Main loop at `1/rate` seconds:
   - For each GPS simvar in a fixed list, call `aq.get(NAME)`. Each value is coerced to `float`, with `None` → `null` in JSON.
   - Compose a dict:
     ```python
     {
       "timestamp": <unix epoch float from time.time()>,
       "gps": {
         "latitude": <deg>,
         "longitude": <deg>,
         "altitude_m": <m>,
         "ground_speed_kt": <kt>,
         "true_track_deg": <deg>,
         "mag_track_deg": <deg>,
         "vertical_speed_fps": <ft/s>,
         "utc_time_s": <s>,
         "magvar_deg": <deg>
       }
     }
     ```
   - `json.dumps(..., separators=(",", ":"))` (compact) → UTF-8 encode → `sock.sendto(bytes, (host, port))`.
   - Sleep to maintain the target rate, using a deadline-based sleep so drift doesn't accumulate.
6. Graceful shutdown on `KeyboardInterrupt` (Ctrl+C): close socket, call `sm.exit()` if connected, print packet count.
7. Reconnection: if `aq.get` raises / SimConnect link drops, log and re-enter the connect-with-retry loop instead of crashing.
8. Console logging: one line per send is too noisy at 10 Hz — log a status summary every ~1 s (last values + send count), plus warnings/errors.

Simvar → JSON key mapping (fixed order, documented inline):
```
GPS_POSITION_LAT        -> latitude
GPS_POSITION_LON        -> longitude
GPS_POSITION_ALT        -> altitude_m
GPS_GROUND_SPEED        -> ground_speed_kt
GPS_GROUND_TRUE_TRACK   -> true_track_deg
GPS_GROUND_MAGNETIC_TRACK -> mag_track_deg
GPS_VERTICAL_SPEED      -> vertical_speed_fps
GPS_UTC_TIME            -> utc_time_s
GPS_MAGVAR              -> magvar_deg
```

### File 2: `f:\Files\MSFS\requirements.txt` (new — dependencies)
```
SimConnect>=0.4
```
(No other third-party deps; `socket`, `json`, `time`, `argparse`, `logging`, `sys` are stdlib.)

## Assumptions
- MSFS (2020 or 2024) is running on the same Windows machine as this script; SimConnect.xml allows local named-pipe connections (default behavior). Remote SimConnect is not required.
- The `SimConnect` pip package ships/bundled or auto-locates `SimConnect.dll`; on a standard MSFS install it works out of the box (confirmed by forum reports for both MSFS 2020 & 2024).
- Units are the SimConnect defaults for each simvar (lat/lon in degrees, alt in meters, ground speed in knots, vertical speed in ft/s). Units are left as-is and named explicitly in the JSON keys so the Android side can convert.
- Default target `127.0.0.1:29900` is for local testing; for real use the user runs `python gnss_udp_sender.py --host <android-lan-ip> --port 29900`.
- No authentication/encryption on UDP (LAN-only, as stated by user).

## Verification Steps
1. `pip install -r requirements.txt` succeeds.
2. With MSFS running and a flight active, run `python gnss_udp_sender.py` and confirm console shows ~10 status lines/sec with non-null lat/lon.
3. In a second terminal, run a quick listener to confirm JSON arrives:
   ```powershell
   python -c "import socket; s=socket.socket(socket.AF_INET,socket.SOCK_DGRAM); s.bind(('127.0.0.1',29900)); [print(s.recvfrom(2048)) for _ in iter(int,1)]"
   ```
   Expect compact JSON with all 9 GPS fields and a `timestamp`.
4. Move the aircraft in-sim; confirm lat/lon/track/speed update in the stream.
5. Ctrl+C the sender; confirm it prints a clean shutdown line and exits with code 0.
6. Stop MSFS while sender runs; confirm it logs a connection loss and retries rather than crashing.
7. Restart MSFS; confirm sender auto-reconnects and resumes streaming.
8. (Optional LAN test) From another LAN machine, `nc -u <windows-ip> 29900` won't work for push — instead run the listener on the Android/LAN device pointed at by `--host` and confirm reception.
