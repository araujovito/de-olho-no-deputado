package br.dev.deolho.ingestao;

import br.dev.deolho.camara.CamaraClient;
import br.dev.deolho.camara.DespesaDaCamara;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.DespesaRepo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ImportadorDespesas {

    /**
     * Sobe a cada mudanca nas regras de normalizacao (sinal, categoria, mascara de CPF).
     * Entra na comparacao de "mudou ou nao mudou", entao na sincronizacao seguinte todos os
     * meses relidos sao regravados com a regra nova, mesmo que a Camara nao tenha mudado nada.
     */
    static final String VERSAO_DAS_REGRAS = "2";

    private final CamaraClient camara;
    private final DespesaRepo repo;
    private final ArquivoCru arquivoCru;
    private final CacheDeLeitura cache;
    private final String salCpf;

    ImportadorDespesas(CamaraClient camara, DespesaRepo repo, ArquivoCru arquivoCru, CacheDeLeitura cache,
                       Propriedades p) {
        this.camara = camara;
        this.repo = repo;
        this.arquivoCru = arquivoCru;
        this.cache = cache;
        this.salCpf = p.ingestao().salCpf();
    }

    public Resultado importar(long deputadoId, int ano, int mes) {
        // Ordem canonica: o hash e a posicao de cada lancamento nao podem depender da
        // ordem em que a API resolveu responder hoje.
        List<JsonNode> brutas = camara.despesas(deputadoId, ano, mes).stream()
                .sorted(Comparator.comparing(JsonNode::toString))
                .toList();
        var cru = JsonNodeFactory.instance.arrayNode().addAll(brutas).toString();
        var hashDoArquivo = DespesaDaCamara.sha256(cru);
        var hash = VERSAO_DAS_REGRAS + ":" + hashDoArquivo;

        var anterior = repo.hashDoRecorte(deputadoId, ano, mes);
        if (anterior.isPresent() && anterior.get().equals(hash)) {
            // Nada mudou na Camara: nao regrava, nao invalida cache, so anota que conferiu.
            repo.marcarConferido(deputadoId, ano, mes);
            return Resultado.SEM_MUDANCA;
        }

        // Normaliza antes de gravar qualquer coisa: se um registro vier quebrado, o mes
        // anterior continua intacto no banco.
        var despesas = brutas.stream().map(n -> DespesaDaCamara.de(n, ano, mes, salCpf)).toList();

        var chave = "despesas/%d/%d-%02d/%s.json".formatted(deputadoId, ano, mes, hashDoArquivo);
        arquivoCru.guardar(chave, cru);
        repo.substituirRecorte(deputadoId, ano, mes, despesas, hash, chave);
        cache.deputadoMudou(deputadoId);

        return anterior.isPresent() ? new Resultado(0, despesas.size()) : new Resultado(despesas.size(), 0);
    }
}
