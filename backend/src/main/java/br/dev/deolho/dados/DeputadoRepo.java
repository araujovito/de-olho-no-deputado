package br.dev.deolho.dados;

import br.dev.deolho.regras.PeriodosDeMandato.Periodo;
import java.sql.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DeputadoRepo {

    public record Deputado(
            long id,
            String nome,
            String nomeCivil,
            String partido,
            String uf,
            String fotoUrl,
            String email,
            String situacao,
            String condicaoEleitoral,
            boolean emExercicio) {}

    private final JdbcTemplate db;

    DeputadoRepo(JdbcTemplate db) {
        this.db = db;
    }

    /** @return true se o deputado ainda nao existia */
    @Transactional
    public boolean salvar(Deputado d, List<Periodo> periodos) {
        boolean novo = db.queryForObject("select count(*) from deputado where id = ?", Integer.class, d.id()) == 0;
        db.update("""
                insert into deputado (id, nome, nome_civil, partido, uf, foto_url, email, situacao,
                                      condicao_eleitoral, em_exercicio)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (id) do update set
                    nome = excluded.nome, nome_civil = excluded.nome_civil, partido = excluded.partido,
                    uf = excluded.uf, foto_url = excluded.foto_url, email = excluded.email,
                    situacao = excluded.situacao, condicao_eleitoral = excluded.condicao_eleitoral,
                    em_exercicio = excluded.em_exercicio, atualizado_em = now()
                """,
                d.id(), d.nome(), d.nomeCivil(), d.partido(), d.uf(), d.fotoUrl(), d.email(), d.situacao(),
                d.condicaoEleitoral(), d.emExercicio());

        db.update("delete from mandato_periodo where deputado_id = ?", d.id());
        for (var p : periodos) {
            db.update("insert into mandato_periodo (deputado_id, inicio, fim) values (?, ?, ?) on conflict do nothing",
                    d.id(), Date.valueOf(p.inicio()), p.fim() == null ? null : Date.valueOf(p.fim()));
        }
        return novo;
    }

    public Set<Long> ids() {
        return new HashSet<>(db.queryForList("select id from deputado", Long.class));
    }
}
