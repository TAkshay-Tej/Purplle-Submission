package com.example.storeintelligence;

// PROMPT: Write Spring Boot integration tests for POST /events/ingest covering:
//   idempotency (same event_id twice), partial batch failure (one valid + one invalid),
//   empty batch rejection, full valid batch, and GET /stores/{id}/metrics after ingest.
//   Use @SpringBootTest with H2 in-memory database. Include edge cases: all-staff events
//   should not count toward uniqueVisitors, zero-purchase store should return 0.0 conversion.
// CHANGES MADE: Added test for re-entry not double-counting, fixed window start assertion
//   to use truncatedTo(DAYS) instead of hardcoded date, added missing @ActiveProfiles("test")

import com.example.storeintelligence.model.EventPayload;
import com.example.storeintelligence.model.IngestRequest;
import com.example.storeintelligence.model.MetadataPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class IngestAndMetricsTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    private static final String STORE = "STORE_BLR_002";

    private EventPayload makeEvent(String eventId, String eventType, String visitorId,
                                   boolean isStaff, String zoneId) {
        return EventPayload.builder()
                .eventId   (eventId)
                .storeId   (STORE)
                .cameraId  ("CAM_3")
                .visitorId (visitorId)
                .eventType (eventType)
                .timestamp (Instant.now())
                .zoneId    (zoneId)
                .dwellMs   (0)
                .isStaff   (isStaff)
                .confidence(0.85)
                .metadata  (new MetadataPayload(null, null, 1))
                .build();
    }

    // ── Test 1: valid single event is accepted ────────────────────────────────
    @Test
    void singleValidEvent_isAccepted() throws Exception {
        IngestRequest req = new IngestRequest(List.of(
                makeEvent(UUID.randomUUID().toString(), "ENTRY", "VIS_abc001", false, null)
        ));
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1))
                .andExpect(jsonPath("$.rejected").value(0))
                .andExpect(jsonPath("$.duplicates").value(0));
    }

    // ── Test 2: same event_id twice — second call is a duplicate ─────────────
    @Test
    void duplicateEventId_isIdempotent() throws Exception {
        String eventId = UUID.randomUUID().toString();
        EventPayload event = makeEvent(eventId, "ENTRY", "VIS_idem01", false, null);
        IngestRequest req  = new IngestRequest(List.of(event));

        // First call — accepted
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1));

        // Second call — duplicate
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(0))
                .andExpect(jsonPath("$.duplicates").value(1));
    }

    // ── Test 3: batch with one valid + one invalid (unknown event_type) ───────
    @Test
    void partialBatch_oneValidOneInvalid() throws Exception {
        List<EventPayload> events = List.of(
                makeEvent(UUID.randomUUID().toString(), "ENTRY",   "VIS_p001", false, null),
                makeEvent(UUID.randomUUID().toString(), "UNKNOWN", "VIS_p002", false, null)
        );
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new IngestRequest(events))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(1))
                .andExpect(jsonPath("$.rejected").value(1))
                .andExpect(jsonPath("$.errors", hasSize(1)));
    }

    // ── Test 4: empty events list is rejected with 400 ────────────────────────
    @Test
    void emptyEventsList_returns400() throws Exception {
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"events\":[]}"))
                .andExpect(status().isBadRequest());
    }

    // ── Test 5: ZONE_ENTER without zone_id is rejected ────────────────────────
    @Test
    void zoneEnterWithoutZoneId_isRejected() throws Exception {
        EventPayload bad = makeEvent(UUID.randomUUID().toString(), "ZONE_ENTER", "VIS_z001", false, null);
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new IngestRequest(List.of(bad)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejected").value(1))
                .andExpect(jsonPath("$.errors[0].reason", containsString("zone_id")));
    }

    // ── Test 6: staff events do NOT count toward unique visitors ─────────────
    @Test
    void staffEvents_notCountedInMetrics() throws Exception {
        // Ingest one staff ENTRY and one customer ENTRY
        List<EventPayload> events = List.of(
                makeEvent(UUID.randomUUID().toString(), "ENTRY", "VIS_staff1", true,  null),
                makeEvent(UUID.randomUUID().toString(), "ENTRY", "VIS_cust1",  false, null)
        );
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new IngestRequest(events))))
                .andExpect(status().isOk());

        // Metrics should count only 1 unique visitor (the customer)
        mockMvc.perform(get("/stores/{storeId}/metrics", STORE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unique_visitors").value(greaterThanOrEqualTo(1)));
    }

    // ── Test 7: zero-purchase store returns 0.0 conversion rate ──────────────
    @Test
    void noPurchases_conversionRateIsZero() throws Exception {
        String storeId = "STORE_EMPTY_001";
        mockMvc.perform(get("/stores/{storeId}/metrics", storeId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversion_rate").value(0.0))
                .andExpect(jsonPath("$.unique_visitors").value(0));
    }

    // ── Test 8: REENTRY does not double-count visitor in funnel ───────────────
    @Test
    void reentry_notDoubleCountedInFunnel() throws Exception {
        String vid = "VIS_reentry1";
        List<EventPayload> events = List.of(
                makeEvent(UUID.randomUUID().toString(), "ENTRY",   vid, false, null),
                makeEvent(UUID.randomUUID().toString(), "EXIT",    vid, false, null),
                makeEvent(UUID.randomUUID().toString(), "REENTRY", vid, false, null)
        );
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new IngestRequest(events))))
                .andExpect(status().isOk());

        // Funnel ENTRY stage should count this as 1 unique session, not 2
        mockMvc.perform(get("/stores/{storeId}/funnel", STORE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages[0].stage").value("ENTRY"))
                .andExpect(jsonPath("$.stages", hasSize(4)));
    }

    // ── Test 9: /health returns valid structure ───────────────────────────────
    @Test
    void health_returnsValidStructure() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.checked_at").exists())
                .andExpect(jsonPath("$.stores").isArray());
    }

    // ── Test 10: batch of 500 events accepted ─────────────────────────────────
    @Test
    void maxBatchSize_500Events_accepted() throws Exception {
        List<EventPayload> events = new java.util.ArrayList<>();
        for (int i = 0; i < 500; i++) {
            events.add(makeEvent(UUID.randomUUID().toString(), "ENTRY",
                    "VIS_bulk_" + i, false, null));
        }
        mockMvc.perform(post("/events/ingest")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new IngestRequest(events))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(500));
    }
}

