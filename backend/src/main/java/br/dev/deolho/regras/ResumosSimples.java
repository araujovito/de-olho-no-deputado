package br.dev.deolho.regras;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Le o arquivo de frases em linguagem simples (resumos-simples.tsv).
 *
 * <p>As frases sao texto do projeto, nao da Camara, e por isso vivem em um arquivo
 * versionado: cada frase tem autor, data e historico de revisao no git, e pode ser
 * contestada e corrigida como qualquer linha de codigo. As regras de escrita estao no
 * cabecalho do proprio arquivo.
 */
public final class ResumosSimples {

    /** Frase longa demais deixa de ser simples; o limite obriga a escolher o essencial. */
    public static final int TAMANHO_MAXIMO = 260;

    private ResumosSimples() {}

    /** @return id da proposicao -> frase, na ordem do arquivo */
    public static Map<Long, String> ler(InputStream arquivo) {
        Map<Long, String> resumos = new LinkedHashMap<>();
        try (var leitor = new BufferedReader(new InputStreamReader(arquivo, StandardCharsets.UTF_8))) {
            String linha;
            int numero = 0;
            while ((linha = leitor.readLine()) != null) {
                numero++;
                if (linha.isBlank() || linha.startsWith("#")) {
                    continue;
                }
                var campos = linha.split("\t");
                if (campos.length != 3) {
                    throw new IllegalArgumentException("Linha " + numero + ": esperados 3 campos separados por TAB");
                }
                long id = Long.parseLong(campos[0].trim());
                var texto = campos[2].trim();
                if (texto.isEmpty() || texto.length() > TAMANHO_MAXIMO) {
                    throw new IllegalArgumentException(
                            "Linha " + numero + ": a frase deve ter de 1 a " + TAMANHO_MAXIMO + " caracteres");
                }
                if (resumos.put(id, texto) != null) {
                    throw new IllegalArgumentException("Linha " + numero + ": proposicao " + id + " repetida");
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return resumos;
    }
}
