import cv2
import numpy as np
import argparse
import os
import json
from datetime import datetime, timedelta, timezone
from ultralytics import YOLO
import tracker as trk
from emit import make_event, emit

# =========================
# COMMAND LINE ARGUMENTS
# =========================
parser = argparse.ArgumentParser(description="Apex Retail Multi-Store Analytics Pipeline")
parser.add_argument("--video",  required=True, help="Path to raw CCTV video clip")
parser.add_argument("--store",  required=True, help="Unique Store ID (e.g., STORE_BLR_001, STORE_BLR_002)")
parser.add_argument("--camera", required=True, help="Unique Camera ID mapping to store.json")
parser.add_argument("--type",   required=True, help="Analytic context task configuration type")
parser.add_argument("--start",  default="2026-04-10T11:00:00+00:00", help="Recording timeline start anchor")
args = parser.parse_args()

VIDEO_PATH   = args.video
STORE_ID     = args.store
CAMERA_ID    = args.camera
CAMERA_TYPE  = args.type
CLIP_START   = datetime.fromisoformat(args.start)
SHOW_PREVIEW = os.environ.get("SHOW_PREVIEW", "0") == "1"

# =========================
# MULTI-STORE LAYOUT INGESTION
# =========================
zones_config = []
camera_zone_name = None
sku_zone_mapping = {}

if os.path.exists("store.json"):
    with open("store.json", "r") as f:
        layout_data = json.load(f)
        # Dynamically isolate configuration parameters by Store ID context
        store_profile = layout_data.get(STORE_ID, {})
        zones_config = store_profile.get("zones", [])
            
    for z in zones_config:
        sku_zone_mapping[z["zone_id"]] = z["sku_zone"]
        # Case-insensitive validation check matching camera boundaries
        if z["camera"].upper() == CAMERA_ID.upper():
            camera_zone_name = z["zone_id"]

# --- SPATIAL COORDINATES MAPPING LAYER ---
zones_polygons = {}

# 1. STORE_BLR_002 (Store 1 Bangalore Entry View)
if STORE_ID == "STORE_BLR_002" and CAMERA_ID.upper() == "CAM_3":
    zones_polygons["ENTRANCE"] = np.array([[999, 3], [916, 644], [1149, 504], [1277, 6]], dtype=np.int32)

# 2. STORE_HYD_001 (Store 2 Hyderabad Multi-Entrance Polygons - Cleaned Clicks)
elif STORE_ID == "STORE_HYD_001" and CAMERA_ID.upper() in ["ENTRY_1", "ENTRY_2"]:
    if CAMERA_ID.upper() == "ENTRY_1":
        # Left Entrance Gate Quadrilateral Map
        zones_polygons["ENTRANCE"] = np.array([[246, 2], [655, 312], [600, 667], [4, 728]], dtype=np.int32)
    else:
        # Right Entrance Gate Quadrilateral Map (The one actively shown in your screenshot)
        zones_polygons["ENTRANCE"] = np.array([[206, 8], [661, 306], [607, 669], [8, 206]], dtype=np.int32)

# 3. Product Shelves and Checkout Counters (Full View 1080p Image Frame Bounds)
elif camera_zone_name:
    zones_polygons[camera_zone_name] = np.array([[0, 0], [1920, 0], [1920, 1080], [0, 1080]], dtype=np.int32)
# =========================
# MODEL + ENGINE STATE
# =========================
model = YOLO("yolov8n.pt")

visitor_zone_history   = {}  
zone_entry_timestamps  = {}  
last_dwell_emission    = {}  
active_sessions        = set()
session_seq            = {}
frozen_staff_registry  = {}  

# --- RE-ENTRY SUPPRESSION WINDOWS ---
last_exit_timestamps   = {}  # (visitor_id, zone_name) -> datetime of last exit
MIN_REENTRY_SECONDS    = 3.0 # Suppression window threshold

CONF_THRESHOLD   = 0.35
DWELL_SECONDS    = 30.0

def classify_staff(frame, bbox, camera_id):
    x1, y1, x2, y2 = map(int, bbox)
    crop = frame[max(0, y1):y2, max(0, x1):x2]
    if crop.size == 0:
        return False
        
    # Billing Counters Area Detection Rule (CAM_5 or BILLING_AREA)
    if "BILLING" in camera_id.upper() or camera_id.upper() == "CAM_5":
        if ((x1 + x2) / 2) > frame.shape[1] * 0.65:
            return True
        return False
        
    # Floor Shelf Detection View Boundaries Rule (Edges Check heuristic)
    if camera_id.upper() in ["CAM_1", "CAM_2", "ZONE"]:
        x_center = (x1 + x2) / 2
        if x_center < frame.shape[1] * 0.10 or x_center > frame.shape[1] * 0.90:
            return True
            
    return bool(np.mean(cv2.cvtColor(lower, cv2.COLOR_BGR2GRAY)) < 80) if (lower := crop[crop.shape[0]//2:, :]).size > 0 else False

def process_video():
    if CAMERA_TYPE.lower() == "stockroom" or CAMERA_ID.upper() == "CAM_4":
        print(f"[SKIP] Camera {CAMERA_ID} belongs to Stockroom. Bypassing tracking analysis.")
        return

    cap = cv2.VideoCapture(VIDEO_PATH)
    if not cap.isOpened():
        print(f"[ERROR] Failed to instantiate target capture stream connection for: {VIDEO_PATH}")
        return

    fps = cap.get(cv2.CAP_PROP_FPS) or 15.0
    frame_num = 0
    print(f"[START] Processing Store: {STORE_ID} | Camera: {CAMERA_ID} | Frame Subsampling: 5x")

    while True:
        ret, frame = cap.read()
        if not ret:
            break

        frame_num += 1
        if frame_num % 5 != 0:
            continue

        # Map dynamic clip real-world time offset calculations matching specifications
        current_time_offset = CLIP_START + timedelta(seconds=frame_num / fps)

        results = model(frame, classes=[0], verbose=False)[0]
        detections = []
        for box in results.boxes:
            x1, y1, x2, y2 = box.xyxy[0].tolist()
            conf = float(box.conf[0])
            if conf < CONF_THRESHOLD:
                continue
            detections.append(([x1, y1, x2 - x1, y2 - y1], conf, 0))

        tracks = trk.update(detections, frame)

        # Compute dynamic customer queue depths for Checkout Counters views
        current_queue_depth = int(sum(
            1 for vid, b, _, _ in tracks 
            if ("BILLING" in CAMERA_ID.upper() or CAMERA_ID.upper() == "CAM_5") 
            and (b[0] + b[2])/2 < frame.shape[1] * 0.60 
            and not frozen_staff_registry.get(vid, False)
        ))

        for visitor_id, bbox, confidence, is_reentry in tracks:
            x1, y1, x2, y2 = bbox
            foot_x = int((x1 + x2) / 2)
            foot_y = int(y2)

            if visitor_id not in session_seq:
                session_seq[visitor_id] = 0

            # Session-Level Staff Freezing Gate
            if visitor_id not in frozen_staff_registry:
                frozen_staff_registry[visitor_id] = bool(classify_staff(frame, bbox, CAMERA_ID))
            is_staff = bool(frozen_staff_registry[visitor_id])

            # Geometry Polygon Validation Checks
            matched_zone = None
            for zone_name, poly in zones_polygons.items():
                if cv2.pointPolygonTest(poly, (foot_x, foot_y), False) >= 0:
                    matched_zone = zone_name
                    break

            stable_zone = visitor_zone_history.get(visitor_id)

            # ── Process Clean Zone State Transitions ──────────────────────
            if matched_zone != stable_zone:
                
                # Check suppression cooldown maps against boundary thrashing
                if matched_zone is not None:
                    exit_key = (visitor_id, matched_zone)
                    if exit_key in last_exit_timestamps:
                        time_since_exit = (current_time_offset - last_exit_timestamps[exit_key]).total_seconds()
                        if time_since_exit < MIN_REENTRY_SECONDS:
                            visitor_zone_history[visitor_id] = matched_zone
                            continue

                # 1. ZONE_EXIT Event Serialization
                if stable_zone is not None and stable_zone != "ENTRANCE":
                    session_seq[visitor_id] += 1
                    dwell_ms = int((current_time_offset - zone_entry_timestamps.get(visitor_id, current_time_offset)).total_seconds() * 1000)
                    
                    last_exit_timestamps[(visitor_id, stable_zone)] = current_time_offset
                    
                    emit(make_event(
                        store_id=STORE_ID,
                        camera_id=CAMERA_ID,
                        visitor_id=str(visitor_id),
                        event_type="ZONE_EXIT",
                        zone_id=stable_zone,
                        dwell_ms=int(dwell_ms),
                        is_staff=bool(is_staff),
                        confidence=float(confidence),
                        queue_depth=None,
                        sku_zone=sku_zone_mapping.get(stable_zone),
                        session_seq=int(session_seq[visitor_id]),
                        timestamp=current_time_offset.isoformat()
                    ))

                # 2. STORE EXIT Event Serialization (Threshold Cross outward)
                if stable_zone == "ENTRANCE" and ("ENTRY" in CAMERA_ID.upper() or CAMERA_ID.upper() == "CAM_3") and matched_zone is None:
                    session_seq[visitor_id] += 1
                    active_sessions.discard(visitor_id)
                    trk.mark_exited(visitor_id)
                    
                    emit(make_event(
                        store_id=STORE_ID,
                        camera_id=CAMERA_ID,
                        visitor_id=str(visitor_id),
                        event_type="EXIT",
                        zone_id=None,
                        dwell_ms=0,
                        is_staff=bool(is_staff),
                        confidence=float(confidence),
                        queue_depth=None,
                        sku_zone=None,
                        session_seq=int(session_seq[visitor_id]),
                        timestamp=current_time_offset.isoformat()
                    ))

                # 3. STORE ENTRY / REENTRY Event Serialization (Threshold Cross inward)
                if matched_zone == "ENTRANCE" and ("ENTRY" in CAMERA_ID.upper() or CAMERA_ID.upper() == "CAM_3") and visitor_id not in active_sessions:
                    active_sessions.add(visitor_id)
                    session_seq[visitor_id] += 1
                    event_label = "REENTRY" if trk.is_reentry(visitor_id) else "ENTRY"
                    
                    emit(make_event(
                        store_id=STORE_ID,
                        camera_id=CAMERA_ID,
                        visitor_id=str(visitor_id),
                        event_type=event_label,
                        zone_id=None,
                        dwell_ms=0,
                        is_staff=bool(is_staff),
                        confidence=float(confidence),
                        queue_depth=None,
                        sku_zone=None,
                        session_seq=int(session_seq[visitor_id]),
                        timestamp=current_time_offset.isoformat()
                    ))

                # 4. ZONE_ENTER / BILLING_QUEUE_JOIN Event Serialization
                if matched_zone is not None and matched_zone != "ENTRANCE":
                    session_seq[visitor_id] += 1
                    zone_entry_timestamps[visitor_id] = current_time_offset
                    last_dwell_emission[visitor_id]   = current_time_offset
                    
                    event_type = "ZONE_ENTER"
                    q_depth = None
                    if matched_zone == "BILLING":
                        event_type = "BILLING_QUEUE_JOIN"
                        q_depth = int(max(1, current_queue_depth))

                    emit(make_event(
                        store_id=STORE_ID,
                        camera_id=CAMERA_ID,
                        visitor_id=str(visitor_id),
                        event_type=event_type,
                        zone_id=matched_zone,
                        dwell_ms=0,
                        is_staff=bool(is_staff),
                        confidence=float(confidence),
                        queue_depth=q_depth,
                        sku_zone=sku_zone_mapping.get(matched_zone),
                        session_seq=int(session_seq[visitor_id]),
                        timestamp=current_time_offset.isoformat()
                    ))

                # Lock transition lock immediately to stop downstream exit bursting
                visitor_zone_history[visitor_id] = matched_zone

            # ── 5. Continuous Zone Retention Metrics Serialization (ZONE_DWELL) ──
            else:
                if matched_zone is not None and matched_zone != "ENTRANCE" and visitor_id in zone_entry_timestamps:
                    start_time  = zone_entry_timestamps[visitor_id]
                    last_dwell  = last_dwell_emission.get(visitor_id, start_time)
                    total_secs  = (current_time_offset - start_time).total_seconds()
                    since_last  = (current_time_offset - last_dwell).total_seconds()

                    if total_secs >= DWELL_SECONDS and since_last >= DWELL_SECONDS:
                        session_seq[visitor_id] += 1
                        last_dwell_emission[visitor_id] = current_time_offset
                        
                        event_type = "ZONE_DWELL"
                        q_depth = int(current_queue_depth) if matched_zone == "BILLING" else None
                        
                        emit(make_event(
                            store_id=STORE_ID,
                            camera_id=CAMERA_ID,
                            visitor_id=str(visitor_id),
                            event_type=event_type,
                            zone_id=matched_zone,
                            dwell_ms=int(total_secs * 1000),
                            is_staff=bool(is_staff),
                            confidence=float(confidence),
                            queue_depth=q_depth,
                            sku_zone=sku_zone_mapping.get(matched_zone),
                            session_seq=int(session_seq[visitor_id]),
                            timestamp=current_time_offset.isoformat()
                        ))

        if SHOW_PREVIEW:
            for name, poly in zones_polygons.items():
                cv2.polylines(frame, [poly], True, (180, 50, 140), 2)
            cv2.imshow("Apex Retail Store Intelligence Server", frame)
            if cv2.waitKey(1) & 0xFF == 27:
                break

    cap.release()
    print(f"[DONE] Pipeline iteration loop for Camera {CAMERA_ID} completed successfully.")

if __name__ == "__main__":
    process_video()
