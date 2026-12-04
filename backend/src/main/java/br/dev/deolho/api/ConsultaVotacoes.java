package br.dev.deolho.api;

import br.dev.deolho.api.Dto.*;
import br.dev.deolho.ingestao.CacheDeLeitura;
import br.dev.deolho.regras.TipoVotacao;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/** Leituras sobre votacoes nominais do Plenario e projetos apresentados. */
@Service
public class ConsultaVotacoes {

    private static final String COLUNAS = """
            v.id, v.data, v.tipo, v.descricao, v.objeto, v.aprovada, v.votos_sim, v.votos_nao, v.votos_outros,
            v.proposicao_id, v.proposicao_titulo, v.proposicao_ementa,
            (select r.texto from resumo_simples r where r.proposicao_id = v.proposicao_id) as resumo_simples,
            (select string_agg(t.tema, '|' order by t.tema) from votacao_tema t where t.votacao_id = v.id) as temas
            """;

    private static final String FILTRO = """
            (cast(:tema as text) is null
                or exists (select 1 from votacao_tema t where t.votacao_id = v.id and t.tema = :tema))
            and (cast(:tipo as text) is null or v.tipo = :tipo)
            and (cast(:de as date) is null or v.data >= :de)
            and (cast(:ate as date) is null or v.data <= :ate)
            """;

    private final NamedParameterJdbcTemplate db;

    ConsultaVotacoes(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    static VotacaoResumo votacao(ResultSet rs) throws SQLException {
        var tipo = TipoVotacao.valueOf(rs.getString("tipo"));
        var temas = rs.getString("temas");
        long proposicao = rs.getLong("proposicao_id");
        return new VotacaoResumo(rs.getString("id"), rs.getObject("data", LocalDate.class), tipo.name(),
                tipo.rotulo(), tipo.explicacao(), rs.getString("descricao"), rs.getString("objeto"),
                (Boolean) rs.getObject("aprovada"), rs.getInt("votos_sim"), rs.getInt("votos_nao"),
                rs.getInt("votos_outros"), rs.wasNull() || proposicao == 0 ? null : proposicao,
                rs.getString("proposicao_titulo"), rs.getString("proposicao_ementa"),
                rs.getString("resumo_simples"),
                temas == null ? List.of() : Arrays.asList(temas.split("\\|")));
    }

    private static MapSqlParameterSource filtros(String tema, String tipo, LocalDate de, LocalDate ate) {
        return new MapSqlParameterSource()
                .addValue("tema", tema, java.sql.Types.VARCHAR)
                .addValue("tipo", tipo, java.sql.Types.VARCHAR)
                .addValue("de", de == null ? null : java.sql.Date.valueOf(de), java.sql.Types.DATE)
                .addValue("ate", ate == null ? null : java.sql.Date.valueOf(ate), java.sql.Types.DATE);
    }

    @Cacheable(cacheNames = CacheDeLeitura.VOTACOES,
            key = "'lista:' + #tema + ':' + #tipo + ':' + #de + ':' + #ate + ':' + #pagina + ':' + #itens")
    public Pagina<VotacaoResumo> votacoes(String tema, String tipo, LocalDate de, LocalDate ate, int pagina, int itens) {
        var params = filtros(tema, tipo, de, ate);
        long total = db.queryForObject("select count(*) from votacao v where " + FILTRO, params, Long.class);
        var lista = db.query("select " + COLUNAS + " from votacao v where " + FILTRO
                        + " order by v.data desc, v.data_hora desc nulls last, v.id limit " + itens
                        + " offset " + (pagina - 1) * itens,
                params, (rs, i) -> votacao(rs));
        return new Pagina<>(lista, pagina, itens, total);
    }

    @Cacheable(cacheNames = CacheDeLeitura.VOTACOES, key = "'detalhe:' + #id")
    public Optional<VotacaoDetalhe> votacao(String id) {
        var params = new MapSqlParameterSource("id", id);
        var votacao = db.query("select " + COLUNAS + " from votacao v where v.id = :id", params, (rs, i) -> votacao(rs));
        if (votacao.isEmpty()) {
            return Optional.empty();
        }
        var votos = db.query("""
                select %s, vo.voto, vo.partido as partido_no_dia
                from voto vo join deputado d on d.id = vo.deputado_id
                where vo.votacao_id = :id order by vo.voto, d.nome
                """.formatted(ConsultaGastos.COLUNAS_DEPUTADO), params,
                (rs, i) -> new VotoDaBancada(ConsultaGastos.deputado(rs), rs.getString("voto"),
                        rs.getString("partido_no_dia")));
        var contagem = db.query("""
                select voto, count(*) as quantidade from voto where votacao_id = :id
                group by voto order by quantidade desc, voto
                """, params, (rs, i) -> new ContagemDeVotos(rs.getString("voto"), rs.getLong("quantidade")));

        List<Fonte> fontes = new ArrayList<>(List.of(Fontes.votacaoNaApi(id), Fontes.votosNaApi(id)));
        if (votacao.getFirst().proposicaoId() != null) {
            fontes.add(Fontes.proposicao(votacao.getFirst().proposicaoId()));
        }
        return Optional.of(new VotacaoDetalhe(votacao.getFirst(), votos, contagem, List.copyOf(fontes)));
    }

    @Cacheable(cacheNames = CacheDeLeitura.VOTACOES, key = "'temas'")
    public List<String> temas() {
        return db.getJdbcTemplate().queryForList("select distinct tema from votacao_tema order by tema", String.class);
    }

    public Pagina<VotoDoDeputado> votosDoDeputado(long deputadoId, String tema, String tipo, int pagina, int itens) {
        var params = filtros(tema, tipo, null, null).addValue("deputado", deputadoId);
        var filtro = FILTRO + " and vo.deputado_id = :deputado";
        long total = db.queryForObject(
                "select count(*) from votacao v join voto vo on vo.votacao_id = v.id where " + filtro, params, Long.class);
        var lista = db.query("select " + COLUNAS + ", vo.voto from votacao v join voto vo on vo.votacao_id = v.id where "
                        + filtro + " order by v.data desc, v.data_hora desc nulls last, v.id limit " + itens
                        + " offset " + (pagina - 1) * itens,
                params, (rs, i) -> new VotoDoDeputado(votacao(rs), rs.getString("voto")));
        return new Pagina<>(lista, pagina, itens, total);
    }

    public Pagina<ProposicaoResumo> proposicoesDoDeputado(long deputadoId, int pagina, int itens) {
        var params = new MapSqlParameterSource("deputado", deputadoId);
        long total = db.queryForObject(
                "select count(*) from proposicao_autor where deputado_id = :deputado", params, Long.class);
        var lista = db.query("""
                select p.id, p.sigla_tipo, p.numero, p.ano, p.ementa, p.data_apresentacao, p.situacao, p.url, a.ordem
                from proposicao p join proposicao_autor a on a.proposicao_id = p.id
                where a.deputado_id = :deputado
                order by p.data_apresentacao desc nulls last, p.id desc limit %d offset %d
                """.formatted(itens, (pagina - 1) * itens), params,
                (rs, i) -> new ProposicaoResumo(rs.getLong("id"),
                        rs.getString("sigla_tipo") + " " + rs.getInt("numero") + "/" + rs.getInt("ano"),
                        rs.getString("ementa"), rs.getObject("data_apresentacao", LocalDate.class),
                        rs.getString("situacao"), rs.getString("url"), rs.getInt("ordem") == 1));
        return new Pagina<>(lista, pagina, itens, total);
    }

    /**
     * As votacoes mais recentes do texto principal de cada projeto, com o voto de cada
     * deputado escolhido. Vazio ("") quando o deputado nao registrou voto.
     */
    List<VotacaoComparada> votacoesLadoALado(List<Long> deputados, int ano, String tema, int quantas) {
        var params = filtros(tema, TipoVotacao.TEXTO_PRINCIPAL.name(), LocalDate.of(ano, 1, 1), LocalDate.of(ano, 12, 31));
        var votacoes = db.query("select " + COLUNAS + " from votacao v where " + FILTRO
                + " order by v.data desc, v.data_hora desc nulls last, v.id limit " + quantas, params, (rs, i) -> votacao(rs));
        if (votacoes.isEmpty()) {
            return List.of();
        }
        var busca = new MapSqlParameterSource()
                .addValue("votacoes", votacoes.stream().map(VotacaoResumo::id).toList())
                .addValue("deputados", deputados);
        Map<String, String> votos = new HashMap<>();
        db.query("select votacao_id, deputado_id, voto from voto where votacao_id in (:votacoes) and deputado_id in (:deputados)",
                busca, rs -> {
                    votos.put(rs.getString("votacao_id") + "/" + rs.getLong("deputado_id"), rs.getString("voto"));
                });
        return votacoes.stream()
                .map(v -> new VotacaoComparada(v,
                        deputados.stream().map(d -> votos.getOrDefault(v.id() + "/" + d, "")).toList()))
                .toList();
    }
}
