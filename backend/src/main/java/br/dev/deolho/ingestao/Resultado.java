package br.dev.deolho.ingestao;

/** Quantos registros uma tarefa criou e quantos trocou. */
public record Resultado(int novos, int alterados) {

    public static final Resultado SEM_MUDANCA = new Resultado(0, 0);

    public boolean mudouAlgo() {
        return novos > 0 || alterados > 0;
    }
}
