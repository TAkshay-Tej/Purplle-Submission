package com.example.storeintelligence.controller;

import com.example.storeintelligence.model.IngestRequest;
import com.example.storeintelligence.model.IngestResponse;
import com.example.storeintelligence.model.MetricsResponse;
import com.example.storeintelligence.model.FunnelResponse;
import com.example.storeintelligence.model.HeatmapResponse;
import com.example.storeintelligence.model.AnomaliesResponse;
import com.example.storeintelligence.model.HealthResponse;
import com.example.storeintelligence.service.IngestionService;
import com.example.storeintelligence.service.MetricsService;
import com.example.storeintelligence.service.FunnelService;
import com.example.storeintelligence.service.HeatmapService;
import com.example.storeintelligence.service.AnomalyService;
import com.example.storeintelligence.service.HealthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class StoreController {

    private static final Logger log = LoggerFactory.getLogger(StoreController.class);

    private final IngestionService ingestionService;
    private final MetricsService   metricsService;
    private final FunnelService    funnelService;
    private final HeatmapService   heatmapService;
    private final AnomalyService   anomalyService;
    private final HealthService    healthService;

    // ── POST /events/ingest ───────────────────────────────────────────────────
    @PostMapping("/events/ingest")
    public ResponseEntity<IngestResponse> ingest(@Valid @RequestBody IngestRequest request) {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        IngestResponse response = ingestionService.ingest(request);

        log.info("trace_id={} endpoint=POST:/events/ingest event_count={} accepted={} latency_ms={}",
                traceId, request.getEvents().size(), response.getAccepted(),
                System.currentTimeMillis() - start);

        MDC.clear();
        return ResponseEntity.ok(response);
    }

    // ── GET /stores/{id}/metrics ──────────────────────────────────────────────
    @GetMapping("/stores/{storeId}/metrics")
    public ResponseEntity<MetricsResponse> metrics(@PathVariable String storeId) {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        MetricsResponse response = metricsService.getMetrics(storeId);

        log.info("trace_id={} store_id={} endpoint=GET:/stores/metrics latency_ms={}",
                traceId, storeId, System.currentTimeMillis() - start);

        MDC.clear();
        return ResponseEntity.ok(response);
    }

    // ── GET /stores/{id}/funnel ───────────────────────────────────────────────
    @GetMapping("/stores/{storeId}/funnel")
    public ResponseEntity<FunnelResponse> funnel(@PathVariable String storeId) {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        FunnelResponse response = funnelService.getFunnel(storeId);

        log.info("trace_id={} store_id={} endpoint=GET:/stores/funnel latency_ms={}",
                traceId, storeId, System.currentTimeMillis() - start);

        MDC.clear();
        return ResponseEntity.ok(response);
    }

    // ── GET /stores/{id}/heatmap ──────────────────────────────────────────────
    @GetMapping("/stores/{storeId}/heatmap")
    public ResponseEntity<HeatmapResponse> heatmap(@PathVariable String storeId) {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        HeatmapResponse response = heatmapService.getHeatmap(storeId);

        log.info("trace_id={} store_id={} endpoint=GET:/stores/heatmap latency_ms={}",
                traceId, storeId, System.currentTimeMillis() - start);

        MDC.clear();
        return ResponseEntity.ok(response);
    }

    // ── GET /stores/{id}/anomalies ────────────────────────────────────────────
    @GetMapping("/stores/{storeId}/anomalies")
    public ResponseEntity<AnomaliesResponse> anomalies(@PathVariable String storeId) {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        AnomaliesResponse response = anomalyService.getAnomalies(storeId);

        log.info("trace_id={} store_id={} endpoint=GET:/stores/anomalies latency_ms={}",
                traceId, storeId, System.currentTimeMillis() - start);

        MDC.clear();
        return ResponseEntity.ok(response);
    }

    // ── GET /health ───────────────────────────────────────────────────────────
    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        long start    = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString();
        MDC.put("trace_id", traceId);

        HealthResponse response = healthService.getHealth();

        log.info("trace_id={} endpoint=GET:/health status={} latency_ms={}",
                traceId, response.getStatus(), System.currentTimeMillis() - start);

        MDC.clear();
        // Return 200 even when DEGRADED — lets on-call engineer read the body
        return ResponseEntity.ok(response);
    }
}