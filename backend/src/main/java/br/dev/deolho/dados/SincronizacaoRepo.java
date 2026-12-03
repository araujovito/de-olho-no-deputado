package br.dev.deolho.dados;

import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Diario da ingestao: quando rodou, quanto mudou, o que falhou. E publico na API. */
@Repository
public class SincronizacaoRepo {

    public record Sincronizacao(
            long id,
            String origem,
            OffsetDateTime iniciadaEm,
            OffsetDateTime concluidaEm,
            int tarefasTotal,
            int tarefasFeitas,
            int registrosNovos,
            int registrosAlterados,
            int erros) implements java.io.Serializable {}

    private final JdbcTemplate db;

    SincronizacaoRepo(JdbcTemplate db) {
        this.db = db;
    }

    public long abrir(String origem) {
        return db.queryForObject("insert into sincronizacao (origem) values (?) returning id", Long.class, origem);
    }

    public void somarContagem(long id, int novos, int alterados) {
        db.update("""
                update sincronizacao
                set registros_novos = registros_novos + ?, registros_alterados = registros_alterados + ?
                where id = ?
                """, novos, alterados, id);
    }

    public void definirTotalDeTarefas(long id, int total) {
        db.update("update sincronizacao set tarefas_total = ? where id = ?", total, id);
        fecharSeTerminou(id);
    }

    public void tarefaConcluida(long id, int novos, int alterados) {
        db.update("""
                update sincronizacao
                set tarefas_feitas = tarefas_feitas + 1,
                    registros_novos = registros_novos + ?, registros_alterados = registros_alterados + ?
                where id = ?
                """, novos, alterados, id);
        fecharSeTerminou(id);
    }

    /** Tarefa que esgotou as tentativas: conta como encerrada, com erro. */
    public void tarefaDescartada(long id, String erro) {
        db.update("""
                update sincronizacao
                set tarefas_feitas = tarefas_feitas + 1, erros = erros + 1, ultimo_erro = ?
                where id = ?
                """, resumir(erro), id);
        fecharSeTerminou(id);
    }

    public void registrarErro(long id, String erro) {
        db.update("update sincronizacao set ultimo_erro = ? where id = ?", resumir(erro), id);
    }

    private void fecharSeTerminou(long id) {
        db.update("""
                update sincronizacao set concluida_em = now()
                where id = ? and concluida_em is null and tarefas_total > 0 and tarefas_feitas >= tarefas_total
                """, id);
    }

    public List<Sincronizacao> ultimas(int quantas) {
        return db.query("""
                select id, origem, iniciada_em, concluida_em, tarefas_total, tarefas_feitas,
                       registros_novos, registros_alterados, erros
                from sincronizacao order by id desc limit ?
                """,
                (rs, i) -> new Sincronizacao(
                        rs.getLong("id"), rs.getString("origem"),
                        rs.getObject("iniciada_em", OffsetDateTime.class),
                        rs.getObject("concluida_em", OffsetDateTime.class),
                        rs.getInt("tarefas_total"), rs.getInt("tarefas_feitas"),
                        rs.getInt("registros_novos"), rs.getInt("registros_alterados"), rs.getInt("erros")),
                quantas);
    }

    private static String resumir(String erro) {
        return erro == null ? null : erro.substring(0, Math.min(erro.length(), 500));
    }
}
