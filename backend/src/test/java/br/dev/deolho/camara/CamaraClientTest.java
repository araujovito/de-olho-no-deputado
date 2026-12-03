package br.dev.deolho.camara;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.dev.deolho.config.Propriedades;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

class CamaraClientTest {

    private static final String API = "https://dadosabertos.camara.leg.br/api/v2/";

    private final List<Duration> esperas = new ArrayList<>();
    private final List<URI> chamadas = new ArrayList<>();

    private CamaraClient cliente(Function<URI, JsonNode> respostas) {
        var p = new Propriedades("RJ", 57, LocalDate.parse("2023-02-01"),
                new Propriedades.Camara(API, "https://dadosabertos.camara.leg.br/arquivos/", Duration.ZERO, 4),
                null, null, null);
        Transporte transporte = new Transporte() {
            @Override
            public JsonNode json(URI uri) {
                chamadas.add(uri);
                return respostas.apply(uri);
            }

            @Override
            public void baixar(URI uri, Path destino) {
                throw new UnsupportedOperationException();
            }
        };
        return new CamaraClient(transporte, p, esperas::add);
    }

    private static JsonNode json(String texto) {
        try {
            return new ObjectMapper().readTree(texto);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void segueAPaginacaoAteOFimEPedeCemItensPorPagina() {
        var cliente = cliente(uri -> uri.toString().contains("pagina=2")
                ? json("{\"dados\":[{\"id\":3}],\"links\":[]}")
                : json("{\"dados\":[{\"id\":1},{\"id\":2}],\"links\":[{\"rel\":\"self\",\"href\":\"x\"},"
                        + "{\"rel\":\"next\",\"href\":\"" + API + "deputados/9/despesas?ano=2026&mes=6&pagina=2&itens=100\"}]}"));

        var itens = cliente.despesas(9, 2026, 6);

        assertThat(itens).extracting(n -> n.path("id").asInt()).containsExactly(1, 2, 3);
        assertThat(chamadas).hasSize(2);
        assertThat(chamadas.getFirst().toString()).contains("itens=100").contains("ordenarPor=dataDocumento");
    }

    @Test
    void repeteComEsperaCrescenteQuandoACamaraFalhaTemporariamente() {
        var cliente = cliente(uri -> {
            if (chamadas.size() < 3) {
                throw new Transporte.FalhaTemporaria("HTTP 503", null);
            }
            return json("{\"dados\":{\"id\":7},\"links\":[]}");
        });

        assertThat(cliente.deputado(7).path("id").asInt()).isEqualTo(7);
        assertThat(esperas).containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void desisteDepoisDoNumeroConfiguradoDeTentativas() {
        var cliente = cliente(uri -> {
            throw new Transporte.FalhaTemporaria("HTTP 429", null);
        });

        assertThatThrownBy(() -> cliente.deputado(7)).isInstanceOf(CamaraIndisponivelException.class);
        assertThat(chamadas).hasSize(4);
    }

    @Test
    void naoSegueLinkDePaginacaoParaForaDaApiOficial() {
        var cliente = cliente(uri -> json(
                "{\"dados\":[],\"links\":[{\"rel\":\"next\",\"href\":\"https://exemplo.com/api/v2/deputados?pagina=2\"}]}"));

        assertThatThrownBy(() -> cliente.deputadosEmExercicio("RJ"))
                .isInstanceOf(CamaraIndisponivelException.class)
                .hasMessageContaining("fora da API oficial");
        assertThat(chamadas).hasSize(1);
    }

    @Test
    void paginacaoQueVoltaParaAMesmaPaginaNaoViraLacoInfinito() {
        var cliente = cliente(uri -> json(
                "{\"dados\":[{\"id\":1}],\"links\":[{\"rel\":\"next\",\"href\":\"" + uri + "\"}]}"));

        assertThatThrownBy(() -> cliente.deputadosEmExercicio("RJ")).isInstanceOf(CamaraIndisponivelException.class);
    }

    /** Sem "dados" nao da para saber se o mes esta vazio ou se a resposta veio quebrada. */
    @Test
    void respostaSemDadosNaoETratadaComoListaVazia() {
        var cliente = cliente(uri -> json("{\"links\":[]}"));

        assertThatThrownBy(() -> cliente.despesas(9, 2026, 6)).isInstanceOf(CamaraIndisponivelException.class);
    }

    @Test
    void mesSemDespesaEUmaListaVaziaLegitima() {
        var cliente = cliente(uri -> json("{\"dados\":[],\"links\":[]}"));

        assertThat(cliente.despesas(9, 2026, 6)).isEmpty();
    }
}
