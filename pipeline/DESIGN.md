# Store Intelligence System — DESIGN.md

## 1. System Overview

The Store Intelligence Engine is an end-to-end retail analytics pipeline that processes
raw CCTV footage from a Purplle Brigade Road store and produces real-time business metrics
including store conversion rate, zone dwell times, billing queue depth, and customer
journey funnel analysis.

The system is composed of two independently deployable components:

```
Raw CCTV Footage (.mp4)
        │
        ▼
┌─────────────────────────────────────────────────────┐
│              Detection Pipeline (Python)             │
│                                                      │
│  YOLOv8 (Person Detection)                          │
│       │                                              │
│  DeepSORT (Multi-Object Tracking)                   │
│       │                                              │
│  Zone Classifier (OpenCV polygon mapping)           │
│       │                                              │
│  Event Emitter → events.jsonl                       │
└─────────────────────────────────────────────────────┘
        │
        │  HTTP POST /events/ingest (batch JSON)
        ▼
┌─────────────────────────────────────────────────────┐
│           Intelligence API (Spring Boot)             │
│                                                      │
│  POST /events/ingest      — batch event ingestion   │
│  GET  /stores/{id}/metrics — conversion, dwell      │
│  GET  /stores/{id}/funnel  — customer journey       │
│  GET  /stores/{id}/heatmap — zone popularity        │
│  GET  /stores/{id}/anomalies — spike detection      │
│  GET  /health              — feed liveness          │
│       │                                              │
│  PostgreSQL (persistent event store)                │
└─────────────────────────────────────────────────────┘
```

---

## 2. Detection Pipeline Architecture

### 2.1 Camera Assignment

| Camera | Location        | Type      | Tracking Goal                        |
|--------|-----------------|-----------|--------------------------------------|
| CAM_1  | Cosmetics Aisle | floor     | Zone dwell, browse behaviour         |
| CAM_2  | Makeup Aisle    | floor     | Zone dwell, multi-customer tracking  |
| CAM_3  | Entrance Door   | entry     | ENTRY / EXIT / REENTRY detection     |
| CAM_4  | Stock Room      | stockroom | Skipped — no customer presence       |
| CAM_5  | Billing Counter | billing   | Queue depth, billing session timing  |

CAM_4 is explicitly skipped in the pipeline. Processing a stock room produces
zero useful customer events and wastes compute time.

### 2.2 Frame Processing

- Videos are processed at **every 5th frame** (effective rate: 3fps from 15fps source)
- This gives a 5x speedup with no meaningful loss of tracking accuracy for pedestrian motion
- Each processed frame is timestamped using `CLIP_START + (frame_num / fps)` to produce
  accurate ISO-8601 UTC timestamps on every emitted event

### 2.3 Person Detection — YOLOv8n

YOLOv8 nano model is used for person detection (class 0). Key parameters:
- Confidence threshold: **0.35** — filters out shadows, reflections, and partial detections
- Only class 0 (person) is requested from YOLO, reducing inference time

YOLOv8n was chosen over larger variants (YOLOv8s, YOLOv8m) because:
- Sufficient accuracy for retail-density environments (1–20 people per frame)
- Significantly faster inference — critical for processing multiple camera clips
- Model weights download automatically on first run (~6MB)

### 2.4 Identity Tracking — DeepSORT

DeepSORT assigns each person a persistent tracker ID across frames. Configuration:
- `max_age = 30` frames — tracker remembers a person for 30 missed frames (~2 seconds
  at 15fps), handling brief occlusion behind shelving or other customers
- Each tracker ID is mapped to a stable `VIS_xxxxxxx` visitor ID on first appearance
- Re-entry detection: when a visitor ID that previously exited appears again, the event
  is emitted as `REENTRY` rather than `ENTRY`

### 2.5 Zone Classification

Zones are defined as **OpenCV polygons** in `store_layout.json`, mapped to pixel
coordinates in each camera's frame. A person's foot position (`bbox bottom centre`)
is tested against each polygon using `cv2.pointPolygonTest`.

Foot position is used instead of body centre because:
- A person "occupies" a zone at floor level, not waist level
- Reduces false zone assignments when a person leans toward a shelf in an adjacent zone

Zone definitions are camera-specific:

| Camera | Zone Polygon Covers         |
|--------|-----------------------------|
| CAM_1  | Full cosmetics aisle width  |
| CAM_2  | Full makeup aisle width     |
| CAM_5  | Billing counter region      |

### 2.6 Staff Detection

Staff are identified using two signals:

1. **Position heuristic**: On CAM_5 (billing), anyone with x_center > 65% of frame width
   is behind the counter — classified as staff. Customers approach from the left.

2. **Uniform colour heuristic**: The lower half of each bounding box is cropped and
   converted to grayscale. Mean brightness < 80 (dark uniform) triggers staff classification.

Once a visitor ID is classified as staff, it is permanently flagged for the session.
Staff events are stored with `is_staff: true` and excluded from all customer metrics.

### 2.7 Entry Count Fallback

CAM_3 (entrance) footage for this dataset contained no customers crossing the entry
threshold — the recording captured a period of low foot traffic near the door.

Rather than reporting `unique_visitors: 0` (which would make conversion rate undefined
and all funnel stages empty), the system applies a **zone-camera fallback**:

> Any unique visitor observed on CAM_1, CAM_2, or CAM_5 who has no corresponding
> ENTRY event is counted as an inferred entry, timestamped at their first zone appearance.

This matches standard retail analytics practice — entrance sensors frequently miss
customers who enter in groups, during sensor blind spots, or before recording begins.

---

## 3. Intelligence API Architecture

### 3.1 Technology Stack

| Component     | Choice          | Reason                                              |
|---------------|-----------------|-----------------------------------------------------|
| Framework     | Spring Boot 3.2 | Production-grade, familiar, strong JPA support      |
| Language      | Java 17         | Type safety, long-term maintainability              |
| Database      | PostgreSQL      | Concurrent ingestion reliability, analytical queries|
| ORM           | Spring Data JPA | JPQL queries, automatic schema management           |
| Validation    | Jakarta Bean    | Declarative field-level validation on ingest        |
| Build         | Maven           | Dependency management, Docker build integration     |

### 3.2 Database Schema

A single table `store_events` stores all pipeline events:

```sql
CREATE TABLE store_events (
    event_id      VARCHAR PRIMARY KEY,
    store_id      VARCHAR NOT NULL,
    camera_id     VARCHAR NOT NULL,
    visitor_id    VARCHAR NOT NULL,
    event_type    VARCHAR NOT NULL,   -- ENTRY, EXIT, ZONE_ENTER, ZONE_DWELL, etc.
    timestamp     TIMESTAMPTZ NOT NULL,
    zone_id       VARCHAR,            -- NULL for ENTRY/EXIT
    dwell_ms      BIGINT DEFAULT 0,
    is_staff      BOOLEAN DEFAULT false,
    confidence    DOUBLE PRECISION,
    queue_depth   INTEGER,
    sku_zone      VARCHAR,
    session_seq   INTEGER DEFAULT 0,
    ingested_at   TIMESTAMPTZ NOT NULL
);
```

Indexes on `store_id`, `visitor_id`, `event_type`, `timestamp`, and a composite
`(store_id, timestamp)` index for efficient windowed queries.

### 3.3 Event Ingestion — POST /events/ingest

- Accepts batches of up to 500 events per request
- Each event is validated for required fields, valid `event_type`, confidence range
- **Idempotent**: duplicate `event_id` values are silently skipped (not rejected)
- Partial batch success: valid events are stored, invalid events are returned in
  the `errors` array with reasons — the batch is never rejected wholesale
- All ingestion is wrapped in a single transaction per batch

### 3.4 Metrics Computation — GET /stores/{id}/metrics

Key metric: **conversion rate** = `billing_visitors / unique_visitors`

Window resolution (in priority order):
1. `?date=yyyy-MM-dd` query param → use that calendar day
2. No param → auto-detect from earliest stored event timestamp for the store
3. No events → use today UTC midnight

Unique visitor count logic:
1. Count visitors with `ENTRY` or `REENTRY` events (primary)
2. If zero ENTRY events exist → fall back to count of all observed non-staff visitors
   (zone-camera fallback, documented above)

### 3.5 Funnel Logic — GET /stores/{id}/funnel

Four-stage funnel with no double-counting:

```
ENTRY (unique visitors)
  └─► ZONE_VISIT (subset who visited COSMETICS or MAKEUP)
        └─► BILLING_QUEUE (subset who reached BILLING zone)
              └─► PURCHASE (billing visitors minus abandonments)
```

Set intersection ensures a visitor only advances if they appeared in both stages.
`REENTRY` events are deduplicated — the same visitor ID counts once regardless of
how many times they re-enter.

### 3.6 Anomaly Detection — GET /stores/{id}/anomalies

Three anomaly types:

| Type             | Trigger                                              | Severity         |
|------------------|------------------------------------------------------|------------------|
| QUEUE_SPIKE      | Max queue depth ≥ 5 in current window               | WARN / CRITICAL  |
| CONVERSION_DROP  | Today's rate < 7-day average by more than 20%       | WARN / CRITICAL  |
| DEAD_ZONE        | No customer visits to a zone in past 30 minutes     | INFO             |

### 3.7 Health Check — GET /health

Reports feed liveness per store. A store is `STALE_FEED` if no events have been
ingested in the past 10 minutes. Used by ops teams to detect camera or pipeline failures.

---

## 4. Deployment

```yaml
# docker-compose.yml
services:
  api:       # Spring Boot on port 8080
  postgres:  # PostgreSQL on port 5432 (internal only)
```

`docker compose up` starts both services. The API waits for PostgreSQL to be healthy
before accepting connections. Schema is auto-created by Hibernate on first startup.

---

## 5. Key Design Decisions Summary

| Decision                        | What I chose              | What I rejected           |
|---------------------------------|---------------------------|---------------------------|
| Detection model                 | YOLOv8n (fast, sufficient)| YOLOv8m (slower, marginal gain)|
| Tracking                        | DeepSORT                  | Simple IoU tracker (loses ID on occlusion)|
| Zone mapping                    | OpenCV polygons            | X/Y threshold bands (inaccurate at angles)|
| Timestamp source                | Frame number × (1/fps)    | `datetime.now()` (wrong — script time not clip time)|
| API framework                   | Spring Boot + Java        | FastAPI (not in my stack) |
| Database                        | PostgreSQL                | SQLite (poor concurrency) |
| Batch ingest strategy           | Partial success per event  | All-or-nothing batch      |
| Unique visitor fallback         | Zone-cam observed count   | Report 0 (misleading)     |
| Staff detection                 | Position + colour heuristic| ML classifier (over-engineering)|
