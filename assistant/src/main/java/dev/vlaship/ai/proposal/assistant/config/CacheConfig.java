package dev.vlaship.ai.proposal.assistant.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@EnableCaching
@Configuration
public class CacheConfig {

    public static final String WEB_SEARCH_CACHE = "webSearch";
    public static final String MARKET_SNAPSHOT_CACHE = "marketSnapshot";

    @Bean
    CacheManager cacheManager() {
        var manager = new CaffeineCacheManager(WEB_SEARCH_CACHE, MARKET_SNAPSHOT_CACHE);
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(10, TimeUnit.MINUTES));
        return manager;
    }
}
