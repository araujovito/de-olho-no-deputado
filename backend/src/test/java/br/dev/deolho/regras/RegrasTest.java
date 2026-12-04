package br.dev.deolho.regras;

import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.regras.PeriodosDeMandato.Evento;
import br.dev.deolho.regras.PeriodosDeMandato.Periodo;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegrasTest {

    /** Textos copiados do arquivo anual de despesas da Camara. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            PASSAGEM AÉREA - SIGEPA                                   | Passagens
            PASSAGEM AÉREA - RPA                                      | Passagens
            PASSAGENS TERRESTRES, MARÍTIMAS OU FLUVIAIS               | Passagens
            COMBUSTÍVEIS E LUBRIFICANTES.                             | Combustível
            DIVULGAÇÃO DA ATIVIDADE PARLAMENTAR.                      | Divulgação do mandato
            MANUTENÇÃO DE ESCRITÓRIO DE APOIO À ATIVIDADE PARLAMENTAR | Escritório
            HOSPEDAGEM ,EXCETO DO PARLAMENTAR NO DISTRITO FEDERAL.    | Hospedagem
            FORNECIMENTO DE ALIMENTAÇÃO DO PARLAMENTAR                | Alimentação
            TELEFONIA                                                 | Telefonia
            SERVIÇO DE SEGURANÇA PRESTADO POR EMPRESA ESPECIALIZADA.  | Segurança
            PARTICIPAÇÃO EM CURSO, PALESTRA OU EVENTO SIMILAR         | Cursos e eventos
            LOCAÇÃO OU FRETAMENTO DE VEÍCULOS AUTOMOTORES             | Aluguel de veículos
            SERVIÇO DE TÁXI, PEDÁGIO E ESTACIONAMENTO                 | Táxi, pedágio e estacionamento
            CONSULTORIAS, PESQUISAS E TRABALHOS TÉCNICOS.             | Consultorias e pesquisas
            SERVIÇOS POSTAIS                                          | Correios
            ASSINATURA DE PUBLICAÇÕES                                 | Assinaturas de publicações
            COMPLEMENTAÇÃO DO AUXÍLIO-MORADIA                         | Complemento do auxílio-moradia
            AQUISIÇÃO DE TOKENS E CERTIFICADOS DIGITAIS               | Outros
            """)
    void categoriaEmLinguagemSimples(String tipoDaCamara, String esperada) {
        assertThat(Categoria.de(tipoDaCamara)).isEqualTo(esperada);
        assertThat(Categoria.todas()).contains(esperada);
    }

    /** Descricoes reais de votacoes nominais do Plenario em 2026. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Aprovado o Requerimento de Urgência (Art. 155 do RICD). Sim: 293; Não: 158.          |                                             | URGENCIA
            Rejeitado o Requerimento. Sim: 148; Não: 237; Abstenção: 1; Total: 386.              |                                             | REQUERIMENTO
            Mantido o texto. Sim: 343; Não: 97; Abstenção: 1; Total: 441.                        | Votação do DTQ 3 (NOVO): Destaque para Votação em Separado do § 2° | DESTAQUE
            Rejeitada a Emenda de Plenário ao Substitutivo. Sim: 194; Não: 207.                  | Votação da Emenda de Plenário ao Substitutivo, com parecer pela rejeição. | EMENDA
            Aprovado o Substitutivo ao Projeto de Lei Complementar nº 41, de 2026. Sim: 470.     | Votação em turno único.                     | TEXTO_PRINCIPAL
            Aprovada, em segundo turno, a Proposta de Emenda à Constituição n° 383, de 2017.     | Votação em segundo turno.                   | TEXTO_PRINCIPAL
            Aprovado o Projeto de Lei nº 6.139, de 2023, ressalvado o destaque. Sim: 340.        | Votação em turno único.                     | TEXTO_PRINCIPAL
            Aprovada a Redação Final assinada pelo Dep. Fulano.                                  |                                             | REDACAO_FINAL
            Texto que nao se parece com nada conhecido.                                          |                                             | OUTRO
            """)
    void tipoDeVotacao(String descricao, String objeto, TipoVotacao esperado) {
        assertThat(TipoVotacao.classificar(descricao, objeto)).isEqualTo(esperado);
    }

    @Test
    void titularQueNuncaSaiuTemUmPeriodoAberto() {
        var periodos = PeriodosDeMandato.de(List.of(
                new Evento(LocalDateTime.parse("2023-02-01T00:00"), null),
                new Evento(LocalDateTime.parse("2023-02-01T12:05"), "Exercício")));

        assertThat(periodos).containsExactly(new Periodo(LocalDate.parse("2023-02-01"), null));
    }

    @Test
    void licencaFechaOPeriodoEAVoltaAbreOutro() {
        var periodos = PeriodosDeMandato.de(List.of(
                // fora de ordem de proposito: a API nao garante ordem
                new Evento(LocalDateTime.parse("2024-08-10T09:00"), "Exercício"),
                new Evento(LocalDateTime.parse("2023-02-01T12:05"), "Exercício"),
                new Evento(LocalDateTime.parse("2024-03-15T10:00"), "Licença"),
                new Evento(LocalDateTime.parse("2024-03-16T10:00"), "Licença")));

        assertThat(periodos).containsExactly(
                new Periodo(LocalDate.parse("2023-02-01"), LocalDate.parse("2024-03-15")),
                new Periodo(LocalDate.parse("2024-08-10"), null));
    }

    @Test
    void suplenteQueNuncaAssumiuNaoTemPeriodo() {
        var periodos = PeriodosDeMandato.de(List.of(new Evento(LocalDateTime.parse("2023-02-01T00:00"), "Suplência")));

        assertThat(periodos).isEmpty();
    }

    @Test
    void arquivoDeResumosSimplesEstaBemFormado() throws Exception {
        try (var arquivo = getClass().getResourceAsStream("/resumos-simples.tsv")) {
            var resumos = ResumosSimples.ler(arquivo);

            assertThat(resumos).isNotEmpty();
            assertThat(resumos.values()).allSatisfy(frase -> {
                assertThat(frase).endsWith(".");
                assertThat(frase.length()).isLessThanOrEqualTo(ResumosSimples.TAMANHO_MAXIMO);
            });
        }
    }

    @Test
    void resumoRepetidoOuLongoDemaisERecusado() {
        var repetido = "1\tPL 1/2024\tFrase.\n1\tPL 1/2024\tOutra frase.\n";
        var longo = "2\tPL 2/2024\t" + "a".repeat(ResumosSimples.TAMANHO_MAXIMO + 1) + "\n";

        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> ResumosSimples.ler(new java.io.ByteArrayInputStream(repetido.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> ResumosSimples.ler(new java.io.ByteArrayInputStream(longo.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }

    @Test
    void limiteDaCotaExisteParaAs27Ufs() {
        assertThat(Cota.limiteMensal("RJ")).hasValueSatisfying(v -> assertThat(v).isEqualByComparingTo("47267.41"));
        assertThat(Cota.limiteMensal("XX")).isEmpty();
    }
}
