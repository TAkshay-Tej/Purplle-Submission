package com.example.storeintelligence.repository;

import com.example.storeintelligence.model.StoreEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<StoreEvent, String> {

    // Idempotency check
    boolean existsByEventId(String eventId);

    // Latest event per store — used by /health
    Optional<StoreEvent> findTopByStoreIdOrderByTimestampDesc(String storeId);
    // All distinct store IDs — used by /health
    @Query("SELECT DISTINCT e.storeId FROM StoreEvent e")
    List<String> findAllStoreIds();

    // Unique customer visitors (non-staff, ENTRY or REENTRY)
    @Query("""
        SELECT COUNT(DISTINCT e.visitorId) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType IN ('ENTRY','REENTRY')
          AND e.isStaff = false
          AND e.timestamp >= :since
    """)
    long countUniqueVisitors(@Param("storeId") String storeId, @Param("since") Instant since);

    // Visitors who reached billing zone
    @Query("""
        SELECT COUNT(DISTINCT e.visitorId) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.zoneId = 'BILLING'
          AND e.eventType IN ('ZONE_ENTER','BILLING_QUEUE_JOIN')
          AND e.isStaff = false
          AND e.timestamp >= :since
    """)
    long countBillingVisitors(@Param("storeId") String storeId, @Param("since") Instant since);

    // Avg dwell per zone — returns [zone_id, avg_dwell_ms]
    @Query("""
        SELECT e.zoneId, AVG(e.dwellMs) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'ZONE_DWELL'
          AND e.isStaff = false
          AND e.zoneId IS NOT NULL
          AND e.timestamp >= :since
        GROUP BY e.zoneId
    """)
    List<Object[]> avgDwellPerZone(@Param("storeId") String storeId, @Param("since") Instant since);

    // Current queue depth
    @Query("""
        SELECT MAX(e.queueDepth) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'BILLING_QUEUE_JOIN'
          AND e.timestamp >= :since
    """)
    Integer currentQueueDepth(@Param("storeId") String storeId, @Param("since") Instant since);

    // Abandonment count
    @Query("""
        SELECT COUNT(DISTINCT e.visitorId) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'BILLING_QUEUE_ABANDON'
          AND e.timestamp >= :since
    """)
    long countAbandonments(@Param("storeId") String storeId, @Param("since") Instant since);

    // Funnel: entered visitors
    @Query("""
        SELECT DISTINCT e.visitorId FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType IN ('ENTRY','REENTRY')
          AND e.isStaff = false
          AND e.timestamp >= :since
    """)
    List<String> findEnteredVisitors(@Param("storeId") String storeId, @Param("since") Instant since);

    // Funnel: visited a product zone
    @Query("""
        SELECT DISTINCT e.visitorId FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'ZONE_ENTER'
          AND e.zoneId <> 'BILLING'
          AND e.isStaff = false
          AND e.timestamp >= :since
    """)
    List<String> findZoneVisitors(@Param("storeId") String storeId, @Param("since") Instant since);

    // Funnel: reached billing
    @Query("""
        SELECT DISTINCT e.visitorId FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.zoneId = 'BILLING'
          AND e.eventType IN ('ZONE_ENTER','BILLING_QUEUE_JOIN')
          AND e.isStaff = false
          AND e.timestamp >= :since
    """)
    List<String> findBillingVisitors(@Param("storeId") String storeId, @Param("since") Instant since);

    // Heatmap: visit count + avg dwell per zone — returns [zone_id, count, avg_dwell]
    @Query("""
        SELECT e.zoneId, COUNT(DISTINCT e.visitorId), AVG(e.dwellMs)
        FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType IN ('ZONE_ENTER','ZONE_DWELL')
          AND e.isStaff = false
          AND e.zoneId IS NOT NULL
          AND e.timestamp >= :since
        GROUP BY e.zoneId
    """)
    List<Object[]> heatmapData(@Param("storeId") String storeId, @Param("since") Instant since);

    // Anomaly: max queue depth in window
    @Query("""
        SELECT MAX(e.queueDepth) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'BILLING_QUEUE_JOIN'
          AND e.timestamp >= :since
    """)
    Integer maxQueueDepth(@Param("storeId") String storeId, @Param("since") Instant since);

    // Anomaly: last visit time per zone — returns [zone_id, max_timestamp]
    @Query("""
        SELECT e.zoneId, MAX(e.timestamp) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType = 'ZONE_ENTER'
          AND e.isStaff = false
          AND e.zoneId IS NOT NULL
          AND e.timestamp >= :since
        GROUP BY e.zoneId
    """)
    List<Object[]> lastVisitPerZone(@Param("storeId") String storeId, @Param("since") Instant since);

    // Anomaly: 7-day baseline — visitors in a time range
    @Query("""
        SELECT COUNT(DISTINCT e.visitorId) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.eventType IN ('ENTRY','REENTRY')
          AND e.isStaff = false
          AND e.timestamp BETWEEN :from AND :to
    """)
    long countVisitorsBetween(
            @Param("storeId") String storeId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    // Anomaly: 7-day baseline — billing visitors in a time range
    @Query("""
        SELECT COUNT(DISTINCT e.visitorId) FROM StoreEvent e
        WHERE e.storeId = :storeId
          AND e.zoneId = 'BILLING'
          AND e.eventType IN ('ZONE_ENTER','BILLING_QUEUE_JOIN')
          AND e.isStaff = false
          AND e.timestamp BETWEEN :from AND :to
    """)
    long countBillingBetween(
            @Param("storeId") String storeId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );
    @Query("""
    SELECT COUNT(DISTINCT e.visitorId)
    FROM StoreEvent e
    WHERE e.storeId = :storeId
      AND e.isStaff = false
      AND e.timestamp >= :since
""")
    long countSessions(
            @Param("storeId") String storeId,
            @Param("since") Instant since
    );
    @Query("""
    SELECT COUNT(DISTINCT e.visitorId)
    FROM StoreEvent e
    WHERE e.storeId = :storeId
      AND e.isStaff = false
      AND e.timestamp >= :since
""")
    long countAllObservedVisitors(
            @Param("storeId") String storeId,
            @Param("since") Instant since
    );
    @Query("""
    SELECT DISTINCT e.visitorId
    FROM StoreEvent e
    WHERE e.storeId = :storeId
      AND e.isStaff = false
      AND e.timestamp >= :since
""")
    List<String> findAllObservedVisitors(
            @Param("storeId") String storeId,
            @Param("since") Instant since
    );
}