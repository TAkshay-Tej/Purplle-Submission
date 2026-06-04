## 1. Detection Model Selection

### Options Considered
1. **YOLOv8n (Nano):** Small footprint (~6MB weights), optimized for high frame rates and edge computing deployment.
2. **YOLOv8m (Medium):** Highly accurate object detection, but carries a larger memory footprint and slower inference cycles.
3. **Faster R-CNN:** A robust two-stage detector. It offers high bounding box accuracy but is too computationally heavy for real-time video streams on commodity hardware.
4. **VLMs (Vision Language Models):** Zero-shot object detection via visual prompting.

### AI Suggestion
The AI recommended using **YOLOv8n**. It argued that the application relies heavily on frame-to-frame tracking continuity rather than high-fidelity, fine-grained object classification. The nano variant provides the best performance balance on resource-constrained hardware while accurately filtering pedestrian coordinates.

### Final Decision & Justification
I chose **YOLOv8n**. It processes frames rapidly enough to execute multi-camera feeds sequentially without causing bottleneck pauses in our automation scripts. When paired with DeepSORT tracking, it delivers optimal target-tracking accuracy for retail density metrics.

### VLM Usage Evaluation
A Vision Language Model was leveraged during the planning phase to interpret the retail layouts:
* **Prompt Used:** *"Analyze this retail store layout image and output a clean JSON mapping containing: 1. Entrance locations, 2. Billing counters, 3. Structural shopping zones, and 4. Which camera covers each area."*
* **Evaluation:** The VLM excelled at recognizing spatial relationships and matching architectural zones to camera assignments. However, it cannot extract real-world pixel coordinates from static images. Therefore, I accepted the AI's zone structure insights but used a manual OpenCV callback canvas script (`get_polygon.py`) to map out the exact geometry polygon arrays.

---

## 2. Event Schema Design

### Options Considered

#### Option A: Flat Compact Struct
```json
{
  "visitor_id": "VIS_2f01",
  "event": "ENTRY",
  "time": "11:02:15"
}
Option B: Extended Metadata Domain Schema (Implemented)
JSON
{
  "event_id": "c62b7811-0e7d-419b-bf50-10114099ea63",
  "store_id": "STORE_HYD_001",
  "camera_id": "ZONE",
  "visitor_id": "VIS_3c844c",
  "event_type": "ZONE_ENTER",
  "timestamp": "2026-04-10T11:00:45.123Z",
  "zone_id": "SALES_FLOOR",
  "dwell_ms": 0,
  "is_staff": false,
  "confidence": 0.824,
  "metadata": {
    "queue_depth": null,
    "sku_zone": "GENERAL",
    "session_seq": 2
  }
}
AI Suggestion
The AI recommended choosing Option B. It emphasized including a globally unique event_id, root store_id stamps, and an isolated metadata block to ensure complete tracking extensibility and support backend data processing safely.

Final Decision & Justification
I chose Option B. It natively supports multi-store operations by isolating event signatures directly within a single stream. The explicit event_id field allows the Spring Boot JPA layer to enforce complete request idempotency, silently skipping duplicate rows without crashing the batch transaction. The dedicated metadata object also keeps the schema clean, storing custom fields like checkout queue_depth only when relevant to the context.

3. API Ingestion Architecture Choice
Options Considered
Single Controller + Direct CRUD Repository Mapping: Simple, rapid architecture where the controller executes raw database calls directly.

Layered Domain Architecture (Controller → Service → Repository): Enforces a clean separation of concerns by trapping functional business logic inside an independent service abstraction layer.

AI Suggestion
The AI strongly recommended adopting the Layered Domain Architecture to isolate data parsing logic from the API entry controller, matching enterprise Spring Boot engineering best practices.

Final Decision & Justification
I implemented the Layered Domain Architecture. This division of labor proved critical when handling our complex analytics logic. For example, the controller handles thread-safe MDC trace generation, while the service layer manages multi-stage funnel set intersections, temporal entry fallbacks, and rolling anomaly calculation windows without cross-contaminating components.
