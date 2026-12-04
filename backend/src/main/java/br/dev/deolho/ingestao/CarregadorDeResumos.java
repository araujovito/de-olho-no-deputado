package br.dev.deolho.ingestao;

import br.dev.deolho.regras.ResumosSimples;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A cada subida, deixa a tabela resumo_simples igual ao arquivo versionado. */
@Component
public class CarregadorDeResumos {

    private static final Logger log = LoggerFactory.getLogger(CarregadorDeResumos.class);

    private final JdbcTemplate db;
    private final CacheDeLeitura cache;

    CarregadorDeResumos(JdbcTemplate db, CacheDeLeitura cache) {
        this.db = db;
        this.cache = cache;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void carregarDoArquivo() {
        try (var arquivo = new ClassPathResource("resumos-simples.tsv").getInputStream()) {
            substituir(ResumosSimples.ler(arquivo));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Troca tudo: frase retirada do arquivo some do site na subida seguinte. */
    @Transactional
    public void substituir(Map<Long, String> resumos) {
        db.update("delete from resumo_simples");
        db.batchUpdate("insert into resumo_simples (proposicao_id, texto) values (?, ?)",
                resumos.entrySet().stream().map(e -> new Object[] {e.getKey(), e.getValue()}).toList());
        cache.votacoesMudaram();
        log.info("Resumos em linguagem simples carregados: {}", resumos.size());
    }
}
