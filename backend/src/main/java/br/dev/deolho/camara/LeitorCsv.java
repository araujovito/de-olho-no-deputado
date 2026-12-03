package br.dev.deolho.camara;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

/** Le os arquivos anuais da Camara (CSV com ponto e virgula, aspas e BOM) linha a linha. */
public final class LeitorCsv {

    private static final CSVFormat FORMATO = CSVFormat.DEFAULT.builder()
            .setDelimiter(';')
            .setQuote('"')
            .setHeader()
            .setSkipHeaderRecord(true)
            .build();

    private LeitorCsv() {}

    /** Os arquivos passam de 40 MB: nunca viram lista na memoria, cada linha e entregue e esquecida. */
    public static void ler(Path arquivo, Consumer<CSVRecord> linha) {
        try (BufferedReader leitor = Files.newBufferedReader(arquivo, StandardCharsets.UTF_8)) {
            leitor.mark(1);
            if (leitor.read() != '﻿') {
                leitor.reset();
            }
            try (var csv = FORMATO.parse(leitor)) {
                for (var registro : csv) {
                    linha.accept(registro);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler " + arquivo.getFileName(), e);
        }
    }
}
