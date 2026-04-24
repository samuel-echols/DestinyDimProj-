package dd2r.config;

import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;

@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    public CacheManager cacheManager() {
        SimpleCacheManager cacheManager = new SimpleCacheManager();
        cacheManager.setCaches(Arrays.asList(
                new ConcurrentMapCache("itemDefinitions"),
                new ConcurrentMapCache("characterArmor"),
                new ConcurrentMapCache("characterWeapons"),
                new ConcurrentMapCache("vaultItems"),
                new ConcurrentMapCache("vaultWeapons"),
                new ConcurrentMapCache("vaultArmor"),
                new ConcurrentMapCache("vaultItemsList"),
                new ConcurrentMapCache("completeProfile"),  // Single unified profile cache
                new ConcurrentMapCache("rawProfile")        // Raw API response shared by all item methods
        ));
        return cacheManager;
    }
}
