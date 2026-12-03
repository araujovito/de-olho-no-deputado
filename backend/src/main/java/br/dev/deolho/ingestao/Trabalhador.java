package br.dev.deolho.ingestao;

import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.SincronizacaoRepo;
import br.dev.deolho.ingestao.FilaIngestao.Entrega;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Consome a fila, uma tarefa por vez.
 *
 * <p>Uma por vez de proposito: o gargalo e a API da Camara, e duas tarefas em paralelo so
 * dobrariam a pressao sobre ela.
 */
@Component
public class Trabalhador {

    private static final Logger log = LoggerFactory.getLogger(Trabalhador.class);

    private final FilaIngestao fila;
    private final ImportadorDespesas despesas;
    private final ImportadorVotacoes votacoes;
    private final ImportadorProposicoes proposicoes;
    private final SincronizacaoRepo sincronizacoes;
    private final boolean habilitado;

    Trabalhador(FilaIngestao fila, ImportadorDespesas despesas, ImportadorVotacoes votacoes,
                ImportadorProposicoes proposicoes, SincronizacaoRepo sincronizacoes, Propriedades p) {
        this.fila = fila;
        this.despesas = despesas;
        this.votacoes = votacoes;
        this.proposicoes = proposicoes;
        this.sincronizacoes = sincronizacoes;
        this.habilitado = p.ingestao().habilitada();
    }

    @Scheduled(fixedDelayString = "${deolho.ingestao.pausa-do-trabalhador:1000}")
    void consumir() {
        if (!habilitado) {
            return;
        }
        try {
            List<Entrega> entregas;
            do {
                entregas = fila.receber(5);
                entregas.forEach(this::processar);
            } while (!entregas.isEmpty());
        } catch (RuntimeException e) {
            // Fila fora do ar: o proximo ciclo tenta de novo. O site segue servindo o que ja tem.
            log.warn("Fila de ingestao indisponivel: {}", e.toString());
        }
    }

    /** Visivel para os testes consumirem a fila sem esperar o agendador. */
    public void processar(Entrega entrega) {
        var tarefa = entrega.tarefa();
        try {
            var resultado = executar(tarefa);
            fila.confirmar(entrega);
            sincronizacoes.tarefaConcluida(tarefa.sincronizacaoId(), resultado.novos(), resultado.alterados());
        } catch (RuntimeException e) {
            if (entrega.vezesEntregue() >= FilaIngestao.MAXIMO_DE_ENTREGAS) {
                log.error("Tarefa descartada apos {} tentativas: {}", entrega.vezesEntregue(), tarefa, e);
                fila.descartar(entrega);
                sincronizacoes.tarefaDescartada(tarefa.sincronizacaoId(), tarefa + ": " + e);
            } else {
                // Sem confirmar: a mensagem reaparece sozinha depois do tempo de visibilidade.
                log.warn("Tarefa falhou (entrega {}), volta para a fila: {} - {}", entrega.vezesEntregue(), tarefa, e.toString());
                sincronizacoes.registrarErro(tarefa.sincronizacaoId(), tarefa + ": " + e);
            }
        }
    }

    private Resultado executar(Tarefa tarefa) {
        return switch (tarefa.tipo()) {
            case DESPESAS -> despesas.importar(tarefa.deputadoId(), tarefa.ano(), tarefa.mes());
            case VOTACOES -> votacoes.importar(tarefa.ano());
            case PROPOSICOES -> proposicoes.importar(tarefa.ano());
        };
    }
}
