package br.dev.deolho.dados;

import br.dev.deolho.camara.DespesaDaCamara;
import java.sql.Date;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DespesaRepo {

    private final JdbcTemplate db;

    DespesaRepo(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<String> hashDoRecorte(long deputadoId, int ano, int mes) {
        return db.queryForList(
                        "select hash_conteudo from recorte_despesa where deputado_id = ? and ano = ? and mes = ?",
                        String.class, deputadoId, ano, mes)
                .stream().findFirst();
    }

    public void marcarConferido(long deputadoId, int ano, int mes) {
        db.update("update recorte_despesa set conferido_em = now() where deputado_id = ? and ano = ? and mes = ?",
                deputadoId, ano, mes);
    }

    /**
     * Troca o mes inteiro do deputado em uma transacao.
     *
     * <p>Por que nao um upsert por id da despesa, como o roteiro previa: a API nao da um id
     * unico por lancamento. Parcelas e estornos de um mesmo bilhete repetem codDocumento, e
     * um lancamento pode sumir (glosa total) entre uma leitura e outra. Trocar o mes
     * inteiro e a unica forma de o banco ficar igual a fonte. Rodar duas vezes da o mesmo
     * resultado, que e a propriedade que o upsert buscava.
     */
    @Transactional
    public void substituirRecorte(long deputadoId, int ano, int mes, List<DespesaDaCamara> despesas,
                                  String hash, String arquivoCru) {
        db.update("delete from despesa where deputado_id = ? and ano = ? and mes = ?", deputadoId, ano, mes);
        db.update("""
                insert into recorte_despesa (deputado_id, ano, mes, total_registros, hash_conteudo, arquivo_cru)
                values (?, ?, ?, ?, ?, ?)
                on conflict (deputado_id, ano, mes) do update set
                    importado_em = now(), conferido_em = now(), total_registros = excluded.total_registros,
                    hash_conteudo = excluded.hash_conteudo, arquivo_cru = excluded.arquivo_cru
                """, deputadoId, ano, mes, despesas.size(), hash, arquivoCru);

        var linhas = new java.util.ArrayList<Object[]>(despesas.size());
        for (int i = 0; i < despesas.size(); i++) {
            var d = despesas.get(i);
            linhas.add(new Object[] {
                deputadoId, ano, mes, i + 1, d.tipoDespesa(), d.categoria(), d.fornecedorNome(),
                d.fornecedorChave(), d.fornecedorDocumento(), d.tipoDocumento(), d.numeroDocumento(),
                d.codDocumento(), d.dataDocumento() == null ? null : Date.valueOf(d.dataDocumento()),
                d.valorDocumento(), d.valorGlosa(), d.valorLiquido(), d.valorLiquidoApi(), d.urlDocumento()
            });
        }
        db.batchUpdate("""
                insert into despesa (deputado_id, ano, mes, posicao, tipo_despesa, categoria, fornecedor_nome,
                                     fornecedor_chave, fornecedor_documento, tipo_documento, numero_documento,
                                     cod_documento, data_documento, valor_documento, valor_glosa, valor_liquido,
                                     valor_liquido_api, url_documento)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, linhas);
    }
}
