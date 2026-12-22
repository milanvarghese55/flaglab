package dev.flaglab.engine;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HashBucketingEngineTest {

    private final HashBucketingEngine engine = new HashBucketingEngine();

    @Test
    void assignmentIsDeterministic() {
        for (int i = 0; i < 1000; i++) {
            String userId = "user-" + i;
            int first = engine.variantBucket("checkout", "v1", userId);
            int second = engine.variantBucket("checkout", "v1", userId);
            assertEquals(first, second);
            assertTrue(first >= 0 && first < HashBucketingEngine.BUCKET_COUNT);
        }
    }

    @Test
    void bucketsAreApproximatelyUniformAcross100kUsers() {
        int users = 100_000;
        int bins = 10;
        int[] counts = new int[bins];
        for (int i = 0; i < users; i++) {
            int bucket = engine.variantBucket("uniformity-exp", "salt-a", "user-" + i);
            counts[bucket / 1000]++;
        }
        double expected = users / (double) bins;
        double chiSquare = 0;
        for (int count : counts) {
            double delta = count - expected;
            chiSquare += (delta * delta) / expected;
        }
        // df=9, critical value at p=0.001 is ~27.88. A healthy hash should land well below that.
        assertTrue(chiSquare < 27.88, "chi-square=" + chiSquare);
    }

    @Test
    void increasingRolloutIsMonotonic() {
        String key = "rollout-exp";
        String salt = "s1";
        Set<String> includedAt10 = new HashSet<>();
        Set<String> includedAt25 = new HashSet<>();
        Set<String> includedAt50 = new HashSet<>();
        for (int i = 0; i < 20_000; i++) {
            String userId = "user-" + i;
            if (engine.inRollout(key, salt, userId, 1000)) {
                includedAt10.add(userId);
            }
            if (engine.inRollout(key, salt, userId, 2500)) {
                includedAt25.add(userId);
            }
            if (engine.inRollout(key, salt, userId, 5000)) {
                includedAt50.add(userId);
            }
        }
        assertTrue(includedAt25.containsAll(includedAt10));
        assertTrue(includedAt50.containsAll(includedAt25));
        assertFalse(includedAt10.isEmpty());
        assertTrue(includedAt50.size() > includedAt10.size());
    }

    @Test
    void differentExperimentsProduceOrthogonalAssignments() {
        int users = 100_000;
        int[][] table = new int[2][2];
        for (int i = 0; i < users; i++) {
            String userId = "user-" + i;
            int a = engine.variantBucket("exp-alpha", "salt", userId) < 5000 ? 0 : 1;
            int b = engine.variantBucket("exp-beta", "salt", userId) < 5000 ? 0 : 1;
            table[a][b]++;
        }
        double chiSquare = 0;
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 2; c++) {
                double expected = users / 4.0;
                double delta = table[r][c] - expected;
                chiSquare += (delta * delta) / expected;
            }
        }
        // Independence: df=1, p=0.001 critical ~10.83
        assertTrue(chiSquare < 10.83, "orthogonality chi-square=" + chiSquare);
    }

    @Test
    void changingSaltRerandomizesMostUsers() {
        int changed = 0;
        int users = 10_000;
        for (int i = 0; i < users; i++) {
            String userId = "user-" + i;
            int a = engine.variantBucket("exp", "salt-1", userId) < 5000 ? 0 : 1;
            int b = engine.variantBucket("exp", "salt-2", userId) < 5000 ? 0 : 1;
            if (a != b) {
                changed++;
            }
        }
        assertTrue(changed > 4000 && changed < 6000, "changed=" + changed);
    }

    @Test
    void weightedSelectionHonorsSplits() {
        Map<String, Integer> counts = new HashMap<>();
        var variants = java.util.List.of(
                new HashBucketingEngine.WeightedVariant("control", 7000),
                new HashBucketingEngine.WeightedVariant("treatment", 3000)
        );
        int users = 50_000;
        for (int i = 0; i < users; i++) {
            int bucket = engine.variantBucket("weights", "s", "user-" + i);
            String selected = engine.selectVariant(bucket, variants);
            counts.merge(selected, 1, Integer::sum);
        }
        double controlShare = counts.get("control") / (double) users;
        assertTrue(controlShare > 0.68 && controlShare < 0.72, "controlShare=" + controlShare);
    }
}
