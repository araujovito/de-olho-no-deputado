package br.dev.deolho.api;

import br.dev.deolho.api.Dto.*;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.ingestao.CacheDeLeitura;
import br.dev.deolho.regras.Cota;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/** Leituras sobre a cota parlamentar: ranking, perfil e notas. */
@Service
public class ConsultaGastos {

    /**
     * "Bem acima da media" = mais de uma vez e meia a media dos deputados listados no
     * periodo. E um corte arbitrario, e por isso fica escrito aqui e na pagina "Como
     * funciona". Nao indica irregularidade: serve so para sugerir onde olhar o documento.
     */
    static final BigDecimal FATOR_BEM_ACIMA = new BigDecimal("1.5");

    static final String COLUNAS_DEPUTADO =
            "d.id, d.nome, d.partido, d.uf, d.foto_url, d.situacao, d.condicao_eleitoral, d.em_exercicio";

    private final NamedParameterJdbcTemplate db;
    private final Propriedades p;

    ConsultaGastos(NamedParameterJdbcTemplate db, Propriedades p) {
        this.db = db;
        this.p = p;
    }

    static DeputadoResumo deputado(ResultSet rs) throws SQLException {
        return new DeputadoResumo(rs.getLong("id"), rs.getString("nome"), rs.getString("partido"),
                rs.getString("uf"), rs.getString("foto_url"), rs.getString("situacao"),
                rs.getString("condicao_eleitoral"), rs.getBoolean("em_exercicio"));
    }

    @Cacheable(cacheNames = CacheDeLeitura.BANCADA, key = "'deputados'")
    public List<DeputadoResumo> deputados() {
        return db.query("select " + COLUNAS_DEPUTADO + " from deputado d order by d.em_exercicio desc, d.nome",
                (rs, i) -> deputado(rs));
    }

    /**
     * @param mes       nulo = o ano inteiro
     * @param categoria nulo = todas
     * @param ordem     maior, menor ou nome
     */
    @Cacheable(cacheNames = CacheDeLeitura.BANCADA,
            key = "'ranking:' + #ano + ':' + #mes + ':' + #categoria + ':' + #ordem")
    public Ranking ranking(int ano, Integer mes, String categoria, String ordem) {
        var inicio = LocalDate.of(ano, mes == null ? 1 : mes, 1);
        var fim = mes == null ? LocalDate.of(ano, 12, 31) : YearMonth.of(ano, mes).atEndOfMonth();
        var params = new MapSqlParameterSource()
                .addValue("ano", ano)
                .addValue("mes", mes, java.sql.Types.INTEGER)
                .addValue("categoria", categoria, java.sql.Types.VARCHAR)
                .addValue("inicio", java.sql.Date.valueOf(inicio))
                .addValue("fim", java.sql.Date.valueOf(fim));

        record Linha(DeputadoResumo deputado, BigDecimal total, long notas, boolean noMandato) {}

        // Entra na lista quem estava no mandato em algum dia do periodo, ou quem tem gasto
        // registrado nele. Assim um suplente que assumiu depois nao aparece com R$ 0 em
        // meses em que nem era deputado.
        List<Linha> linhas = db.query("""
                with gasto as (
                    select deputado_id, sum(valor_liquido) as total, count(*) as notas
                    from despesa
                    where ano = :ano
                      and (cast(:mes as integer) is null or mes = :mes)
                      and (cast(:categoria as text) is null or categoria = :categoria)
                    group by deputado_id
                )
                select %s, coalesce(g.total, 0) as total, coalesce(g.notas, 0) as notas,
                       exists (select 1 from mandato_periodo m
                               where m.deputado_id = d.id and m.inicio <= :fim
                                 and (m.fim is null or m.fim >= :inicio)) as no_mandato
                from deputado d
                left join gasto g on g.deputado_id = d.id
                """.formatted(COLUNAS_DEPUTADO), params,
                (rs, i) -> new Linha(deputado(rs), rs.getBigDecimal("total"), rs.getLong("notas"),
                        rs.getBoolean("no_mandato")));

        linhas = new ArrayList<>(linhas.stream().filter(l -> l.noMandato() || l.notas() > 0).toList());
        Comparator<Linha> porNome = Comparator.comparing(l -> l.deputado().nome());
        Comparator<Linha> porTotal = Comparator.comparing(Linha::total);
        String criterio;
        switch (ordem == null ? "maior" : ordem) {
            case "menor" -> {
                linhas.sort(porTotal.thenComparing(porNome));
                criterio = "Do menor para o maior valor";
            }
            case "nome" -> {
                linhas.sort(porNome);
                criterio = "Ordem alfabética";
            }
            default -> {
                linhas.sort(porTotal.reversed().thenComparing(porNome));
                criterio = "Do maior para o menor valor";
            }
        }

        var total = linhas.stream().map(Linha::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        var media = linhas.isEmpty() ? BigDecimal.ZERO
                : total.divide(BigDecimal.valueOf(linhas.size()), 2, RoundingMode.HALF_EVEN);
        // O limite so faz sentido contra o gasto total, nao contra uma categoria isolada.
        var limite = categoria == null ? limite(mes == null ? 12 : 1) : null;
        var corte = media.multiply(FATOR_BEM_ACIMA);

        List<LinhaDoRanking> itens = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            var l = linhas.get(i);
            itens.add(new LinhaDoRanking(i + 1, l.deputado(), l.total(), l.notas(),
                    percentual(l.total(), limite),
                    media.signum() > 0 && l.total().compareTo(corte) > 0,
                    l.noMandato()));
        }
        return new Ranking(ano, mes, categoria, criterio, total, media, limite,
                limite == null ? null : mes == null ? "Limite da cota em 12 meses" : "Limite mensal da cota",
                atualizadoEm(), itens,
                List.of(Fontes.cota(), Fontes.arquivosDaCota(ano)));
    }

    @Cacheable(cacheNames = CacheDeLeitura.PERFIL, key = "#id + ':' + #ano + ':' + #mes")
    public Optional<Perfil> perfil(long id, int ano, int mes) {
        var params = new MapSqlParameterSource().addValue("id", id).addValue("ano", ano).addValue("mes", mes);
        var cabecalho = db.query("select " + COLUNAS_DEPUTADO + ", d.nome_civil, d.email from deputado d where d.id = :id",
                params, (rs, i) -> Map.entry(deputado(rs),
                        new String[] {rs.getString("nome_civil"), rs.getString("email")}));
        if (cabecalho.isEmpty()) {
            return Optional.empty();
        }
        var deputado = cabecalho.getFirst().getKey();
        var extras = cabecalho.getFirst().getValue();

        var mandato = db.query("select inicio, fim from mandato_periodo where deputado_id = :id order by inicio", params,
                (rs, i) -> new Periodo(rs.getObject("inicio", LocalDate.class), rs.getObject("fim", LocalDate.class)));

        var categoriasDoMes = categorias("deputado_id = :id and ano = :ano and mes = :mes", params);
        var categoriasDoAno = categorias("deputado_id = :id and ano = :ano", params);
        var totalDoMes = somar(categoriasDoMes);
        var totalDoAno = somar(categoriasDoAno);

        var meses = db.query("""
                select mes, sum(valor_liquido) as total from despesa
                where deputado_id = :id and ano = :ano group by mes order by mes
                """, params, (rs, i) -> new ValorPorMes(rs.getInt("mes"), rs.getBigDecimal("total")));

        var maiores = notas("deputado_id = :id and ano = :ano and mes = :mes", params, 10, 0);

        var fornecedores = db.query("""
                select max(fornecedor_nome) as nome, max(fornecedor_documento) as documento,
                       sum(valor_liquido) as total, count(*) as notas
                from despesa
                where deputado_id = :id and ano = :ano and fornecedor_chave is not null
                group by fornecedor_chave order by total desc limit 8
                """, params, (rs, i) -> new FornecedorDoDeputado(rs.getString("nome"), rs.getString("documento"),
                rs.getBigDecimal("total"), rs.getLong("notas")));

        // A media usa o mesmo ranking que a tela inicial mostra: um numero so, calculado num lugar so.
        var rankingDoMes = ranking(ano, mes, null, "maior");
        var corte = rankingDoMes.media().multiply(FATOR_BEM_ACIMA);

        long proposicoes = db.queryForObject(
                "select count(*) from proposicao_autor where deputado_id = :id", params, Long.class);

        var atualizado = db.query("""
                select max(conferido_em) from recorte_despesa where deputado_id = :id and ano = :ano
                """, params, (rs, i) -> rs.getObject(1, OffsetDateTime.class)).getFirst();

        return Optional.of(new Perfil(deputado, extras[0], extras[1], mandato, ano, mes, totalDoMes, totalDoAno,
                limite(1), rankingDoMes.media(),
                rankingDoMes.media().signum() > 0 && totalDoMes.compareTo(corte) > 0,
                categoriasDoMes.stream().mapToLong(ValorPorCategoria::notas).sum(),
                categoriasDoMes, categoriasDoAno, meses, maiores, fornecedores,
                participacao(id, ano), proposicoes, atualizado,
                List.of(Fontes.perfilNaCamara(id, ano), Fontes.despesasNaApi(id, ano, mes), Fontes.cota())));
    }

    public Pagina<Nota> notas(long id, int ano, Integer mes, String categoria, int pagina, int itens) {
        var params = new MapSqlParameterSource().addValue("id", id).addValue("ano", ano)
                .addValue("mes", mes, java.sql.Types.INTEGER)
                .addValue("categoria", categoria, java.sql.Types.VARCHAR);
        var filtro = """
                deputado_id = :id and ano = :ano
                and (cast(:mes as integer) is null or mes = :mes)
                and (cast(:categoria as text) is null or categoria = :categoria)
                """;
        long total = db.queryForObject("select count(*) from despesa where " + filtro, params, Long.class);
        return new Pagina<>(notas(filtro, params, itens, (pagina - 1) * itens), pagina, itens, total);
    }

    /** Em quantas votacoes nominais do Plenario o deputado registrou voto, das que ocorreram enquanto ele estava no mandato. */
    Participacao participacao(long id, int ano) {
        var params = new MapSqlParameterSource().addValue("id", id).addValue("ano", ano);
        return db.query("""
                select count(*) as votacoes, count(vo.deputado_id) as votou
                from votacao v
                left join voto vo on vo.votacao_id = v.id and vo.deputado_id = :id
                where extract(year from v.data) = :ano
                  and exists (select 1 from mandato_periodo m
                              where m.deputado_id = :id and m.inicio <= v.data
                                and (m.fim is null or m.fim >= v.data))
                """, params, (rs, i) -> new Participacao(ano, rs.getLong("votou"), rs.getLong("votacoes"))).getFirst();
    }

    List<ValorPorCategoria> categorias(String filtro, MapSqlParameterSource params) {
        return db.query("""
                select categoria, sum(valor_liquido) as total, count(*) as notas
                from despesa where %s group by categoria order by total desc, categoria
                """.formatted(filtro), params,
                (rs, i) -> new ValorPorCategoria(rs.getString("categoria"), rs.getBigDecimal("total"), rs.getLong("notas")));
    }

    private List<Nota> notas(String filtro, MapSqlParameterSource params, int limite, int pular) {
        return db.query("""
                select id, ano, mes, categoria, tipo_despesa, fornecedor_nome, fornecedor_documento, data_documento,
                       numero_documento, valor_documento, valor_glosa, valor_liquido, url_documento
                from despesa where %s
                order by valor_liquido desc, id limit %d offset %d
                """.formatted(filtro, limite, pular), params,
                (rs, i) -> new Nota(rs.getLong("id"), rs.getInt("ano"), rs.getInt("mes"), rs.getString("categoria"),
                        rs.getString("tipo_despesa"), rs.getString("fornecedor_nome"),
                        rs.getString("fornecedor_documento"), rs.getObject("data_documento", LocalDate.class),
                        rs.getString("numero_documento"), rs.getBigDecimal("valor_documento"),
                        rs.getBigDecimal("valor_glosa"), rs.getBigDecimal("valor_liquido"),
                        rs.getString("url_documento")));
    }

    OffsetDateTime atualizadoEm() {
        return db.getJdbcTemplate().query("select max(conferido_em) from recorte_despesa",
                (rs, i) -> rs.getObject(1, OffsetDateTime.class)).getFirst();
    }

    BigDecimal limite(int meses) {
        return Cota.limiteMensal(p.uf()).map(v -> v.multiply(BigDecimal.valueOf(meses))).orElse(null);
    }

    static BigDecimal somar(List<ValorPorCategoria> categorias) {
        return categorias.stream().map(ValorPorCategoria::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal percentual(BigDecimal total, BigDecimal limite) {
        if (limite == null || limite.signum() == 0) {
            return null;
        }
        return total.multiply(BigDecimal.valueOf(100)).divide(limite, 1, RoundingMode.HALF_EVEN);
    }
}
