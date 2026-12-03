package br.dev.deolho.api;

import br.dev.deolho.api.Dto.*;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.ingestao.CacheDeLeitura;
import br.dev.deolho.regras.Categoria;
import br.dev.deolho.regras.Cota;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/** Comparacao lado a lado e os dados gerais que a frente precisa para montar filtros. */
@Service
public class ConsultaGeral {

    private final NamedParameterJdbcTemplate db;
    private final ConsultaGastos gastos;
    private final ConsultaVotacoes votacoes;
    private final Propriedades p;

    ConsultaGeral(NamedParameterJdbcTemplate db, ConsultaGastos gastos, ConsultaVotacoes votacoes, Propriedades p) {
        this.db = db;
        this.gastos = gastos;
        this.votacoes = votacoes;
        this.p = p;
    }

    /** @return vazio se algum dos ids nao for de um deputado conhecido */
    @Cacheable(cacheNames = CacheDeLeitura.BANCADA, key = "'comparar:' + #ids + ':' + #ano + ':' + #tema")
    public Optional<Comparacao> comparar(List<Long> ids, int ano, String tema) {
        List<Comparado> comparados = new ArrayList<>();
        for (long id : ids) {
            var params = new MapSqlParameterSource().addValue("id", id).addValue("ano", ano);
            var deputado = db.query("select " + ConsultaGastos.COLUNAS_DEPUTADO + " from deputado d where d.id = :id",
                    params, (rs, i) -> ConsultaGastos.deputado(rs));
            if (deputado.isEmpty()) {
                return Optional.empty();
            }
            var categorias = gastos.categorias("deputado_id = :id and ano = :ano", params);
            long proposicoes = db.queryForObject(
                    "select count(*) from proposicao_autor where deputado_id = :id", params, Long.class);
            comparados.add(new Comparado(deputado.getFirst(), ConsultaGastos.somar(categorias),
                    categorias.stream().mapToLong(ValorPorCategoria::notas).sum(), categorias,
                    gastos.participacao(id, ano), proposicoes));
        }
        return Optional.of(new Comparacao(ano, gastos.limite(12), comparados,
                votacoes.votacoesLadoALado(ids, ano, tema, 15),
                List.of(Fontes.cota(), Fontes.arquivosDaCota(ano), Fontes.arquivosDeVotacao())));
    }

    @Cacheable(cacheNames = CacheDeLeitura.BANCADA, key = "'meta'")
    public Meta meta() {
        var jdbc = db.getJdbcTemplate();
        var primeiro = new MesDisponivel(p.primeiroMes().getYear(), p.primeiroMes().getMonthValue());
        // "Ultimo mes" e o ultimo com alguma nota, nao o mes do calendario: no dia 1 o mes novo ainda esta vazio.
        var ultimo = jdbc.query("select ano, mes from despesa order by ano desc, mes desc limit 1",
                (rs, i) -> new MesDisponivel(rs.getInt("ano"), rs.getInt("mes")))
                .stream().findFirst().orElse(primeiro);
        return new Meta(p.uf(), p.legislatura(),
                Cota.limiteMensal(p.uf()).orElse(null), Cota.FONTE, Cota.CONFERIDO_EM,
                primeiro, ultimo, Categoria.todas(), votacoes.temas(),
                jdbc.queryForObject("select count(*) from deputado", Long.class),
                jdbc.queryForObject("select count(*) from deputado where em_exercicio", Long.class),
                jdbc.queryForObject("select count(*) from despesa", Long.class),
                jdbc.queryForObject("select count(*) from votacao", Long.class),
                gastos.atualizadoEm());
    }
}
