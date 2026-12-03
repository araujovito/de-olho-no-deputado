package br.dev.deolho.ingestao;

import br.dev.deolho.config.Propriedades;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class Agendador {

    private static final Logger log = LoggerFactory.getLogger(Agendador.class);

    private final Planejador planejador;
    private final JdbcTemplate db;
    private final TaskExecutor executor;
    private final Propriedades p;

    Agendador(Planejador planejador, JdbcTemplate db,
              @Qualifier("applicationTaskExecutor") TaskExecutor executor, Propriedades p) {
        this.planejador = planejador;
        this.db = db;
        this.executor = executor;
        this.p = p;
    }

    /** Todo dia de madrugada, horario de Brasilia: os arquivos da Camara sao atualizados por volta das 3h. */
    @Scheduled(cron = "${deolho.ingestao.cron}", zone = "America/Sao_Paulo")
    void diaria() {
        if (!p.ingestao().habilitada()) {
            return;
        }
        try {
            planejador.sincronizarRecentes("agendada");
        } catch (RuntimeException e) {
            // Sem relancar: amanha tem outra. O site mostra a data da ultima atualizacao que deu certo.
            log.error("Sincronizacao diaria falhou", e);
        }
    }

    /** Banco vazio na subida (primeiro "docker compose up"): carrega a legislatura inteira sem pedir nada. */
    @EventListener(ApplicationReadyEvent.class)
    void cargaInicial() {
        if (!p.ingestao().habilitada() || !p.ingestao().cargaInicial()) {
            return;
        }
        if (db.queryForObject("select count(*) from deputado", Integer.class) > 0) {
            return;
        }
        executor.execute(() -> {
            try {
                planejador.sincronizarTudo("carga inicial");
            } catch (RuntimeException e) {
                log.error("Carga inicial falhou", e);
            }
        });
    }
}
