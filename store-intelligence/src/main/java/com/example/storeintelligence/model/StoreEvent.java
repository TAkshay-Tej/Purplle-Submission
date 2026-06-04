package com.example.storeintelligence.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(
        name = "store_events",
        indexes = {
                @Index(name = "idx_store_id",        columnList = "store_id"),
                @Index(name = "idx_visitor_id",       columnList = "visitor_id"),
                @Index(name = "idx_event_type",       columnList = "event_type"),
                @Index(name = "idx_timestamp",        columnList = "timestamp"),
                @Index(name = "idx_store_timestamp",  columnList = "store_id,timestamp")
        }
)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreEvent {

    @Id
    @Column(name = "event_id", nullable = false, unique = true)
    private String eventId;

    @Column(name = "store_id", nullable = false)
    private String storeId;

    @Column(name = "camera_id", nullable = false)
    private String cameraId;

    @Column(name = "visitor_id", nullable = false)
    private String visitorId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "timestamp", nullable = false)
    private Instant timestamp;

    @Column(name = "zone_id")
    private String zoneId;                  // null for ENTRY / EXIT

    @Column(name = "dwell_ms", nullable = false)
    private long dwellMs = 0;

    @Column(name = "is_staff", nullable = false)
    private boolean isStaff = false;

    @Column(name = "confidence", nullable = false)
    private double confidence;

    @Column(name = "queue_depth")
    private Integer queueDepth;

    @Column(name = "sku_zone")
    private String skuZone;

    @Column(name = "session_seq", nullable = false)
    private int sessionSeq = 0;

    @Column(name = "ingested_at", nullable = false)
    private Instant ingestedAt;
}