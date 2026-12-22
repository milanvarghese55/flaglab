package dev.flaglab.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.flaglab.service.EventIngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles("test")
class FlagLabIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    EventIngestionService eventIngestionService;

    @Test
    void flywayCreatesCoreTables() {
        Integer experiments = jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables where table_name = 'experiments'", Integer.class);
        Integer exposures = jdbcTemplate.queryForObject(
                "select count(*) from information_schema.tables where table_name = 'exposure_events'", Integer.class);
        assertThat(experiments).isEqualTo(1);
        assertThat(exposures).isEqualTo(1);
    }

    @Test
    void experimentLifecycleEvaluationIngestionAndResults() throws Exception {
        String key = "checkout-redesign";
        mockMvc.perform(post("/api/v1/experiments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Actor", "it-suite")
                        .content(experimentJson(key, 100)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.key").value(key));

        mockMvc.perform(get("/api/v1/flags/" + key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants.length()").value(2));

        mockMvc.perform(post("/api/v1/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"experimentKey":"%s","userId":"user-1","attributes":{"country":"US"}}
                                """.formatted(key)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("NOT_RUNNING"))
                .andExpect(jsonPath("$.variant").value("control"));

        mockMvc.perform(post("/api/v1/experiments/" + key + "/start").header("X-Actor", "it-suite"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));

        MvcResult eval = mockMvc.perform(post("/api/v1/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"experimentKey":"%s","userId":"user-1","attributes":{"country":"US","plan":"pro"}}
                                """.formatted(key)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("BUCKETED"))
                .andReturn();
        String variant = objectMapper.readTree(eval.getResponse().getContentAsString()).get("variant").asText();

        mockMvc.perform(post("/api/v1/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"experimentKey":"%s","userId":"user-1","attributes":{"country":"US","plan":"pro"}}
                                """.formatted(key)))
                .andExpect(jsonPath("$.variant").value(variant));

        mockMvc.perform(post("/api/v1/experiments/" + key + "/overrides")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"userId":"forced-user","variantKey":"treatment"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"experimentKey":"%s","userId":"forced-user","attributes":{"country":"US"}}
                                """.formatted(key)))
                .andExpect(jsonPath("$.reason").value("OVERRIDE"))
                .andExpect(jsonPath("$.variant").value("treatment"));

        mockMvc.perform(post("/api/v1/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"experimentKey":"%s","userId":"user-fr","attributes":{"country":"FR"}}
                                """.formatted(key)))
                .andExpect(jsonPath("$.reason").value("NOT_TARGETED"));

        List<Map<String, Object>> exposures = new ArrayList<>();
        List<Map<String, Object>> conversions = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            String userId = "metric-user-" + i;
            String assigned = i < 20 ? "control" : "treatment";
            exposures.add(Map.of(
                    "eventId", "exp-" + i,
                    "experimentKey", key,
                    "userId", userId,
                    "variantKey", assigned
            ));
            if ((assigned.equals("control") && i < 4) || (assigned.equals("treatment") && i < 28)) {
                conversions.add(Map.of(
                        "eventId", "conv-" + i,
                        "experimentKey", key,
                        "userId", userId,
                        "metricKey", "conversion"
                ));
            }
        }
        // duplicate exposure should be accepted then ignored at insert time
        exposures.add(Map.of(
                "eventId", "exp-0",
                "experimentKey", key,
                "userId", "metric-user-0",
                "variantKey", "control"
        ));

        mockMvc.perform(post("/api/v1/events/exposures/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", exposures))))
                .andExpect(status().isAccepted());
        mockMvc.perform(post("/api/v1/events/conversions/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("events", conversions))))
                .andExpect(status().isAccepted());

        eventIngestionService.flush();

        Integer exposureRows = jdbcTemplate.queryForObject(
                "select count(*) from exposure_events where experiment_key = ?", Integer.class, key);
        assertThat(exposureRows).isEqualTo(40);

        MvcResult results = mockMvc.perform(get("/api/v1/experiments/" + key + "/results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.controlVariant").value("control"))
                .andReturn();
        JsonNode body = objectMapper.readTree(results.getResponse().getContentAsString());
        assertThat(body.get("variants")).hasSize(2);
        assertThat(body.get("srm").get("mismatch").asBoolean()).isFalse();

        mockMvc.perform(post("/api/v1/experiments/" + key + "/pause"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAUSED"));
        mockMvc.perform(post("/api/v1/experiments/" + key + "/resume"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RUNNING"));

        mockMvc.perform(put("/api/v1/experiments/" + key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(experimentJson(key, 50)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rolloutPercentage").value(50.0));

        mockMvc.perform(get("/api/v1/experiments/" + key + "/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").exists());

        mockMvc.perform(get("/api/v1/stats/sample-size")
                        .param("baselineRate", "0.10")
                        .param("mde", "0.02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleSizePerArm").value(3841));

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void rejectsInvalidWeights() throws Exception {
        mockMvc.perform(post("/api/v1/experiments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "bad-weights",
                                  "name": "Bad",
                                  "type": "EXPERIMENT",
                                  "rolloutPercentage": 100,
                                  "variants": [
                                    {"key":"control","name":"Control","weight":40,"control":true},
                                    {"key":"treatment","name":"Treatment","weight":40,"control":false}
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    private static String experimentJson(String key, int rollout) {
        return """
                {
                  "key": "%s",
                  "name": "Checkout redesign",
                  "description": "IT experiment",
                  "type": "EXPERIMENT",
                  "rolloutPercentage": %d,
                  "salt": "it-salt",
                  "variants": [
                    {"key":"control","name":"Control","weight":50,"control":true,"payload":{"cta":"Buy"}},
                    {"key":"treatment","name":"Treatment","weight":50,"control":false,"payload":{"cta":"Buy now"}}
                  ],
                  "targetingRules": [
                    {"attribute":"country","operator":"IN","values":["US","CA"]}
                  ]
                }
                """.formatted(key, rollout);
    }
}
