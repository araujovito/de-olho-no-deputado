package br.dev.deolho.ingestao;

import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.stereotype.Component;

/** Nomes dos caches e a regra de quando cada um e invalidado. */
@Component
public class CacheDeLeitura {

    /** Chave sempre comeca com o id do deputado: "123:2026:11". */
    public static final String PERFIL = "perfil";

    /** Tudo que soma a bancada inteira: ranking, medias, comparacao. */
    public static final String BANCADA = "bancada";

    public static final String VOTACOES = "votacoes";

    private final CacheManager caches;

    CacheDeLeitura(CacheManager caches) {
        this.caches = caches;
    }

    /**
     * Um deputado mudou: cai o perfil dele (e so o dele) e tudo que soma a bancada, porque
     * o ranking e a media dependem de cada um.
     */
    public void deputadoMudou(long deputadoId) {
        var perfil = caches.getCache(PERFIL);
        if (perfil instanceof RedisCache redis) {
            redis.clear(deputadoId + ":*");
        } else if (perfil != null) {
            perfil.clear();
        }
        limpar(BANCADA);
    }

    public void bancadaMudou() {
        limpar(PERFIL);
        limpar(BANCADA);
        limpar(VOTACOES);
    }

    public void votacoesMudaram() {
        limpar(VOTACOES);
        limpar(PERFIL);
    }

    private void limpar(String nome) {
        var cache = caches.getCache(nome);
        if (cache != null) {
            cache.clear();
        }
    }
}
