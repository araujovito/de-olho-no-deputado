package br.dev.deolho.camara;

/** A Camara nao respondeu, ou respondeu algo que nao da para confiar. */
public class CamaraIndisponivelException extends RuntimeException {

    public CamaraIndisponivelException(String mensagem) {
        super(mensagem);
    }

    public CamaraIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
