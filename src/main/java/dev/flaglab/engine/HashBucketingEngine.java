package dev.flaglab.engine;

import org.springframework.stereotype.Component;

/**
 * Deterministic assignment into 10_000 basis-point buckets.
 * Rollout and variant hashes use independent salts so increasing traffic is monotonic
 * and variant splits stay stable as rollout grows.
 */
@Component
public class HashBucketingEngine {

    public static final int BUCKET_COUNT = 10_000;
    private static final int SEED = 0x9747b28c;

    public int rolloutBucket(String experimentKey, String salt, String userId) {
        return bucket(experimentKey, salt, userId, "rollout");
    }

    public int variantBucket(String experimentKey, String salt, String userId) {
        return bucket(experimentKey, salt, userId, "variant");
    }

    public int bucket(String experimentKey, String salt, String userId, String purpose) {
        String material = experimentKey + ":" + purpose + ":" + nullToEmpty(salt) + ":" + userId;
        int hash = MurmurHash3.hash32(material, SEED);
        long unsigned = hash & 0xffffffffL;
        return (int) (unsigned % BUCKET_COUNT);
    }

    public boolean inRollout(String experimentKey, String salt, String userId, int rolloutBps) {
        if (rolloutBps <= 0) {
            return false;
        }
        if (rolloutBps >= BUCKET_COUNT) {
            return true;
        }
        return rolloutBucket(experimentKey, salt, userId) < rolloutBps;
    }

    public String selectVariant(int variantBucket, java.util.List<WeightedVariant> variants) {
        int cursor = 0;
        WeightedVariant last = variants.get(variants.size() - 1);
        for (WeightedVariant variant : variants) {
            cursor += variant.weightBps();
            if (variantBucket < cursor) {
                return variant.key();
            }
        }
        return last.key();
    }

    private static String nullToEmpty(String salt) {
        return salt == null ? "" : salt;
    }

    public record WeightedVariant(String key, int weightBps) {
    }
}
