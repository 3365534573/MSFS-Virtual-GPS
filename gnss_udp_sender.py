"""MSFS GNSS -> UDP sender.

Connects to Microsoft Flight Simulator via SimConnect, reads a full set of
GPS/GNSS simulation variables at a configurable rate (default 10 Hz), and
pushes each sample as a compact JSON datagram over UDP to a configurable
target (default 127.0.0.1:29900).

This is the data-source side for a future Android virtual-GPS app that will
receive the stream over the LAN. Run with --host <android-lan-ip> to target
a device on the network.

Usage:
    python gnss_udp_sender.py [--host HOST] [--port PORT] [--rate HZ] [--timeout MS]
"""

import argparse
import json
import logging
import math
import socket
import sys
import time

# SimVar name -> JSON key (order preserved in output).
GPS_FIELDS = [
    ("GPS_POSITION_LAT", "latitude"),
    ("GPS_POSITION_LON", "longitude"),
    ("GPS_POSITION_ALT", "altitude_m"),
    ("GPS_GROUND_SPEED", "ground_speed_kmph"),
    ("GPS_GROUND_TRUE_TRACK", "true_track_deg"),
    ("GPS_GROUND_MAGNETIC_TRACK", "mag_track_deg"),
    ("GPS_VERTICAL_SPEED", "vertical_speed_fps"),
    ("GPS_UTC_TIME", "utc_time_s"),
    ("GPS_MAGVAR", "magvar_deg"),
]

CONNECT_RETRIES = 10
CONNECT_RETRY_DELAY = 2.0  # seconds

logger = logging.getLogger("gnss_udp_sender")


def parse_args(argv=None):
    p = argparse.ArgumentParser(
        description="Read GNSS data from MSFS via SimConnect and push it as JSON over UDP."
    )
    p.add_argument("--host", default="127.0.0.1",
                   help="UDP target host (default 127.0.0.1; use Android LAN IP for real use)")
    p.add_argument("--port", type=int, default=29900,
                   help="UDP target port (default 29900)")
    p.add_argument("--rate", type=float, default=10.0,
                   help="Send rate in Hz (default 10)")
    p.add_argument("--timeout", type=int, default=2000,
                   help="SimConnect per-request timeout in ms (default 2000)")
    return p.parse_args(argv)


def connect_simconnect(timeout_ms):
    """Try to connect to MSFS SimConnect with retries. Returns (sm, aq) or raises."""
    last_err = None
    for attempt in range(1, CONNECT_RETRIES + 1):
        try:
            from SimConnect import SimConnect, AircraftRequests
            logger.info("Connecting to SimConnect (attempt %d/%d)...", attempt, CONNECT_RETRIES)
            sm = SimConnect()
            aq = AircraftRequests(sm, _time=timeout_ms)
            logger.info("SimConnect connected.")
            return sm, aq
        except Exception as e:  # ImportError, ConnectionError, OSError when MSFS not running
            last_err = e
            logger.warning("SimConnect connect failed: %s. Retrying in %.1fs.", e, CONNECT_RETRY_DELAY)
            time.sleep(CONNECT_RETRY_DELAY)
    raise ConnectionError(f"Could not connect to SimConnect after {CONNECT_RETRIES} attempts: {last_err}")


def read_gps(aq):
    """Read all GPS fields. Returns a dict (JSON key -> float or None)."""
    out = {}
    for simvar, key in GPS_FIELDS:
        try:
            raw = aq.get(simvar)
        except Exception as e:
            logger.warning("Read %s failed: %s", simvar, e)
            out[key] = None
            continue
        if raw is None:
            out[key] = None
            continue
        try:
            out[key] = float(raw)
        except (TypeError, ValueError):
            out[key] = None
    # GPS_GROUND_SPEED returns m/s (per SimConnect library); convert to km/h
    ms = out.get("ground_speed_kmph")
    if ms is not None:
        out["ground_speed_kmph"] = ms * 3.6
    # GPS_GROUND_TRUE_TRACK / GPS_GROUND_MAGNETIC_TRACK / GPS_MAGVAR return radians; convert to degrees
    for k in ("true_track_deg", "mag_track_deg", "magvar_deg"):
        v = out.get(k)
        if v is not None:
            out[k] = math.degrees(v)
    return out


def build_packet(gps_dict):
    msg = {
        "timestamp": time.time(),
        "gps": gps_dict,
    }
    return json.dumps(msg, separators=(",", ":")).encode("utf-8")


def run(args):
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    target = (args.host, args.port)
    period = 1.0 / args.rate if args.rate > 0 else 0.1

    sm = None
    sent_total = 0
    last_status = time.time()

    try:
        while True:
            # (Re)connect.
            if sm is not None:
                try:
                    sm.exit()
                except Exception:
                    pass
                sm = None
            try:
                sm, aq = connect_simconnect(args.timeout)
            except ConnectionError as e:
                logger.error("%s", e)
                break

            # Streaming loop.
            try:
                while True:
                    deadline = time.time() + period
                    gps = read_gps(aq)
                    payload = build_packet(gps)
                    try:
                        sock.sendto(payload, target)
                        sent_total += 1
                    except OSError as e:
                        logger.error("UDP sendto failed: %s", e)
                        raise

                    # Every second, print the last acquired GNSS data.
                    now = time.time()
                    if now - last_status >= 1.0:
                        logger.info("last_gps %s", json.dumps(gps, separators=(",", ":")))
                        last_status = now

                    # Deadline-based sleep to avoid drift.
                    remaining = deadline - time.time()
                    if remaining > 0:
                        time.sleep(remaining)
            except KeyboardInterrupt:
                raise
            except Exception as e:
                # SimConnect link dropped or send failure on the sim side.
                logger.warning("Stream interrupted: %s. Will attempt reconnect.", e)
                continue
    except KeyboardInterrupt:
        logger.info("Interrupted by user.")
    finally:
        if sm is not None:
            try:
                sm.exit()
            except Exception:
                pass
        sock.close()
        logger.info("Shutdown complete. Total packets sent: %d", sent_total)


def main(argv=None):
    args = parse_args(argv)
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s %(levelname)s %(message)s",
        datefmt="%H:%M:%S",
    )
    try:
        run(args)
    except Exception as e:
        logger.error("Fatal: %s", e)
        sys.exit(1)
    finally:
        # Keep the window open when double-clicked so output is readable.
        # Skipped when stdin is not interactive (e.g. piped/redirected).
        if sys.stdin.isatty():
            try:
                input("Press Enter to exit...")
            except EOFError:
                pass


if __name__ == "__main__":
    main()
