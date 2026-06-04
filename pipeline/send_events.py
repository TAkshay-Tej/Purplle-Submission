import json
import os
import argparse
import requests
from datetime import datetime, timezone

API_INGEST_URL = "http://localhost:8080/events/ingest"

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
JSONL_PATH = os.path.join(BASE_DIR, "events.jsonl")


def sync_pipeline_to_backend(fix_staff=False):

    if not os.path.exists(JSONL_PATH):
        print(f"[ERROR] Cannot find {JSONL_PATH}")
        return

    print("=== Uploading Events ===")

    events_payload = []

    current_now = datetime.now(timezone.utc)

    with open(JSONL_PATH, "r", encoding="utf-8") as f:

        for line in f:

            if not line.strip():
                continue

            try:
                event = json.loads(line)

                # Refresh timestamps
                event["timestamp"] = (
                    current_now.isoformat().replace("+00:00", "Z")
                )

                # Quick fix:
                # force CAM_1 and CAM_2 visitors to customers
                if fix_staff:
                    if event.get("camera_id") in ("CAM_1", "CAM_2"):
                        event["is_staff"] = False

                events_payload.append(event)

            except Exception:
                continue

    total_events = len(events_payload)

    if total_events == 0:
        print("[WARN] No events found")
        return

    print(f"[INFO] Found {total_events} events")

    BATCH_SIZE = 400

    for i in range(0, total_events, BATCH_SIZE):

        batch = events_payload[i:i + BATCH_SIZE]

        payload = {
            "events": batch
        }

        try:

            batch_no = i // BATCH_SIZE + 1

            print(
                f"[UPLOAD] Batch {batch_no} "
                f"({len(batch)} events)"
            )

            response = requests.post(
                API_INGEST_URL,
                json=payload,
                headers={"Content-Type": "application/json"},
                timeout=30
            )

            if response.status_code == 200:

                result = response.json()

                print(
                    f"   Accepted={result.get('accepted', 0)} "
                    f"Rejected={result.get('rejected', 0)} "
                    f"Duplicates={result.get('duplicates', 0)}"
                )

            else:

                print(
                    f"   FAILED {response.status_code}"
                )

                print(response.text)

        except Exception as e:

            print(f"   ERROR: {e}")

    print("=== Upload Complete ===")


if __name__ == "__main__":

    parser = argparse.ArgumentParser()

    parser.add_argument(
        "--fix-staff",
        action="store_true",
        help="Force CAM_1 and CAM_2 events to customer"
    )

    args = parser.parse_args()

    sync_pipeline_to_backend(
        fix_staff=args.fix_staff
    )
