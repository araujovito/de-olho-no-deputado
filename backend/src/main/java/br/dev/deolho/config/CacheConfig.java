package br.dev.deolho.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;

/**
 * Ranking e perfil sao lidos muitas vezes e mudam, no maximo, uma vez por dia.
 *
 * <p>O cache e uma otimizacao, nunca um ponto de falha: se o Redis cair ou devolver um
 * valor que a versao atual nao sabe ler, a consulta segue para o PostgreSQL.
 */
@Configuration
class CacheConfig implements CachingConfigurer {

    /** Sobe a cada mudanca de formato dos DTOs, para nao ler valor antigo depois de um deploy. */
    static final String VERSAO = "v1";

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Bean
    RedisCacheManagerBuilderCustomizer validadeDoCache(Propriedades p) {
        var padrao = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(p.cache().validade())
                .prefixCacheNameWith("deolho:" + VERSAO + ":");
        return builder -> builder.cacheDefaults(padrao);
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache {} indisponivel na leitura de {}: {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache {} indisponivel na escrita de {}: {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache {} indisponivel na remocao de {}: {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache {} indisponivel na limpeza: {}", cache.getName(), e.getMessage());
            }
        };
    }
}
