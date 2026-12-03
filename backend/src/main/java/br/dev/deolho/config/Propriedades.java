package br.dev.deolho.config;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Tudo que muda entre a maquina local, o CI e a AWS fica aqui, e so aqui. */
@ConfigurationProperties("deolho")
public record Propriedades(
        String uf,
        int legislatura,
        LocalDate inicioLegislatura,
        Camara camara,
        Ingestao ingestao,
        Aws aws,
        Cache cache) {

    public record Camara(String apiUrl, String arquivosUrl, Duration intervaloMinimo, int tentativas) {}

    public record Ingestao(
            boolean habilitada,
            String cron,
            int mesesRelidos,
            String fila,
            String filaDescarte,
            String bucket,
            boolean criarRecursos,
            String tokenInterno,
            String salCpf,
            boolean cargaInicial) {}

    public record Aws(String region, String endpoint) {}

    public record Cache(Duration validade) {}

    public YearMonth primeiroMes() {
        return YearMonth.from(inicioLegislatura);
    }
}
