package br.dev.deolho.camara;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DespesaDaCamaraTest {

    private static final String SAL = "sal-de-teste";

    private static JsonNode json(String texto) {
        try {
            return new ObjectMapper().readTree(texto);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static DespesaDaCamara despesa(String campos) {
        return DespesaDaCamara.de(json("{\"ano\":2026,\"mes\":6,\"tipoDespesa\":\"TELEFONIA\"," + campos + "}"), 2026, 6, SAL);
    }

    /** Caso real de 06/2026: a API mandou -6271.45 para uma nota de R$ 6.279,45 com R$ 8,00 de glosa. */
    @Test
    void reembolsoComSinalInvertidoPelaApiViraGastoPositivo() {
        var d = despesa("\"valorDocumento\":6279.45,\"valorGlosa\":8.0,\"valorLiquido\":-6271.45");

        assertThat(d.valorLiquido()).isEqualByComparingTo("6271.45");
        assertThat(d.valorLiquidoApi()).as("o valor original fica guardado para auditoria").isEqualByComparingTo("-6271.45");
    }

    @Test
    void creditoDeBilheteCanceladoContinuaNegativo() {
        var d = despesa("\"valorDocumento\":-2352.89,\"valorGlosa\":0.0,\"valorLiquido\":-2352.89");

        assertThat(d.valorLiquido()).isEqualByComparingTo("-2352.89");
    }

    @Test
    void gastoComSinalCertoNaoMuda() {
        var d = despesa("\"valorDocumento\":2352.89,\"valorGlosa\":0.0,\"valorLiquido\":2352.89");

        assertThat(d.valorLiquido()).isEqualByComparingTo("2352.89");
    }

    /** O total do portal para o deputado 73701 em 06/2026 (R$ 18.836,98) so fecha com a regra do sinal. */
    @Test
    void somaDoMesBateComOPortalDaCamara() {
        var soma = BigDecimal.ZERO;
        soma = soma.add(despesa("\"valorDocumento\":14632.27,\"valorLiquido\":-14632.27").valorLiquido());
        soma = soma.add(despesa("\"valorDocumento\":4204.71,\"valorLiquido\":4204.71").valorLiquido());

        assertThat(soma).isEqualByComparingTo("18836.98");
    }

    @Test
    void valorAusenteNaoViraZero() {
        assertThatThrownBy(() -> despesa("\"valorDocumento\":10.0"))
                .isInstanceOf(CamaraIndisponivelException.class)
                .hasMessageContaining("valorLiquido");
    }

    @Test
    void despesaDeOutroMesERejeitada() {
        var n = json("{\"ano\":2026,\"mes\":5,\"tipoDespesa\":\"TELEFONIA\",\"valorDocumento\":1,\"valorLiquido\":1}");

        assertThatThrownBy(() -> DespesaDaCamara.de(n, 2026, 6, SAL)).isInstanceOf(CamaraIndisponivelException.class);
    }

    @Test
    void cnpjFicaInteiroPorqueEDadoDeEmpresa() {
        var d = despesa("\"valorDocumento\":1,\"valorLiquido\":1,\"nomeFornecedor\":\"Gol Linhas Aéreas\","
                + "\"cnpjCpfFornecedor\":\"07575651000159\"");

        assertThat(d.fornecedorChave()).isEqualTo("07575651000159");
        assertThat(d.fornecedorDocumento()).isEqualTo("07.575.651/0001-59");
    }

    @Test
    void cpfNuncaEGravadoInteiro() {
        var d = despesa("\"valorDocumento\":1,\"valorLiquido\":1,\"nomeFornecedor\":\"Fulano de Tal\","
                + "\"cnpjCpfFornecedor\":\"12345678901\"");

        assertThat(d.fornecedorDocumento()).isEqualTo("***.456.789-**");
        assertThat(d.fornecedorChave()).startsWith("cpf:").doesNotContain("12345678901");
        // O mesmo CPF precisa cair sempre na mesma chave, senao nao da para somar por fornecedor.
        var outra = despesa("\"valorDocumento\":2,\"valorLiquido\":2,\"nomeFornecedor\":\"FULANO  DE TAL\","
                + "\"cnpjCpfFornecedor\":\"123.456.789-01\"");
        assertThat(outra.fornecedorChave()).isEqualTo(d.fornecedorChave());
    }

    @Test
    void soGuardaLinkDeDocumentoQueApontaParaACamara() {
        var oficial = despesa("\"valorDocumento\":1,\"valorLiquido\":1,"
                + "\"urlDocumento\":\"https://www.camara.leg.br/cota-parlamentar/documentos/publ/188/2026/8125942.pdf\"");
        var estranho = despesa("\"valorDocumento\":1,\"valorLiquido\":1,\"urlDocumento\":\"https://exemplo.com/nota.pdf\"");
        var semHttps = despesa("\"valorDocumento\":1,\"valorLiquido\":1,\"urlDocumento\":\"http://www.camara.leg.br/x.pdf\"");

        assertThat(oficial.urlDocumento()).startsWith("https://www.camara.leg.br/");
        assertThat(estranho.urlDocumento()).isNull();
        assertThat(semHttps.urlDocumento()).isNull();
    }

    @Test
    void despesaSemDataESemFornecedorEAceita() {
        var d = despesa("\"valorDocumento\":233.12,\"valorLiquido\":-233.12,\"dataDocumento\":null,\"nomeFornecedor\":\"CELULAR FUNCIONAL\"");

        assertThat(d.dataDocumento()).isNull();
        assertThat(d.fornecedorChave()).isEqualTo("nome:CELULAR FUNCIONAL");
        assertThat(d.valorLiquido()).isEqualByComparingTo("233.12");
    }
}
