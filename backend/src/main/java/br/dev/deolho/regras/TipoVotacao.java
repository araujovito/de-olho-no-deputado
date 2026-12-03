package br.dev.deolho.regras;

import java.text.Normalizer;
import java.util.Locale;

/**
 * O que estava sendo decidido em uma votacao nominal.
 *
 * <p>A maioria das votacoes nominais nao e "o projeto": e um pedido de urgencia, um
 * destaque, um requerimento de adiamento. Mostrar todas como "votou Sim no PL X" passaria
 * uma ideia errada. A classificacao sai do texto oficial do resultado e da abertura; a
 * explicacao e fixa por tipo, escrita uma vez e revisada, nunca gerada por votacao.
 */
public enum TipoVotacao {
    TEXTO_PRINCIPAL("Texto principal",
            "Votação do projeto em si (ou do texto que o substitui). É aqui que se decide se a proposta segue adiante."),
    URGENCIA("Pedido de urgência",
            "Decide só se o projeto pode pular etapas e ser votado mais rápido. Não aprova nem rejeita o conteúdo."),
    DESTAQUE("Destaque (trecho votado em separado)",
            "Depois do texto principal, um trecho ou uma emenda é votado sozinho. O sentido de \"Sim\" e \"Não\" "
                    + "depende do destaque: leia a descrição oficial."),
    EMENDA("Emenda",
            "Votação de uma proposta de mudança no texto do projeto."),
    REQUERIMENTO("Requerimento de procedimento",
            "Pedido sobre o andamento da sessão: adiar, retirar de pauta, encerrar a discussão. Não decide o conteúdo."),
    REDACAO_FINAL("Redação final",
            "Confirma o texto já aprovado, depois de ajustes de redação."),
    OUTRO("Outro tipo de votação",
            "Não conseguimos classificar esta votação automaticamente. Veja a descrição oficial.");

    private final String rotulo;
    private final String explicacao;

    TipoVotacao(String rotulo, String explicacao) {
        this.rotulo = rotulo;
        this.explicacao = explicacao;
    }

    public String rotulo() {
        return rotulo;
    }

    public String explicacao() {
        return explicacao;
    }

    /**
     * @param descricao texto oficial do resultado, ex.: "Aprovado o Requerimento de Urgencia..."
     * @param objeto    texto oficial da abertura, ex.: "Votacao do DTQ 3: Destaque para..."; pode ser vazio
     */
    public static TipoVotacao classificar(String descricao, String objeto) {
        var resultado = normalizar(descricao);
        var abertura = normalizar(objeto);

        if (resultado.contains("REQUERIMENTO DE URGENCIA")) {
            return URGENCIA;
        }
        // "Mantido o texto" e "Suprimido" sao os resultados tipicos de destaque para votacao em separado.
        if (abertura.contains("DESTAQUE") || abertura.contains("DTQ")
                || resultado.contains("DESTAQUE") && !resultado.contains("RESSALVAD")
                || resultado.startsWith("MANTIDO") || resultado.startsWith("MANTIDA")
                || resultado.startsWith("SUPRIMID")) {
            return DESTAQUE;
        }
        if (resultado.contains("REQUERIMENTO")) {
            return REQUERIMENTO;
        }
        if (resultado.contains("REDACAO FINAL")) {
            return REDACAO_FINAL;
        }
        if (resultado.matches("^(APROVAD|REJEITAD)[AO]S? AS? EMENDAS? .*")) {
            return EMENDA;
        }
        // Substitutivo e subemenda substitutiva sao o texto inteiro reescrito, nao uma emenda pontual.
        if (resultado.contains("SUBSTITUTIV") || abertura.contains("TURNO")
                || resultado.contains("TURNO")
                || resultado.matches("^(APROVAD|REJEITAD)[AO] [AO] (PROJETO|PROPOSTA|MEDIDA PROVISORIA).*")) {
            return TEXTO_PRINCIPAL;
        }
        if (resultado.contains("EMENDA")) {
            return EMENDA;
        }
        return OUTRO;
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT)
                .trim();
    }
}
