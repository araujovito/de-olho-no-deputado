package br.dev.deolho.camara;

import br.dev.deolho.regras.Categoria;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;

/**
 * Um lancamento da cota parlamentar, ja conferido e normalizado.
 *
 * <p>Tres decisoes ficam concentradas aqui, e estao explicadas em docs/conciliacao.md e
 * docs/decisoes.md:
 * <ol>
 *   <li>o sinal do valor liquido (a API inverte o sinal dos reembolsos);</li>
 *   <li>CPF de fornecedor pessoa fisica nunca e gravado inteiro;</li>
 *   <li>so guardamos link de documento que aponte para a propria Camara.</li>
 * </ol>
 */
public record DespesaDaCamara(
        String tipoDespesa,
        String categoria,
        String fornecedorNome,
        String fornecedorChave,
        String fornecedorDocumento,
        String tipoDocumento,
        String numeroDocumento,
        String codDocumento,
        LocalDate dataDocumento,
        BigDecimal valorDocumento,
        BigDecimal valorGlosa,
        BigDecimal valorLiquido,
        BigDecimal valorLiquidoApi,
        String urlDocumento) {

    /** @param salCpf segredo misturado ao CPF antes do hash; sem ele, o hash de 11 digitos seria revertido por forca bruta */
    public static DespesaDaCamara de(JsonNode n, int anoEsperado, int mesEsperado, String salCpf) {
        if (n.path("ano").asInt() != anoEsperado || n.path("mes").asInt() != mesEsperado) {
            throw new CamaraIndisponivelException("Despesa fora do mes pedido: " + anoEsperado + "/" + mesEsperado);
        }
        var tipo = n.path("tipoDespesa").asText("").trim();
        if (tipo.isEmpty()) {
            throw new CamaraIndisponivelException("Despesa sem tipo");
        }
        // Valor ausente nao e zero: zero entraria na soma como se fosse um dado.
        var liquidoApi = valor(n, "valorLiquido");
        var documento = valor(n, "valorDocumento");
        var glosa = n.path("valorGlosa").isNumber() ? valor(n, "valorGlosa") : BigDecimal.ZERO.setScale(2);

        var fornecedor = Fornecedor.de(n.path("nomeFornecedor").asText(""), n.path("cnpjCpfFornecedor").asText(""), salCpf);
        return new DespesaDaCamara(
                tipo,
                Categoria.de(tipo),
                fornecedor.nome(),
                fornecedor.chave(),
                fornecedor.documento(),
                textoOuNulo(n, "tipoDocumento"),
                textoOuNulo(n, "numDocumento"),
                textoOuNulo(n, "codDocumento"),
                data(n.path("dataDocumento").asText("")),
                documento,
                glosa,
                liquidoNormalizado(documento, liquidoApi),
                liquidoApi,
                linkOficial(n.path("urlDocumento").asText("")));
    }

    /**
     * A API devolve o valor liquido dos reembolsos com sinal negativo, embora o valor do
     * documento venha positivo e o arquivo anual da propria Camara traga o mesmo
     * lancamento positivo. Somar o campo como vem da um total sem relacao com o portal.
     *
     * <p>O sinal confiavel e o do valor do documento: positivo para gasto, negativo para
     * credito (bilhete aereo cancelado ou remarcado). O modulo confiavel e o do liquido,
     * que ja desconta a glosa.
     */
    static BigDecimal liquidoNormalizado(BigDecimal valorDocumento, BigDecimal liquidoApi) {
        if (valorDocumento.signum() == 0) {
            return liquidoApi;
        }
        var modulo = liquidoApi.abs();
        return valorDocumento.signum() < 0 ? modulo.negate() : modulo;
    }

    private static BigDecimal valor(JsonNode n, String campo) {
        var v = n.path(campo);
        if (!v.isNumber()) {
            throw new CamaraIndisponivelException("Despesa sem " + campo);
        }
        return v.decimalValue().setScale(2, RoundingMode.HALF_EVEN);
    }

    private static String textoOuNulo(JsonNode n, String campo) {
        var texto = n.path(campo).asText("").trim();
        return texto.isEmpty() ? null : texto;
    }

    private static LocalDate data(String texto) {
        // Vem como 2026-10-06T00:00:00; algumas despesas (telefonia funcional) nao tem data.
        return texto.length() >= 10 ? LocalDate.parse(texto.substring(0, 10)) : null;
    }

    private static String linkOficial(String texto) {
        if (texto.isBlank()) {
            return null;
        }
        try {
            var uri = URI.create(texto.trim());
            var host = uri.getHost();
            boolean daCamara = host != null && (host.equals("camara.leg.br") || host.endsWith(".camara.leg.br"));
            return "https".equals(uri.getScheme()) && daCamara ? uri.toString() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Identificacao do fornecedor, com o CPF protegido. */
    record Fornecedor(String nome, String chave, String documento) {

        static Fornecedor de(String nomeBruto, String documentoBruto, String salCpf) {
            var nome = nomeBruto.trim().isEmpty() ? null : nomeBruto.trim().replaceAll("\\s+", " ");
            var digitos = documentoBruto.replaceAll("\\D", "");

            if (digitos.length() == 14) {
                // CNPJ e dado de empresa: publico e necessario para somar por fornecedor.
                return new Fornecedor(nome, digitos, formatarCnpj(digitos));
            }
            if (digitos.length() == 11) {
                // CPF e dado pessoal. Para agrupar basta um hash; para exibir, a mascara
                // usada pelo proprio governo federal no Portal da Transparencia.
                var mascarado = "***." + digitos.substring(3, 6) + "." + digitos.substring(6, 9) + "-**";
                return new Fornecedor(nome, "cpf:" + sha256(salCpf + ":" + digitos).substring(0, 24), mascarado);
            }
            // Sem documento (ex.: "CELULAR FUNCIONAL"): agrupa pelo nome.
            return new Fornecedor(nome, nome == null ? null : "nome:" + nome.toUpperCase(), null);
        }

        private static String formatarCnpj(String d) {
            return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/"
                    + d.substring(8, 12) + "-" + d.substring(12);
        }
    }

    public static String sha256(String texto) {
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
