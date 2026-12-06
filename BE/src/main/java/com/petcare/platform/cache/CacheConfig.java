package com.petcare.platform.cache;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Nạp {@code app.cache.*} (docs/adr/0173). Bean cache là {@link RedisVersionedCache} hoặc {@link PassThroughVersionedCache}. */
@Configuration
@EnableConfigurationProperties(CacheProperties.class)
public class CacheConfig {
}
