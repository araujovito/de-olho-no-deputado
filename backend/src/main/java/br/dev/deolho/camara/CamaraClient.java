package br.dev.deolho.camara;

import br.dev.deolho.config.Propriedades;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Leitura da API de Dados Abertos da Camara (v2) e dos arquivos anuais.
 *
 * <p>Tres cuidados moram aqui, para o resto do sistema nao precisar pensar neles:
 * paginacao (a API devolve 15 itens por pagina se ninguem pedir mais), ritmo (um
 * intervalo minimo entre chamadas) e repeticao com espera crescente quando a Camara
 * responde 429 ou 5xx.
 */
@Component
public class CamaraClient {

    /** Tamanho maximo de pagina aceito pela API. */
    private static final int ITENS_POR_PAGINA = 100;

    /** Trava contra laco infinito caso a API devolva um "next" que nunca termina. */
    private static final int MAXIMO_DE_PAGINAS = 200;

    private static final Logger log = LoggerFactory.getLogger(CamaraClient.class);

    private final Transporte transporte;
    private final URI api;
    private final URI arquivos;
    private final Duration intervaloMinimo;
    private final int tentativas;
    private final Pausa pausa;
    private long proximaChamadaEm;

    /** Dormir e injetavel para os testes de repeticao nao levarem segundos de verdade. */
    @FunctionalInterface
    public interface Pausa {
        void por(Duration tempo) throws InterruptedException;
    }

    @Autowired
    CamaraClient(Transporte transporte, Propriedades p) {
        this(transporte, p, tempo -> Thread.sleep(tempo.toMillis()));
    }

    public CamaraClient(Transporte transporte, Propriedades p, Pausa pausa) {
        this.transporte = transporte;
        this.api = URI.create(p.camara().apiUrl());
        this.arquivos = URI.create(p.camara().arquivosUrl());
        this.intervaloMinimo = p.camara().intervaloMinimo();
        this.tentativas = p.camara().tentativas();
        this.pausa = pausa;
    }

    /** Os deputados da UF que estao no exercicio do mandato hoje. */
    public List<JsonNode> deputadosEmExercicio(String uf) {
        return paginas("deputados?siglaUf=" + uf + "&ordem=ASC&ordenarPor=nome");
    }

    /**
     * Todos que exerceram mandato pela UF na legislatura. A API repete o deputado a cada
     * troca de partido, entao a lista tem mais linhas do que pessoas.
     */
    public List<JsonNode> deputadosDaLegislatura(String uf, int legislatura) {
        return paginas("deputados?siglaUf=" + uf + "&idLegislatura=" + legislatura + "&ordem=ASC&ordenarPor=nome");
    }

    public JsonNode deputado(long id) {
        return dados(buscar(api.resolve("deputados/" + id)));
    }

    public List<JsonNode> historico(long id) {
        var dados = dados(buscar(api.resolve("deputados/" + id + "/historico")));
        List<JsonNode> eventos = new ArrayList<>();
        dados.forEach(eventos::add);
        return eventos;
    }

    public List<JsonNode> despesas(long deputadoId, int ano, int mes) {
        // Ordem explicita: sem ela, a API nao garante a mesma sequencia entre paginas.
        return paginas("deputados/" + deputadoId + "/despesas?ano=" + ano + "&mes=" + mes
                + "&ordem=ASC&ordenarPor=dataDocumento");
    }

    public List<String> temasDaProposicao(long proposicaoId) {
        var dados = dados(buscar(api.resolve("proposicoes/" + proposicaoId + "/temas")));
        List<String> temas = new ArrayList<>();
        dados.forEach(t -> {
            var tema = t.path("tema").asText("").trim();
            if (!tema.isEmpty()) {
                temas.add(tema);
            }
        });
        return temas;
    }

    /** Baixa um arquivo anual, por exemplo {@code votacoes/csv/votacoes-2026.csv}. */
    public void baixarArquivo(String caminho, Path destino) {
        var uri = arquivos.resolve(caminho);
        comRepeticao(uri, () -> {
            transporte.baixar(uri, destino);
            return null;
        });
    }

    List<JsonNode> paginas(String caminho) {
        var separador = caminho.contains("?") ? "&" : "?";
        URI uri = api.resolve(caminho + separador + "itens=" + ITENS_POR_PAGINA);
        List<JsonNode> itens = new ArrayList<>();
        Set<URI> visitadas = new HashSet<>();

        while (uri != null) {
            if (!visitadas.add(uri) || visitadas.size() > MAXIMO_DE_PAGINAS) {
                throw new CamaraIndisponivelException("Paginacao em laco ou longa demais em " + caminho);
            }
            conferirOrigem(uri);
            var resposta = buscar(uri);
            dados(resposta).forEach(itens::add);
            uri = proximaPagina(uri, resposta);
        }
        return itens;
    }

    /** O "next" vem dentro da resposta; so seguimos se continuar apontando para a propria API. */
    private void conferirOrigem(URI uri) {
        if (!api.getScheme().equals(uri.getScheme())
                || !api.getHost().equals(uri.getHost())
                || api.getPort() != uri.getPort()
                || !uri.getPath().startsWith(api.getPath())) {
            throw new CamaraIndisponivelException("Pagina fora da API oficial: " + uri);
        }
    }

    private static URI proximaPagina(URI atual, JsonNode resposta) {
        for (var link : resposta.path("links")) {
            if ("next".equals(link.path("rel").asText())) {
                var href = link.path("href").asText("");
                return href.isBlank() ? null : atual.resolve(href);
            }
        }
        return null;
    }

    private static JsonNode dados(JsonNode resposta) {
        var dados = resposta == null ? null : resposta.get("dados");
        if (dados == null || dados.isNull()) {
            // Sem "dados", nao sabemos se o mes esta vazio ou se a resposta veio quebrada.
            // Tratar como vazio apagaria despesas ja gravadas.
            throw new CamaraIndisponivelException("Resposta da Camara sem o campo 'dados'");
        }
        return dados;
    }

    private JsonNode buscar(URI uri) {
        return comRepeticao(uri, () -> transporte.json(uri));
    }

    private <T> T comRepeticao(URI uri, java.util.function.Supplier<T> chamada) {
        Transporte.FalhaTemporaria ultima = null;
        for (int tentativa = 1; tentativa <= tentativas; tentativa++) {
            try {
                respeitarRitmo();
                return chamada.get();
            } catch (Transporte.FalhaTemporaria e) {
                ultima = e;
                if (tentativa < tentativas) {
                    // 1s, 2s, 4s...
                    var espera = Duration.ofSeconds(1L << (tentativa - 1));
                    log.warn("{} (tentativa {} de {}), nova tentativa em {}s",
                            e.getMessage(), tentativa, tentativas, espera.toSeconds());
                    dormir(espera);
                }
            }
        }
        throw new CamaraIndisponivelException("Camara indisponivel apos " + tentativas + " tentativas: " + uri, ultima);
    }

    private synchronized void respeitarRitmo() {
        long agora = System.nanoTime();
        long falta = proximaChamadaEm - agora;
        if (falta > 0) {
            dormir(Duration.ofNanos(falta));
        }
        proximaChamadaEm = System.nanoTime() + intervaloMinimo.toNanos();
    }

    private void dormir(Duration tempo) {
        try {
            pausa.por(tempo);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CamaraIndisponivelException("Interrompido durante a espera", e);
        }
    }
}
