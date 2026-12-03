package br.dev.deolho.regras;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reconstroi, a partir do historico da Camara, os periodos em que o deputado esteve no
 * exercicio do mandato.
 *
 * <p>O historico e uma sequencia de mudancas de situacao ("Exercicio", "Licenca",
 * "Afastado", "Fim de Mandato", "Suplencia"...). Um periodo abre quando a situacao passa a
 * "Exercicio" e fecha na primeira mudanca para qualquer outra.
 */
public final class PeriodosDeMandato {

    public record Evento(LocalDateTime quando, String situacao) {}

    /** {@code fim} nulo significa que o deputado segue em exercicio. */
    public record Periodo(LocalDate inicio, LocalDate fim) {}

    private static final String EXERCICIO = "Exercício";

    private PeriodosDeMandato() {}

    public static List<Periodo> de(List<Evento> eventos) {
        var ordenados = eventos.stream()
                .filter(e -> e.quando() != null && e.situacao() != null && !e.situacao().isBlank())
                .sorted(Comparator.comparing(Evento::quando))
                .toList();

        List<Periodo> periodos = new ArrayList<>();
        LocalDate aberto = null;
        for (var evento : ordenados) {
            boolean emExercicio = EXERCICIO.equalsIgnoreCase(evento.situacao().trim());
            if (emExercicio && aberto == null) {
                aberto = evento.quando().toLocalDate();
            } else if (!emExercicio && aberto != null) {
                periodos.add(new Periodo(aberto, evento.quando().toLocalDate()));
                aberto = null;
            }
        }
        if (aberto != null) {
            periodos.add(new Periodo(aberto, null));
        }
        return periodos;
    }
}
