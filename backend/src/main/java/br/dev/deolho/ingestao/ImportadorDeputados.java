package br.dev.deolho.ingestao;

import br.dev.deolho.camara.CamaraClient;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.DeputadoRepo;
import br.dev.deolho.dados.DeputadoRepo.Deputado;
import br.dev.deolho.regras.PeriodosDeMandato;
import br.dev.deolho.regras.PeriodosDeMandato.Evento;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Importa a bancada: quem esta em exercicio hoje e quem exerceu o mandato em algum momento
 * da legislatura (suplentes que ja sairam, titulares licenciados).
 *
 * <p>Os dois grupos entram na mesma tabela, marcados. Deixar os ex-ocupantes de fora
 * apagaria gastos reais do periodo; mistura-los sem marca faria a bancada parecer ter 57
 * cadeiras em vez de 46.
 */
@Service
public class ImportadorDeputados {

    private final CamaraClient camara;
    private final DeputadoRepo repo;
    private final CacheDeLeitura cache;
    private final Propriedades p;

    ImportadorDeputados(CamaraClient camara, DeputadoRepo repo, CacheDeLeitura cache, Propriedades p) {
        this.camara = camara;
        this.repo = repo;
        this.cache = cache;
        this.p = p;
    }

    public Resultado importar() {
        Set<Long> emExercicio = ids(camara.deputadosEmExercicio(p.uf()));
        if (emExercicio.isEmpty()) {
            // Uma bancada vazia e erro da fonte, nao um fato. Gravar isso marcaria todos como fora do mandato.
            throw new IllegalStateException("A Camara devolveu a bancada de " + p.uf() + " vazia");
        }
        Set<Long> todos = new LinkedHashSet<>(emExercicio);
        todos.addAll(ids(camara.deputadosDaLegislatura(p.uf(), p.legislatura())));

        int novos = 0;
        int alterados = 0;
        for (long id : todos) {
            var detalhe = camara.deputado(id);
            var periodos = PeriodosDeMandato.de(eventos(camara.historico(id)));
            if (repo.salvar(deputado(detalhe, emExercicio.contains(id)), periodos)) {
                novos++;
            } else {
                alterados++;
            }
        }
        cache.bancadaMudou();
        return new Resultado(novos, alterados);
    }

    private static Set<Long> ids(List<JsonNode> lista) {
        return lista.stream().map(n -> n.path("id").asLong()).filter(id -> id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Deputado deputado(JsonNode n, boolean emExercicio) {
        var status = n.path("ultimoStatus");
        return new Deputado(
                n.path("id").asLong(),
                texto(status, "nomeEleitoral", texto(status, "nome", n.path("nomeCivil").asText())),
                texto(n, "nomeCivil", null),
                texto(status, "siglaPartido", null),
                texto(status, "siglaUf", p.uf()),
                texto(status, "urlFoto", null),
                texto(status, "email", null),
                texto(status, "situacao", null),
                texto(status, "condicaoEleitoral", null),
                emExercicio);
    }

    private List<Evento> eventos(List<JsonNode> historico) {
        return historico.stream()
                .filter(e -> e.path("idLegislatura").asInt() == p.legislatura())
                .filter(e -> !e.path("dataHora").asText("").isBlank())
                .map(e -> new Evento(LocalDateTime.parse(e.path("dataHora").asText()),
                        e.path("situacao").isNull() ? null : e.path("situacao").asText()))
                .toList();
    }

    private static String texto(JsonNode n, String campo, String padrao) {
        var v = n.path(campo);
        return v.isMissingNode() || v.isNull() || v.asText().isBlank() ? padrao : v.asText().trim();
    }
}
