package br.dev.deolho.regras;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * Limite mensal da cota parlamentar por UF.
 *
 * <p>Valores copiados em 03/12/2026 da pagina oficial indicada em {@link #FONTE}. O valor
 * muda por estado porque considera o preco das passagens ate Brasilia. O que sobra em um
 * mes pode ser usado nos seguintes, dentro do mesmo ano; por isso um mes acima do limite
 * mensal nao significa, por si so, que o limite foi ultrapassado.
 *
 * <p>A Camara nao publica este valor na API. Quando a Mesa Diretora reajustar a cota,
 * esta tabela precisa ser atualizada a mao.
 */
public final class Cota {

    public static final String FONTE = "https://www.camara.leg.br/cota-parlamentar/";
    public static final String CONFERIDO_EM = "2026-12-03";

    private static final Map<String, String> LIMITE_MENSAL = Map.ofEntries(
            Map.entry("AC", "57359.87"), Map.entry("AL", "53164.36"), Map.entry("AM", "56151.46"),
            Map.entry("AP", "55929.26"), Map.entry("BA", "50965.29"), Map.entry("CE", "54879.34"),
            Map.entry("DF", "41612.55"), Map.entry("ES", "49160.15"), Map.entry("GO", "46979.73"),
            Map.entry("MA", "54537.99"), Map.entry("MG", "47645.91"), Map.entry("MS", "52707.93"),
            Map.entry("MT", "51439.83"), Map.entry("PA", "54624.17"), Map.entry("PB", "54402.48"),
            Map.entry("PE", "53997.81"), Map.entry("PI", "53195.84"), Map.entry("PR", "50807.19"),
            Map.entry("RJ", "47267.41"), Map.entry("RN", "55198.09"), Map.entry("RO", "56267.90"),
            Map.entry("RR", "58474.70"), Map.entry("RS", "53086.78"), Map.entry("SC", "51951.42"),
            Map.entry("SE", "52248.86"), Map.entry("SP", "48727.46"), Map.entry("TO", "51525.80"));

    private Cota() {}

    public static Optional<BigDecimal> limiteMensal(String uf) {
        return Optional.ofNullable(LIMITE_MENSAL.get(uf)).map(BigDecimal::new);
    }
}
