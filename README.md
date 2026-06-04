# 📊 Apex Retail Store Intelligence System

An end-to-end multi-store retail analytics platform that transforms raw CCTV footage into real-time store intelligence. The system combines a Python-based computer vision pipeline with a Spring Boot analytics engine to track customer journeys, compute conversion funnels, detect operational anomalies, and serve live store metrics via REST APIs.

Designed for production-grade simulation of offline retail analytics across multiple store locations (STORE_BLR_002, STORE_HYD_001).

## 🏗️ System Architecture

```
Purplle-Submission/
├── pipeline/                  # Python CV + Event Streaming Layer
│   ├── detect.py              # YOLOv8 + tracking engine
│   ├── tracker.py             # DeepSORT abstraction layer
│   ├── emit.py                # Event schema + HTTP dispatcher
│   ├── live_dashboard.py      # Real-time terminal dashboard
│   ├── upload_events.py       # Batch event uploader
│   ├── store.json             # Zone + camera metadata schema
│   ├── get_polygon.py         # ROI annotation tool
│   ├── DESIGN.md              # Architecture + AI-assisted decisions
│   └── CHOICES.md             # Model + schema rationale
│
└── springboot/               # Analytics & API Layer
    ├── src/
    │   ├── main/java/.../controller/StoreController.java
    │   └── test/java/.../IngestAndMetricsTest.java
    ├── pom.xml
    ├── Dockerfile
    └── docker-compose.yml
```

## ⚙️ Tech Stack

- **Computer Vision:** YOLOv8, DeepSORT  
- **Backend:** Java Spring Boot 3.2  
- **Streaming:** REST-based event pipeline  
- **Database:** PostgreSQL (Dockerized)  
- **Visualization:** Terminal live dashboard (Rich / CLI UI)  
- **Python Stack:** OpenCV, NumPy, Ultralytics, Requests  

## 🚀 Quick Start

### 1. Prerequisites
- Java 17+
- Python 3.10+
- Docker + Docker Compose
- Maven

### 2. Install Python Dependencies

```bash
cd pipeline
pip install ultralytics deep-sort-realtime requests rich opencv-python numpy
```

### 3. Dataset Setup

Place CCTV clips in the following structure:

```
pipeline/clips/
├── Store 1/
│   ├── CAM 1 - zone.mp4
│   ├── CAM 2 - zone.mp4
│   ├── CAM 3 - entry.mp4
│   └── CAM 5 - billing.mp4
│
└── Store 2/
    ├── entry 1.mp4
    ├── entry 2.mp4
    ├── zone.mp4
    └── billing_area.mp4
```

## ▶️ Running the System

### Step 1 — Start Analytics Server

```bash
cd springboot
./mvnw spring-boot:run
```

Runs API at: http://localhost:8080

### Step 2 — Launch Live Dashboard

```bash
cd pipeline
python live_dashboard.py
```

Displays real-time:
- visitor count  
- queue depth  
- conversion metrics  

### Step 3 — Run Detection Pipeline

```bash
cd pipeline
run.bat
```

This will:
- Process CCTV clips frame-by-frame  
- Detect and track customers  
- Assign visitor sessions  
- Emit structured events to backend  

## 📡 Event Streaming

Each detection produces a structured event:

```json
{
  "event_id": "uuid-v4",
  "store_id": "STORE_BLR_002",
  "camera_id": "CAM_ENTRY_01",
  "visitor_id": "VIS_c8a2f1",
  "event_type": "ZONE_DWELL",
  "timestamp": "2026-03-03T14:22:10Z",
  "zone_id": "SKINCARE",
  "dwell_ms": 8400,
  "is_staff": false,
  "confidence": 0.91,
  "metadata": {
    "queue_depth": null,
    "sku_zone": "MOISTURISER",
    "session_seq": 5
  }
}
```

## 📊 Core API Endpoints

**Health Check**
```
GET /health
```

**Store Metrics**
```
GET /stores/{store_id}/metrics
```

Returns:
- unique visitors  
- conversion rate  
- dwell time per zone  
- queue depth  
- abandonment rate  

**Funnel Analytics**
```
GET /stores/{store_id}/funnel
```

Tracks:
Entry → Zone → Billing → Purchase conversion

**Heatmap**
```
GET /stores/{store_id}/heatmap
```

Zone attention + dwell intensity map

**Anomaly Detection**
```
GET /stores/{store_id}/anomalies
```

Detects:
- queue spikes  
- conversion drops  
- dead zones  
- stale feeds  

## 🔒 Engineering Guarantees

- ✔ Idempotent Event Processing: Each event has a unique event_id. Duplicate events are ignored safely.  
- ✔ Anti-Thrashing Logic: 3-second cooldown prevents jitter-based duplicate detections.  
- ✔ Staff Filtering: Staff excluded from customer analytics.  
- ✔ Cross-Camera Deduplication: Same visitor tracked across multiple cameras.  
- ✔ Fault Tolerance: Handles zero-traffic and empty-store periods safely.  

## 📈 Business Objective

🎯 North Star Metric: Offline Store Conversion Rate

```
conversion_rate = purchases / unique visitors per session window
```

Every system component improves either:
- detection accuracy  
- session integrity  
- analytics correctness  

## 🧪 Production Readiness

- Dockerized system (`docker-compose up`)  
- Structured logging with trace_id  
- 70% test coverage  
- Graceful degradation (503 on DB failure)  
- Idempotent ingestion API  
- Real-time metrics computation  

## 🎯 Bonus Feature (Live Dashboard)

A live terminal dashboard shows:
- real-time visitor flow  
- queue buildup  
- conversion rate updates  
- store-level metrics streaming  

## 📌 Key Design Principles

- Edge-first CV processing  
- Event-driven architecture  
- Session-based analytics (not raw event counts)  
- Re-ID consistency over frame-level detection  
- Production-safe API design  
