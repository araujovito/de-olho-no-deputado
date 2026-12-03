package br.dev.deolho.ingestao;

import br.dev.deolho.camara.Transporte;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Uma Camara dos Deputados de bolso para o teste de integracao: tres deputados (dois em
 * exercicio e um suplente que ja saiu), um mes de despesas e uma votacao nominal.
 *
 * <p>Responde nos mesmos formatos da API e dos arquivos reais, entao o codigo de producao
 * roda inteiro, do cliente HTTP para dentro.
 */
class CamaraDeMentira implements Transporte {

    static final long ALFA = 1001;
    static final long BETA = 1002;
    static final long SUPLENTE = 1003;

    final YearMonth mes = YearMonth.now(Planejador.BRASILIA);
    final AtomicBoolean foraDoAr = new AtomicBoolean(false);
    final List<URI> chamadas = new ArrayList<>();
    /** Despesas de ALFA no mes corrente; o teste troca para simular uma nota nova. */
    volatile String despesasDeAlfa;

    private final ObjectMapper json = new ObjectMapper();

    CamaraDeMentira() {
        despesasDeAlfa = despesasIniciais();
    }

    String despesasIniciais() {
        // Um reembolso com o sinal invertido pela API e um credito de bilhete cancelado.
        return "[" + despesa("TELEFONIA", 300.00, -300.00, "CLARO", "40432544000147", "https://www.camara.leg.br/nota/1.pdf")
                + "," + despesa("PASSAGEM AÉREA - SIGEPA", 1000.00, 1000.00, "Gol", "07575651000159", null)
                + "," + despesa("PASSAGEM AÉREA - SIGEPA", -400.00, -400.00, "Gol", "07575651000159", null)
                + "," + despesa("MANUTENÇÃO DE ESCRITÓRIO DE APOIO À ATIVIDADE PARLAMENTAR", 2000.00, -2000.00,
                        "Fulano de Tal", "12345678901", null)
                + "]";
    }

    String despesa(String tipo, double documento, double liquido, String fornecedor, String doc, String url) {
        return """
                {"ano":%d,"mes":%d,"tipoDespesa":"%s","codDocumento":"x","tipoDocumento":"Nota Fiscal",
                 "dataDocumento":"%s-05T00:00:00","numDocumento":"77","valorDocumento":%s,"urlDocumento":%s,
                 "nomeFornecedor":"%s","cnpjCpfFornecedor":"%s","valorLiquido":%s,"valorGlosa":0.0}
                """.formatted(mes.getYear(), mes.getMonthValue(), tipo, mes, documento,
                url == null ? "null" : "\"" + url + "\"", fornecedor, doc, liquido);
    }

    @Override
    public JsonNode json(URI uri) {
        chamadas.add(uri);
        if (foraDoAr.get()) {
            throw new FalhaTemporaria("HTTP 503 em " + uri, null);
        }
        var caminho = uri.getPath().replace("/api/v2/", "");
        var consulta = uri.getQuery() == null ? "" : uri.getQuery();
        try {
            return json.readTree(responder(caminho, consulta));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String responder(String caminho, String consulta) {
        if (caminho.equals("deputados")) {
            // Com idLegislatura a API real repete quem trocou de partido: ALFA aparece duas vezes.
            var ids = consulta.contains("idLegislatura") ? List.of(ALFA, ALFA, BETA, SUPLENTE) : List.of(ALFA, BETA);
            return "{\"dados\":[" + String.join(",", ids.stream().map(id -> "{\"id\":" + id + "}").toList())
                    + "],\"links\":[]}";
        }
        if (caminho.matches("deputados/\\d+")) {
            long id = Long.parseLong(caminho.substring(10));
            return """
                    {"dados":{"id":%d,"nomeCivil":"NOME CIVIL %d","ultimoStatus":{"nome":"Deputado %d",
                     "nomeEleitoral":"Deputado %d","siglaPartido":"%s","siglaUf":"RJ","urlFoto":null,"email":null,
                     "situacao":"%s","condicaoEleitoral":"%s"}},"links":[]}
                    """.formatted(id, id, id, id, id == BETA ? "PB" : "PA",
                    id == SUPLENTE ? "Fim de Mandato" : "Exercício", id == SUPLENTE ? "Suplente" : "Titular");
        }
        if (caminho.matches("deputados/\\d+/historico")) {
            long id = Long.parseLong(caminho.split("/")[1]);
            var eventos = id == SUPLENTE
                    ? "{\"dataHora\":\"2023-03-01T10:00\",\"idLegislatura\":57,\"situacao\":\"Exercício\"},"
                      + "{\"dataHora\":\"2023-06-30T10:00\",\"idLegislatura\":57,\"situacao\":\"Fim de Mandato\"}"
                    : "{\"dataHora\":\"2023-02-01T00:00\",\"idLegislatura\":57,\"situacao\":null},"
                      + "{\"dataHora\":\"2023-02-01T12:05\",\"idLegislatura\":57,\"situacao\":\"Exercício\"},"
                      + "{\"dataHora\":\"2019-02-01T12:05\",\"idLegislatura\":56,\"situacao\":\"Exercício\"}";
            return "{\"dados\":[" + eventos + "],\"links\":[]}";
        }
        if (caminho.matches("deputados/\\d+/despesas")) {
            long id = Long.parseLong(caminho.split("/")[1]);
            boolean mesCorrente = consulta.contains("ano=" + mes.getYear() + "&mes=" + mes.getMonthValue() + "&");
            if (id == ALFA && mesCorrente) {
                return "{\"dados\":" + despesasDeAlfa + ",\"links\":[]}";
            }
            if (id == BETA && mesCorrente) {
                return "{\"dados\":[" + despesa("COMBUSTÍVEIS E LUBRIFICANTES.", 100.00, -100.00, "Posto", "11222333000181", null)
                        + "],\"links\":[]}";
            }
            return "{\"dados\":[],\"links\":[]}";
        }
        if (caminho.matches("proposicoes/\\d+/temas")) {
            return "{\"dados\":[{\"codTema\":40,\"tema\":\"Economia\"},{\"codTema\":56,\"tema\":\"Saúde\"}],\"links\":[]}";
        }
        throw new IllegalStateException("A Camara de mentira nao conhece " + caminho);
    }

    @Override
    public void baixar(URI uri, Path destino) {
        chamadas.add(uri);
        var nome = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
        boolean anoCorrente = nome.contains("-" + mes.getYear() + ".");
        var dia = mes + "-03";
        String conteudo;
        if (nome.startsWith("votacoes-")) {
            conteudo = "﻿\"id\";\"data\";\"dataHoraRegistro\";\"siglaOrgao\";\"aprovacao\";\"votosSim\";\"votosNao\";"
                    + "\"votosOutros\";\"descricao\";\"ultimaAberturaVotacao_descricao\"\n"
                    + (anoCorrente
                    ? "\"500-1\";\"%s\";\"%sT18:00:00\";\"PLEN\";\"1\";\"300\";\"100\";\"2\";\"Aprovado o Projeto de Lei nº 10, de 2024; com \"\"aspas\"\".\";\"Votação em turno único.\"\n".formatted(dia, dia)
                      + "\"500-2\";\"%s\";\"%sT19:00:00\";\"PLEN\";\"\";\"0\";\"0\";\"0\";\"Aprovado simbolicamente.\";\"\"\n".formatted(dia, dia)
                      + "\"600-1\";\"%s\";\"%sT19:00:00\";\"CCJC\";\"1\";\"30\";\"10\";\"0\";\"Aprovado o parecer.\";\"\"\n".formatted(dia, dia)
                    : "");
        } else if (nome.startsWith("votacoesVotos-")) {
            conteudo = "\"idVotacao\";\"voto\";\"deputado_id\";\"deputado_siglaPartido\";\"deputado_siglaUf\"\n"
                    + (anoCorrente
                    ? "\"500-1\";\"Sim\";\"1001\";\"PA\";\"RJ\"\n"
                      + "\"500-1\";\"Não\";\"1002\";\"PB\";\"RJ\"\n"
                      + "\"500-1\";\"Sim\";\"9999\";\"PZ\";\"SP\"\n"
                      + "\"600-1\";\"Sim\";\"1001\";\"PA\";\"RJ\"\n"
                    : "");
        } else if (nome.startsWith("votacoesProposicoes-")) {
            conteudo = "\"idVotacao\";\"proposicao_id\";\"proposicao_titulo\";\"proposicao_ementa\";\"proposicao_siglaTipo\"\n"
                    + (anoCorrente
                    ? "\"500-1\";\"70\";\"REQ 5/2024\";\"Requer urgência.\";\"REQ\"\n"
                      + "\"500-1\";\"71\";\"PL 10/2024\";\"Cria o programa X.\";\"PL\"\n"
                    : "");
        } else if (nome.startsWith("autores") || nome.startsWith("proposicoesAutores-")) {
            conteudo = "\"idProposicao\";\"idDeputadoAutor\";\"ordemAssinatura\"\n"
                    + (anoCorrente ? "\"71\";\"1001\";\"1\"\n\"71\";\"9999\";\"2\"\n\"72\";\"1001\";\"3\"\n\"73\";\"\";\"1\"\n" : "");
        } else if (nome.startsWith("proposicoes-")) {
            conteudo = "\"id\";\"siglaTipo\";\"numero\";\"ano\";\"ementa\";\"dataApresentacao\";\"ultimoStatus_descricaoSituacao\"\n"
                    + (anoCorrente
                    ? "\"71\";\"PL\";\"10\";\"2024\";\"Cria o programa X.\";\"%sT10:00:00\";\"Aguardando Parecer\"\n".formatted(dia)
                      + "\"72\";\"REQ\";\"5\";\"2024\";\"Requer algo.\";\"%sT10:00:00\";\"\"\n".formatted(dia)
                    : "");
        } else {
            throw new IllegalStateException("Arquivo desconhecido: " + nome);
        }
        try {
            Files.writeString(destino, conteudo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
