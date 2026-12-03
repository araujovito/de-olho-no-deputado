package br.dev.deolho.ingestao;

/**
 * Uma unidade de trabalho na fila. Pequena de proposito: a mensagem diz o que buscar, nao
 * carrega os dados. Assim uma tarefa repetida relê a Camara e chega ao mesmo resultado.
 */
public record Tarefa(Tipo tipo, Long deputadoId, int ano, Integer mes, long sincronizacaoId) {

    public enum Tipo { DESPESAS, VOTACOES, PROPOSICOES }

    public static Tarefa despesas(long deputadoId, int ano, int mes, long sincronizacaoId) {
        return new Tarefa(Tipo.DESPESAS, deputadoId, ano, mes, sincronizacaoId);
    }

    public static Tarefa votacoes(int ano, long sincronizacaoId) {
        return new Tarefa(Tipo.VOTACOES, null, ano, null, sincronizacaoId);
    }

    public static Tarefa proposicoes(int ano, long sincronizacaoId) {
        return new Tarefa(Tipo.PROPOSICOES, null, ano, null, sincronizacaoId);
    }
}
