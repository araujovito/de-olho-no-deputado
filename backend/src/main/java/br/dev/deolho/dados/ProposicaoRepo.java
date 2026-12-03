package br.dev.deolho.dados;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ProposicaoRepo {

    public record Proposicao(
            long id,
            String siglaTipo,
            int numero,
            int ano,
            String ementa,
            LocalDate dataApresentacao,
            String situacao,
            String url) {}

    public record Autor(long deputadoId, Integer ordem) {}

    private final JdbcTemplate db;

    ProposicaoRepo(JdbcTemplate db) {
        this.db = db;
    }

    /** @return true se a proposicao ainda nao existia */
    @Transactional
    public boolean salvar(Proposicao p, List<Autor> autores) {
        boolean nova = db.queryForObject("select count(*) from proposicao where id = ?", Integer.class, p.id()) == 0;
        db.update("""
                insert into proposicao (id, sigla_tipo, numero, ano, ementa, data_apresentacao, situacao, url)
                values (?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (id) do update set
                    sigla_tipo = excluded.sigla_tipo, numero = excluded.numero, ano = excluded.ano,
                    ementa = excluded.ementa, data_apresentacao = excluded.data_apresentacao,
                    situacao = excluded.situacao, url = excluded.url
                """,
                p.id(), p.siglaTipo(), p.numero(), p.ano(), p.ementa(),
                p.dataApresentacao() == null ? null : Date.valueOf(p.dataApresentacao()), p.situacao(), p.url());

        db.update("delete from proposicao_autor where proposicao_id = ?", p.id());
        for (var a : autores) {
            db.update("""
                    insert into proposicao_autor (proposicao_id, deputado_id, ordem) values (?, ?, ?)
                    on conflict do nothing
                    """, p.id(), a.deputadoId(), a.ordem());
        }
        return nova;
    }
}
