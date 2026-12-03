package br.dev.deolho.camara;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.nio.file.Path;

/**
 * A unica porta de saida para a internet. Existe para que os testes troquem a rede por
 * respostas gravadas, sem subir servidor falso.
 */
public interface Transporte {

    /** GET que devolve JSON. Erros de rede ou HTTP viram {@link FalhaTemporaria} quando vale tentar de novo. */
    JsonNode json(URI uri);

    /** Baixa um arquivo grande direto para o disco, sem carrega-lo na memoria. */
    void baixar(URI uri, Path destino);

    /** Falha em que tentar de novo faz sentido: 429, 5xx, tempo esgotado. */
    class FalhaTemporaria extends RuntimeException {
        public FalhaTemporaria(String mensagem, Throwable causa) {
            super(mensagem, causa);
        }
    }
}
