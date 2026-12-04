package br.dev.deolho.ingestao;

import static br.dev.deolho.ingestao.CamaraDeMentira.ALFA;
import static br.dev.deolho.ingestao.CamaraDeMentira.BETA;
import static br.dev.deolho.ingestao.CamaraDeMentira.SUPLENTE;
import static org.assertj.core.api.Assertions.assertThat;

import br.dev.deolho.api.ConsultaGastos;
import br.dev.deolho.api.ConsultaGeral;
import br.dev.deolho.api.ConsultaVotacoes;
import br.dev.deolho.api.Dto.LinhaDoRanking;
import br.dev.deolho.camara.Transporte;
import br.dev.deolho.dados.SincronizacaoRepo;
import java.util.List;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * A ingestao de ponta a ponta com as pecas de verdade: PostgreSQL, Redis, SQS e S3 (os dois
 * ultimos no LocalStack). So a Camara e simulada.
 *
 * <p>Os testes rodam em ordem e contam uma historia: primeira carga, repeticao, uma nota
 * nova, e a Camara fora do ar.
 */
@SpringBootTest(properties = {
        // O teste consome a fila a mao, para saber exatamente quando cada tarefa terminou.
        "deolho.ingestao.habilitada=false",
        "deolho.ingestao.criar-recursos=true",
        "deolho.camara.intervalo-minimo=0ms",
        "deolho.camara.tentativas=1",
})
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IngestaoIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Container
    static LocalStackContainer aws = new LocalStackContainer(DockerImageName.parse("localstack/localstack:3.8.1"))
            .withServices(LocalStackContainer.Service.SQS, LocalStackContainer.Service.S3);

    @DynamicPropertySource
    static void ambiente(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
        r.add("spring.data.redis.host", redis::getHost);
        r.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        r.add("deolho.aws.endpoint", () -> aws.getEndpoint().toString());
        r.add("deolho.aws.region", aws::getRegion);
    }

    @TestConfiguration
    static class Config {
        @Bean
        @Primary
        CamaraDeMentira camaraDeMentira() {
            return new CamaraDeMentira();
        }
    }

    @Autowired Planejador planejador;
    @Autowired FilaIngestao fila;
    @Autowired Trabalhador trabalhador;
    @Autowired ArquivoCru arquivoCru;
    @Autowired JdbcTemplate db;
    @Autowired ConsultaGastos gastos;
    @Autowired ConsultaVotacoes votacoes;
    @Autowired ConsultaGeral geral;
    @Autowired SincronizacaoRepo sincronizacoes;
    @Autowired CamaraDeMentira camara;
    @Autowired Transporte transporte;
    @Autowired CarregadorDeResumos resumos;

    /** Consome a fila ate esvaziar e devolve quantas tarefas passaram. */
    private int esvaziarFila() {
        int processadas = 0;
        List<FilaIngestao.Entrega> entregas;
        while (!(entregas = fila.receber(1)).isEmpty()) {
            entregas.forEach(trabalhador::processar);
            processadas += entregas.size();
        }
        return processadas;
    }

    private long contar(String sql, Object... args) {
        return db.queryForObject(sql, Long.class, args);
    }

    private List<LinhaDoRanking> rankingDoMes() {
        return gastos.ranking(camara.mes.getYear(), camara.mes.getMonthValue(), null, "maior").itens();
    }

    @Test
    @Order(1)
    void primeiraCargaPassaPelaFilaEChegaAoBanco() {
        assertThat(transporte).as("a rede de verdade nao pode ser usada no teste").isSameAs(camara);

        long id = planejador.sincronizar("teste", camara.mes);
        // 3 deputados x 1 mes, mais votacoes e proposicoes do ano.
        assertThat(esvaziarFila()).isEqualTo(5);

        assertThat(contar("select count(*) from deputado")).as("o deputado repetido pela API entra uma vez so").isEqualTo(3);
        assertThat(contar("select count(*) from deputado where em_exercicio")).isEqualTo(2);
        assertThat(contar("select count(*) from despesa where deputado_id = ?", ALFA)).isEqualTo(4);
        assertThat(contar("select count(*) from recorte_despesa")).as("mes vazio tambem e registrado como conferido").isEqualTo(3);

        var sincronizacao = sincronizacoes.ultimas(1).getFirst();
        assertThat(sincronizacao.id()).isEqualTo(id);
        assertThat(sincronizacao.concluidaEm()).isNotNull();
        assertThat(sincronizacao.tarefasFeitas()).isEqualTo(5);
        assertThat(sincronizacao.erros()).isZero();
        // 3 deputados + 5 despesas + 1 votacao + 1 proposicao
        assertThat(sincronizacao.registrosNovos()).isEqualTo(10);
    }

    @Test
    @Order(2)
    void totalUsaOSinalCorrigidoEoRankingOrdenaPorGasto() {
        var ranking = gastos.ranking(camara.mes.getYear(), camara.mes.getMonthValue(), null, "maior");

        // ALFA: 300 + 1000 - 400 + 2000. Somando o campo da API como vem daria -1700.
        assertThat(ranking.itens()).extracting(l -> l.deputado().id()).containsExactly(ALFA, BETA);
        assertThat(ranking.itens().getFirst().total()).isEqualByComparingTo("2900.00");
        assertThat(ranking.itens().get(1).total()).isEqualByComparingTo("100.00");
        assertThat(ranking.totalDaBancada()).isEqualByComparingTo("3000.00");
        assertThat(ranking.media()).isEqualByComparingTo("1500.00");
        assertThat(ranking.limite()).isEqualByComparingTo("47267.41");
        assertThat(ranking.itens().getFirst().bemAcimaDaMedia()).as("2900 > 1,5 x 1500").isTrue();
        assertThat(ranking.itens()).as("o suplente saiu em 2023 e nao tem gasto no mes: fica fora")
                .noneMatch(l -> l.deputado().id() == SUPLENTE);
    }

    @Test
    @Order(3)
    void perfilTrazCategoriasFornecedoresEFontes() {
        var perfil = gastos.perfil(ALFA, camara.mes.getYear(), camara.mes.getMonthValue()).orElseThrow();

        assertThat(perfil.totalDoMes()).isEqualByComparingTo("2900.00");
        assertThat(perfil.categoriasDoMes()).extracting(c -> c.categoria())
                .containsExactly("Escritório", "Passagens", "Telefonia");
        assertThat(perfil.mandato()).hasSize(1);
        assertThat(perfil.fornecedoresDoAno()).anySatisfy(f -> {
            assertThat(f.nome()).isEqualTo("Fulano de Tal");
            assertThat(f.documento()).as("CPF mascarado").isEqualTo("***.456.789-**");
        });
        assertThat(contar("select count(*) from despesa where fornecedor_chave like '%12345678901%' "
                + "or fornecedor_documento like '%12345678901%'")).as("CPF inteiro nao existe no banco").isZero();
        assertThat(perfil.fontes()).isNotEmpty().allSatisfy(f -> assertThat(f.url()).startsWith("https://"));
        assertThat(perfil.participacao().votou()).isEqualTo(1);
        assertThat(perfil.participacao().votacoes()).isEqualTo(1);
        assertThat(perfil.proposicoes()).isEqualTo(1);
    }

    @Test
    @Order(4)
    void soVotacaoNominalDoPlenarioEntraComOVotoDaBancada() {
        var lista = votacoes.votacoes(null, null, null, null, 1, 20);

        assertThat(lista.total()).as("simbolica (500-2) e de comissao (600-1) ficam fora").isEqualTo(1);
        var v = lista.itens().getFirst();
        assertThat(v.id()).isEqualTo("500-1");
        assertThat(v.tipo()).isEqualTo("TEXTO_PRINCIPAL");
        assertThat(v.descricao()).as("aspas dentro do CSV").contains("\"aspas\"");
        assertThat(v.proposicaoTitulo()).as("o projeto, nao o requerimento").isEqualTo("PL 10/2024");
        assertThat(v.temas()).containsExactly("Economia", "Saúde");

        assertThat(v.resumoSimples()).as("ninguem escreveu frase para este projeto").isNull();
        resumos.substituir(java.util.Map.of(71L, "Cria o programa X, em palavras simples."));
        assertThat(votacoes.votacoes(null, null, null, null, 1, 20).itens().getFirst().resumoSimples())
                .as("a frase aparece, e o cache antigo nao a esconde").isEqualTo("Cria o programa X, em palavras simples.");

        var detalhe = votacoes.votacao("500-1").orElseThrow();
        assertThat(detalhe.votos()).as("o voto do deputado de SP nao e guardado").hasSize(2);
        assertThat(votacoes.votacoes("Saúde", null, null, null, 1, 20).total()).isEqualTo(1);
        assertThat(votacoes.votacoes("Esporte", null, null, null, 1, 20).total()).isZero();
        assertThat(votacoes.proposicoesDoDeputado(ALFA, 1, 20).itens()).singleElement()
                .satisfies(p -> assertThat(p.titulo()).isEqualTo("PL 10/2024"));
    }

    @Test
    @Order(5)
    void arquivoCruFicaNoS3ComoACamaraMandou() {
        var chave = db.queryForObject(
                "select arquivo_cru from recorte_despesa where deputado_id = ? and total_registros > 0", String.class, ALFA);

        var cru = arquivoCru.ler(chave);
        assertThat(cru).as("o valor original, com o sinal da API").contains("-2000.0").contains("12345678901");
    }

    @Test
    @Order(6)
    void rodarDeNovoNaoDuplicaNemRegrava() {
        var importadoAntes = db.queryForObject(
                "select importado_em from recorte_despesa where deputado_id = ? and total_registros > 0",
                java.sql.Timestamp.class, ALFA);

        planejador.sincronizar("teste", camara.mes);
        esvaziarFila();

        assertThat(contar("select count(*) from despesa")).isEqualTo(5);
        assertThat(contar("select count(*) from voto")).isEqualTo(2);
        assertThat(contar("select count(*) from proposicao")).isEqualTo(1);
        assertThat(db.queryForObject(
                "select importado_em from recorte_despesa where deputado_id = ? and total_registros > 0",
                java.sql.Timestamp.class, ALFA)).as("mesmo conteudo: o mes nao e regravado").isEqualTo(importadoAntes);
        assertThat(sincronizacoes.ultimas(1).getFirst().registrosNovos()).isZero();
    }

    @Test
    @Order(7)
    void notaNovaAtualizaOBancoEDerrubaOCache() {
        assertThat(rankingDoMes().getFirst().total()).as("valor que ficou no cache").isEqualByComparingTo("2900.00");

        camara.despesasDeAlfa = camara.despesasIniciais().replace("]",
                "," + camara.despesa("TELEFONIA", 50.00, -50.00, "CLARO", "40432544000147", null) + "]");
        planejador.sincronizar("teste", camara.mes);
        esvaziarFila();

        assertThat(contar("select count(*) from despesa where deputado_id = ?", ALFA)).isEqualTo(5);
        assertThat(rankingDoMes().getFirst().total()).as("o cache do ranking foi invalidado").isEqualByComparingTo("2950.00");
        assertThat(gastos.perfil(ALFA, camara.mes.getYear(), camara.mes.getMonthValue()).orElseThrow().totalDoMes())
                .isEqualByComparingTo("2950.00");
    }

    @Test
    @Order(8)
    void camaraForaDoArNaoApagaOQueJaEstavaGravado() {
        long id = planejador.sincronizar("teste", camara.mes);
        camara.foraDoAr.set(true);
        try {
            esvaziarFila();
        } finally {
            camara.foraDoAr.set(false);
        }

        assertThat(contar("select count(*) from despesa")).as("os dados anteriores continuam la").isEqualTo(6);
        assertThat(rankingDoMes().getFirst().total()).isEqualByComparingTo("2950.00");
        var sincronizacao = sincronizacoes.ultimas(1).getFirst();
        assertThat(sincronizacao.id()).isEqualTo(id);
        assertThat(sincronizacao.concluidaEm()).as("as tarefas voltam para a fila; a execucao segue aberta").isNull();
    }

    @Test
    @Order(9)
    void dadosGeraisRefletemOQueFoiImportado() {
        var meta = geral.meta();

        assertThat(meta.deputados()).isEqualTo(3);
        assertThat(meta.emExercicio()).isEqualTo(2);
        assertThat(meta.ultimoMes().mes()).isEqualTo(camara.mes.getMonthValue());
        assertThat(meta.temas()).containsExactly("Economia", "Saúde");
    }
}
