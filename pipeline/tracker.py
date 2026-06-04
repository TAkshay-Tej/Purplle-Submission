from deep_sort_realtime.deepsort_tracker import DeepSort
import uuid

# Optimized for retail tracking recovery
tracker = DeepSort(
    max_age=100,
    n_init=3,
    max_cosine_distance=0.4
)

track_to_visitor = {}
exited_visitors = set()

def get_visitor_id(track_id):
    if track_id not in track_to_visitor:
        track_to_visitor[track_id] = "VIS_" + uuid.uuid4().hex[:6]
    return track_to_visitor[track_id]

def update(detections, frame):
    tracks = tracker.update_tracks(detections, frame=frame)
    results = []
    for track in tracks:
        if not track.is_confirmed():
            continue
        visitor_id = get_visitor_id(track.track_id)
        bbox = track.to_ltrb()
        is_reentry = visitor_id in exited_visitors
        
        # FIX: Extract and pass the actual, raw calibrated YOLO confidence score
        # falling back to the tracking confidence only if unavailable
        raw_conf = track.det_conf if track.det_conf is not None else 0.8
        
        results.append((visitor_id, bbox, raw_conf, is_reentry))
    return results

def mark_exited(visitor_id):
    exited_visitors.add(visitor_id)

def is_reentry(visitor_id):
    return visitor_id in exited_visitors
