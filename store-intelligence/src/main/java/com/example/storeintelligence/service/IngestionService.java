package com.example.storeintelligence.service;

import com.example.storeintelligence.model.EventError;
import com.example.storeintelligence.model.EventPayload;
import com.example.storeintelligence.model.IngestRequest;
import com.example.storeintelligence.model.IngestResponse;
import com.example.storeintelligence.model.MetadataPayload;
import com.example.storeintelligence.model.StoreEvent;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private static final Set<String> VALID_EVENT_TYPES = Set.of(
            "ENTRY", "EXIT", "ZONE_ENTER", "ZONE_EXIT", "ZONE_DWELL",
            "BILLING_QUEUE_JOIN", "BILLING_QUEUE_ABANDON", "REENTRY"
    );

    private static final Set<String> ZONE_REQUIRED_TYPES = Set.of(
            "ZONE_ENTER", "ZONE_EXIT", "ZONE_DWELL",
            "BILLING_QUEUE_JOIN", "BILLING_QUEUE_ABANDON"
    );

    private final EventRepository repo;

    @Transactional
    public IngestResponse ingest(IngestRequest request) {
        int accepted   = 0;
        int rejected   = 0;
        int duplicates = 0;
        List<EventError> errors = new ArrayList<>();

        for (EventPayload payload : request.getEvents()) {

            // Validate
            String err = validate(payload);
            if (err != null) {
                errors.add(new EventError(payload.getEventId(), err));
                rejected++;
                continue;
            }

            // Idempotency — skip if already stored
            if (repo.existsByEventId(payload.getEventId())) {
                duplicates++;
                log.debug("Duplicate skipped: {}", payload.getEventId());
                continue;
            }

            // Build entity
            MetadataPayload meta = payload.getMetadata();
            StoreEvent entity = StoreEvent.builder()
                    .eventId    (payload.getEventId())
                    .storeId    (payload.getStoreId())
                    .cameraId   (payload.getCameraId())
                    .visitorId  (payload.getVisitorId())
                    .eventType  (payload.getEventType())
                    .timestamp  (payload.getTimestamp())
                    .zoneId     (payload.getZoneId())
                    .dwellMs    (payload.getDwellMs())
                    .isStaff    (payload.isStaff())
                    .confidence (payload.getConfidence())
                    .queueDepth (meta != null ? meta.getQueueDepth() : null)
                    .skuZone    (meta != null ? meta.getSkuZone()    : null)
                    .sessionSeq (meta != null ? meta.getSessionSeq() : 0)
                    .ingestedAt (Instant.now())
                    .build();

            repo.save(entity);
            accepted++;
        }

        log.info("Ingest done — accepted={} rejected={} duplicates={}", accepted, rejected, duplicates);
        return IngestResponse.builder()
                .accepted  (accepted)
                .rejected  (rejected)
                .duplicates(duplicates)
                .errors    (errors)
                .build();
    }

    private String validate(EventPayload p) {
        if (p.getEventId()   == null || p.getEventId().isBlank())   return "event_id is blank";
        if (p.getStoreId()   == null || p.getStoreId().isBlank())   return "store_id is blank";
        if (p.getCameraId()  == null || p.getCameraId().isBlank())  return "camera_id is blank";
        if (p.getVisitorId() == null || p.getVisitorId().isBlank()) return "visitor_id is blank";
        if (p.getTimestamp() == null)                                return "timestamp is required";
        if (!VALID_EVENT_TYPES.contains(p.getEventType()))          return "unknown event_type: " + p.getEventType();
        if (p.getConfidence() < 0.0 || p.getConfidence() > 1.0)    return "confidence must be 0.0–1.0";
        if (p.getDwellMs() < 0)                                     return "dwell_ms must be >= 0";
        if (ZONE_REQUIRED_TYPES.contains(p.getEventType())
                && (p.getZoneId() == null || p.getZoneId().isBlank())) {
            return "zone_id required for " + p.getEventType();
        }
        return null;
    }
}