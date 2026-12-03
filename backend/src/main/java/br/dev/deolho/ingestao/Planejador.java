package br.dev.deolho.ingestao;

import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.DeputadoRepo;
import br.dev.deolho.dados.SincronizacaoRepo;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Decide o que precisa ser buscado e enfileira. Nao busca nada alem da lista de deputados. */
@Service
public class Planejador {

    public static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");

    private static final Logger log = LoggerFactory.getLogger(Planejador.class);

    private final ImportadorDeputados importadorDeputados;
    private final DeputadoRepo deputados;
    private final FilaIngestao fila;
    private final SincronizacaoRepo sincronizacoes;
    private final Propriedades p;

    Planejador(ImportadorDeputados importadorDeputados, DeputadoRepo deputados, FilaIngestao fila,
               SincronizacaoRepo sincronizacoes, Propriedades p) {
        this.importadorDeputados = importadorDeputados;
        this.deputados = deputados;
        this.fila = fila;
        this.sincronizacoes = sincronizacoes;
        this.p = p;
    }

    /** Releitura diaria: os ultimos meses, onde ainda entram notas e glosas. */
    public long sincronizarRecentes(String origem) {
        var desde = YearMonth.now(BRASILIA).minusMonths(Math.max(0, p.ingestao().mesesRelidos() - 1));
        return sincronizar(origem, desde);
    }

    /** Carga completa da legislatura. */
    public long sincronizarTudo(String origem) {
        return sincronizar(origem, p.primeiroMes());
    }

    public long sincronizar(String origem, YearMonth desde) {
        var inicio = desde.isBefore(p.primeiroMes()) ? p.primeiroMes() : desde;
        var fim = YearMonth.now(BRASILIA);
        long id = sincronizacoes.abrir(origem);
        try {
            // A lista de deputados vem primeiro e fora da fila: sem ela nao ha o que enfileirar.
            var bancada = importadorDeputados.importar();
            sincronizacoes.somarContagem(id, bancada.novos(), bancada.alterados());

            List<Tarefa> tarefas = new ArrayList<>();
            for (int ano = inicio.getYear(); ano <= fim.getYear(); ano++) {
                tarefas.add(Tarefa.votacoes(ano, id));
                tarefas.add(Tarefa.proposicoes(ano, id));
            }
            for (long deputadoId : deputados.ids()) {
                for (var mes = inicio; !mes.isAfter(fim); mes = mes.plusMonths(1)) {
                    tarefas.add(Tarefa.despesas(deputadoId, mes.getYear(), mes.getMonthValue(), id));
                }
            }
            fila.enviar(tarefas);
            sincronizacoes.definirTotalDeTarefas(id, tarefas.size());
            log.info("Sincronizacao {} ({}): {} tarefas enfileiradas, de {} a {}", id, origem, tarefas.size(), inicio, fim);
            return id;
        } catch (RuntimeException e) {
            sincronizacoes.tarefaDescartada(id, e.toString());
            throw e;
        }
    }
}
