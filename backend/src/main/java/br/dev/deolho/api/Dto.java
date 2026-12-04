package br.dev.deolho.api;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * O contrato da API. Tudo aqui vira JSON para a frente e bytes para o Redis, por isso
 * todo registro e Serializable e nenhum carrega objeto de banco.
 */
public final class Dto {

    private Dto() {}

    public record DeputadoResumo(
            long id,
            String nome,
            String partido,
            String uf,
            String fotoUrl,
            String situacao,
            String condicaoEleitoral,
            boolean emExercicio) implements Serializable {}

    public record Periodo(LocalDate inicio, LocalDate fim) implements Serializable {}

    public record Fonte(String rotulo, String url) implements Serializable {}

    public record ValorPorCategoria(String categoria, BigDecimal total, long notas) implements Serializable {}

    public record ValorPorMes(int mes, BigDecimal total) implements Serializable {}

    public record Nota(
            long id,
            int ano,
            int mes,
            String categoria,
            String tipoDespesa,
            String fornecedor,
            String fornecedorDocumento,
            LocalDate data,
            String numeroDocumento,
            BigDecimal valorDocumento,
            BigDecimal valorGlosa,
            BigDecimal valorLiquido,
            String urlDocumento) implements Serializable {}

    public record FornecedorDoDeputado(String nome, String documento, BigDecimal total, long notas)
            implements Serializable {}

    public record Participacao(int ano, long votou, long votacoes) implements Serializable {}

    public record LinhaDoRanking(
            int posicao,
            DeputadoResumo deputado,
            BigDecimal total,
            long notas,
            BigDecimal percentualDoLimite,
            boolean bemAcimaDaMedia,
            boolean noMandatoNoPeriodo) implements Serializable {}

    public record Ranking(
            int ano,
            Integer mes,
            String categoria,
            String criterio,
            BigDecimal totalDaBancada,
            BigDecimal media,
            BigDecimal limite,
            String limiteDescricao,
            OffsetDateTime atualizadoEm,
            List<LinhaDoRanking> itens,
            List<Fonte> fontes) implements Serializable {}

    public record Perfil(
            DeputadoResumo deputado,
            String nomeCivil,
            String email,
            List<Periodo> mandato,
            int ano,
            int mes,
            BigDecimal totalDoMes,
            BigDecimal totalDoAno,
            BigDecimal limiteMensal,
            BigDecimal mediaDaBancadaNoMes,
            boolean bemAcimaDaMedia,
            long notasNoMes,
            List<ValorPorCategoria> categoriasDoMes,
            List<ValorPorCategoria> categoriasDoAno,
            List<ValorPorMes> meses,
            List<Nota> maioresNotas,
            List<FornecedorDoDeputado> fornecedoresDoAno,
            Participacao participacao,
            long proposicoes,
            OffsetDateTime atualizadoEm,
            List<Fonte> fontes) implements Serializable {}

    public record Pagina<T>(List<T> itens, int pagina, int itensPorPagina, long total) implements Serializable {}

    public record VotacaoResumo(
            String id,
            LocalDate data,
            String tipo,
            String tipoRotulo,
            String tipoExplicacao,
            String descricao,
            String objeto,
            Boolean aprovada,
            int votosSim,
            int votosNao,
            int votosOutros,
            Long proposicaoId,
            String proposicaoTitulo,
            String proposicaoEmenta,
            /** Frase do projeto De Olho, nao da Camara; nula quando ninguem escreveu. */
            String resumoSimples,
            List<String> temas) implements Serializable {}

    public record VotoDaBancada(DeputadoResumo deputado, String voto, String partidoNoDia) implements Serializable {}

    public record ContagemDeVotos(String voto, long quantidade) implements Serializable {}

    public record VotacaoDetalhe(
            VotacaoResumo votacao,
            List<VotoDaBancada> votos,
            List<ContagemDeVotos> bancada,
            List<Fonte> fontes) implements Serializable {}

    public record VotoDoDeputado(VotacaoResumo votacao, String voto) implements Serializable {}

    public record ProposicaoResumo(
            long id,
            String titulo,
            String ementa,
            LocalDate dataApresentacao,
            String situacao,
            String url,
            boolean primeiroSignatario) implements Serializable {}

    public record Comparado(
            DeputadoResumo deputado,
            BigDecimal totalDoAno,
            long notas,
            List<ValorPorCategoria> categorias,
            Participacao participacao,
            long proposicoes) implements Serializable {}

    public record VotacaoComparada(VotacaoResumo votacao, List<String> votos) implements Serializable {}

    public record Comparacao(
            int ano,
            BigDecimal limiteAnual,
            List<Comparado> deputados,
            List<VotacaoComparada> votacoes,
            List<Fonte> fontes) implements Serializable {}

    public record MesDisponivel(int ano, int mes) implements Serializable {}

    public record Meta(
            String uf,
            int legislatura,
            BigDecimal limiteMensal,
            String limiteFonte,
            String limiteConferidoEm,
            MesDisponivel primeiroMes,
            MesDisponivel ultimoMes,
            List<String> categorias,
            List<String> temas,
            long deputados,
            long emExercicio,
            long notas,
            long votacoes,
            OffsetDateTime atualizadoEm) implements Serializable {}
}
