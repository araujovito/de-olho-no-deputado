package br.dev.deolho.regras;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/**
 * Traduz o "tipo de despesa" da Camara para uma categoria em linguagem simples.
 *
 * <p>A Camara tem cerca de vinte tipos, varios deles variacoes do mesmo assunto (quatro
 * tipos de passagem aerea, por exemplo). O texto original nunca e descartado: fica
 * gravado ao lado, e a tela mostra os dois.
 */
public final class Categoria {

    public static final String OUTROS = "Outros";

    private record Regra(String trecho, String categoria) {}

    /** A ordem importa: a primeira regra que casar vence. */
    private static final List<Regra> REGRAS = List.of(
            // Parte da cota que o deputado usa para completar o auxilio-moradia.
            new Regra("MORADIA", "Complemento do auxílio-moradia"),
            new Regra("PASSAGE", "Passagens"),
            new Regra("COMBUSTIVE", "Combustível"),
            new Regra("DIVULGACAO", "Divulgação do mandato"),
            new Regra("ESCRITORIO", "Escritório"),
            new Regra("HOSPEDAGEM", "Hospedagem"),
            new Regra("ALIMENTACAO", "Alimentação"),
            new Regra("TELEFONIA", "Telefonia"),
            new Regra("SEGURANCA", "Segurança"),
            new Regra("CURSO", "Cursos e eventos"),
            new Regra("LOCACAO OU FRETAMENTO", "Aluguel de veículos"),
            new Regra("TAXI", "Táxi, pedágio e estacionamento"),
            new Regra("CONSULTORIA", "Consultorias e pesquisas"),
            new Regra("POSTAIS", "Correios"),
            new Regra("ASSINATURA", "Assinaturas de publicações"));

    private Categoria() {}

    public static String de(String tipoDespesa) {
        var texto = semAcento(tipoDespesa);
        for (var regra : REGRAS) {
            if (texto.contains(regra.trecho())) {
                return regra.categoria();
            }
        }
        return OUTROS;
    }

    public static List<String> todas() {
        var nomes = new java.util.ArrayList<>(REGRAS.stream().map(Regra::categoria).toList());
        nomes.add(OUTROS);
        return List.copyOf(nomes);
    }

    private static String semAcento(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
    }
}
