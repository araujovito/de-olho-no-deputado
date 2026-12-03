package br.dev.deolho.dados;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class VotacaoRepo {

    public record Votacao(
            String id,
            LocalDate data,
            LocalDateTime dataHora,
            String descricao,
            String objeto,
            String tipo,
            Boolean aprovada,
            int votosSim,
            int votosNao,
            int votosOutros,
            Long proposicaoId,
            String proposicaoTitulo,
            String proposicaoEmenta) {}

    public record Voto(long deputadoId, String voto, String partido) {}

    public record PendenteDeTema(String votacaoId, long proposicaoId) {}

    private final JdbcTemplate db;

    VotacaoRepo(JdbcTemplate db) {
        this.db = db;
    }

    public Set<String> idsDoAno(int ano) {
        return new HashSet<>(db.queryForList(
                "select id from votacao where extract(year from data) = ?", String.class, ano));
    }

    /** Grava a votacao e troca os votos da bancada nela. Rodar de novo nao duplica. */
    @Transactional
    public void salvar(Votacao v, List<Voto> votos) {
        db.update("""
                insert into votacao (id, data, data_hora, descricao, objeto, tipo, aprovada, votos_sim, votos_nao,
                                     votos_outros, proposicao_id, proposicao_titulo, proposicao_ementa)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (id) do update set
                    data = excluded.data, data_hora = excluded.data_hora, descricao = excluded.descricao,
                    objeto = excluded.objeto, tipo = excluded.tipo, aprovada = excluded.aprovada,
                    votos_sim = excluded.votos_sim, votos_nao = excluded.votos_nao,
                    votos_outros = excluded.votos_outros, proposicao_titulo = excluded.proposicao_titulo,
                    proposicao_ementa = excluded.proposicao_ementa,
                    -- trocou a proposicao ligada: os temas antigos nao valem mais
                    temas_consultados = votacao.temas_consultados
                        and votacao.proposicao_id is not distinct from excluded.proposicao_id,
                    proposicao_id = excluded.proposicao_id
                """,
                v.id(), Date.valueOf(v.data()), v.dataHora() == null ? null : Timestamp.valueOf(v.dataHora()),
                v.descricao(), v.objeto(), v.tipo(), v.aprovada(), v.votosSim(), v.votosNao(), v.votosOutros(),
                v.proposicaoId(), v.proposicaoTitulo(), v.proposicaoEmenta());

        db.update("delete from voto where votacao_id = ?", v.id());
        db.batchUpdate("insert into voto (votacao_id, deputado_id, voto, partido) values (?, ?, ?, ?)",
                votos.stream().map(x -> new Object[] {v.id(), x.deputadoId(), x.voto(), x.partido()}).toList());
    }

    public List<PendenteDeTema> pendentesDeTema() {
        return db.query("""
                select id, proposicao_id from votacao
                where not temas_consultados and proposicao_id is not null
                order by data
                """, (rs, i) -> new PendenteDeTema(rs.getString(1), rs.getLong(2)));
    }

    @Transactional
    public void gravarTemas(String votacaoId, List<String> temas) {
        db.update("delete from votacao_tema where votacao_id = ?", votacaoId);
        for (var tema : temas) {
            db.update("insert into votacao_tema (votacao_id, tema) values (?, ?) on conflict do nothing",
                    votacaoId, tema);
        }
        db.update("update votacao set temas_consultados = true where id = ?", votacaoId);
    }
}
