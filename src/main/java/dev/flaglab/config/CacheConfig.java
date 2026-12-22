package dev.flaglab.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class CacheConfig {

    public static final String EXPERIMENT_CACHE = "experiments";

    @Bean
    public CacheManager cacheManager(
            @Value("${flaglab.cache.max-size:10000}") long maxSize,
            @Value("${flaglab.cache.ttl-seconds:300}") long ttlSeconds
    ) {
        CaffeineCacheManager manager = new CaffeineCacheManager(EXPERIMENT_CACHE);
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(Duration.ofSeconds(ttlSeconds))
                .recordStats());
        return manager;
    }
}
