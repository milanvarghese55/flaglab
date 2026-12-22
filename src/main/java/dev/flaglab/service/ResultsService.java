package dev.flaglab.service;

import dev.flaglab.domain.Experiment;
import dev.flaglab.domain.Variant;
import dev.flaglab.engine.StatisticalEngine;
import dev.flaglab.exception.ApiException;
import dev.flaglab.ingestion.EventIngestionPipeline;
import dev.flaglab.repository.ExperimentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ResultsService {

    private final ExperimentRepository experimentRepository;
    private final JdbcTemplate jdbcTemplate;
    private final StatisticalEngine statisticalEngine;
    private final EventIngestionPipeline pipeline;

    public ResultsService(
            ExperimentRepository experimentRepository,
            JdbcTemplate jdbcTemplate,
            StatisticalEngine statisticalEngine,
            EventIngestionPipeline pipeline
    ) {
        this.experimentRepository = experimentRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.statisticalEngine = statisticalEngine;
        this.pipeline = pipeline;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> results(String experimentKey, String metricKey) {
        pipeline.flush();
        Experiment experiment = experimentRepository.findByExperimentKey(experimentKey)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Experiment not found: " + experimentKey));

        String metric = metricKey == null || metricKey.isBlank() ? "conversion" : metricKey;
        Map<String, long[]> counts = loadCounts(experimentKey, metric);

        Variant control = experiment.getVariants().stream()
                .filter(Variant::isControl)
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Experiment is missing a control variant"));

        long[] controlCounts = counts.getOrDefault(control.getVariantKey(), new long[]{0, 0});
        List<Map<String, Object>> variants = new ArrayList<>();
        long[] observed = new long[experiment.getVariants().size()];
        double[] weights = new double[experiment.getVariants().size()];

        int i = 0;
        for (Variant variant : experiment.getVariants()) {
            long[] pair = counts.getOrDefault(variant.getVariantKey(), new long[]{0, 0});
            long exposures = pair[0];
            long conversions = pair[1];
            observed[i] = exposures;
            weights[i] = variant.getWeightBps();
            i++;

            double rate = exposures == 0 ? 0.0 : conversions / (double) exposures;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("variant", variant.getVariantKey());
            row.put("control", variant.isControl());
            row.put("weight", variant.getWeightBps() / 100.0);
            row.put("exposures", exposures);
            row.put("conversions", conversions);
            row.put("conversionRate", rate);
            if (exposures > 0) {
                StatisticalEngine.ConfidenceInterval wilson = statisticalEngine.wilsonInterval(conversions, exposures, StatisticalEngine.DEFAULT_ALPHA);
                row.put("wilsonCi", Map.of("low", wilson.low(), "high", wilson.high(), "level", wilson.level()));
            }
            if (!variant.isControl() && controlCounts[0] > 0 && exposures > 0) {
                StatisticalEngine.TwoProportionResult test = statisticalEngine.twoProportionZTest(
                        controlCounts[1], controlCounts[0], conversions, exposures);
                row.put("absoluteLift", test.absoluteLift());
                row.put("relativeLift", finiteOrNull(test.relativeLift()));
                row.put("zScore", test.zScore());
                row.put("pValue", test.pValue());
                row.put("significant", test.pValue() < StatisticalEngine.DEFAULT_ALPHA);
                row.put("liftCi", Map.of(
                        "low", test.differenceCi().low(),
                        "high", test.differenceCi().high(),
                        "level", test.differenceCi().level()
                ));
            } else if (!variant.isControl()) {
                row.put("absoluteLift", null);
                row.put("relativeLift", null);
            }
            variants.add(row);
        }

        StatisticalEngine.SrmResult srm = statisticalEngine.sampleRatioMismatch(observed, weights);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("experimentKey", experimentKey);
        body.put("status", experiment.getStatus().name());
        body.put("metricKey", metric);
        body.put("controlVariant", control.getVariantKey());
        body.put("variants", variants);
        body.put("srm", Map.of(
                "chiSquare", srm.chiSquare(),
                "degreesOfFreedom", srm.degreesOfFreedom(),
                "pValue", srm.pValue(),
                "mismatch", srm.mismatch(),
                "expectedCounts", srm.expectedCounts()
        ));
        return body;
    }

    private Map<String, long[]> loadCounts(String experimentKey, String metricKey) {
        String sql = """
                WITH first_exposure AS (
                    SELECT DISTINCT ON (user_id) user_id, variant_key
                    FROM exposure_events
                    WHERE experiment_key = ?
                    ORDER BY user_id, occurred_at ASC, ingested_at ASC
                ),
                converted AS (
                    SELECT DISTINCT user_id
                    FROM conversion_events
                    WHERE experiment_key = ? AND metric_key = ?
                )
                SELECT fe.variant_key,
                       COUNT(*) AS exposures,
                       COUNT(c.user_id) AS conversions
                FROM first_exposure fe
                LEFT JOIN converted c ON c.user_id = fe.user_id
                GROUP BY fe.variant_key
                """;
        Map<String, long[]> counts = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            counts.put(rs.getString("variant_key"), new long[]{rs.getLong("exposures"), rs.getLong("conversions")});
        }, experimentKey, experimentKey, metricKey);
        return counts;
    }

    private static Double finiteOrNull(double value) {
        return Double.isFinite(value) ? value : null;
    }
}
