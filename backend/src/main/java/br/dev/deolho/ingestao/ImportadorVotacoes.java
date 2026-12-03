package br.dev.deolho.ingestao;

import br.dev.deolho.camara.CamaraClient;
import br.dev.deolho.camara.LeitorCsv;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.DeputadoRepo;
import br.dev.deolho.dados.VotacaoRepo;
import br.dev.deolho.dados.VotacaoRepo.Votacao;
import br.dev.deolho.dados.VotacaoRepo.Voto;
import br.dev.deolho.regras.TipoVotacao;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

/**
 * Importa as votacoes nominais do Plenario e como a bancada votou.
 *
 * <p>Usa os arquivos anuais da Camara em vez da API. O Plenario tem perto de 1.800
 * votacoes por ano e so umas 150 sao nominais; pela API seria preciso perguntar os votos
 * de cada uma para descobrir quais. O arquivo de votos ja traz exatamente as nominais.
 */
@Service
public class ImportadorVotacoes {

    /** Quando uma votacao afeta varias proposicoes, estas dizem mais ao cidadao do que um requerimento. */
    private static final Set<String> TIPOS_PRINCIPAIS = Set.of("PEC", "PLP", "PL", "MPV", "PDL", "PRC", "PLV");

    private static final Logger log = LoggerFactory.getLogger(ImportadorVotacoes.class);

    private record Afetada(long id, String sigla, String titulo, String ementa) {}

    private final CamaraClient camara;
    private final VotacaoRepo repo;
    private final DeputadoRepo deputados;
    private final CacheDeLeitura cache;
    private final Propriedades p;

    ImportadorVotacoes(CamaraClient camara, VotacaoRepo repo, DeputadoRepo deputados, CacheDeLeitura cache,
                       Propriedades p) {
        this.camara = camara;
        this.repo = repo;
        this.deputados = deputados;
        this.cache = cache;
        this.p = p;
    }

    public Resultado importar(int ano) {
        Path pasta = pastaTemporaria();
        try {
            var resultado = importar(ano, pasta);
            preencherTemas();
            cache.votacoesMudaram();
            return resultado;
        } finally {
            try {
                FileSystemUtils.deleteRecursively(pasta);
            } catch (IOException e) {
                log.warn("Nao foi possivel apagar {}", pasta);
            }
        }
    }

    private Resultado importar(int ano, Path pasta) {
        var arquivoVotacoes = baixar(pasta, "votacoes", ano);
        var arquivoVotos = baixar(pasta, "votacoesVotos", ano);
        var arquivoAfetadas = baixar(pasta, "votacoesProposicoes", ano);

        // 1. Votacoes do Plenario dentro da legislatura.
        Map<String, CSVRecord> doPlenario = new HashMap<>();
        LeitorCsv.ler(arquivoVotacoes, r -> {
            if ("PLEN".equals(r.get("siglaOrgao")) && !data(r.get("data")).isBefore(p.inicioLegislatura())) {
                doPlenario.put(r.get("id"), r);
            }
        });

        // 2. Quem tem voto registrado e nominal. Guardamos so os votos da bancada.
        Set<Long> bancada = deputados.ids();
        Map<String, List<Voto>> votos = new HashMap<>();
        LeitorCsv.ler(arquivoVotos, r -> {
            var id = r.get("idVotacao");
            if (!doPlenario.containsKey(id)) {
                return;
            }
            var lista = votos.computeIfAbsent(id, k -> new ArrayList<>());
            var voto = r.get("voto").trim();
            long deputadoId = numero(r.get("deputado_id"));
            // Voto em branco aparece para quem presidia a sessao; nao e uma posicao.
            if (!voto.isEmpty() && bancada.contains(deputadoId)
                    && lista.stream().noneMatch(v -> v.deputadoId() == deputadoId)) {
                lista.add(new Voto(deputadoId, voto, textoOuNulo(r.get("deputado_siglaPartido"))));
            }
        });

        // 3. A proposicao de que a votacao trata.
        Map<String, Afetada> afetadas = new HashMap<>();
        LeitorCsv.ler(arquivoAfetadas, r -> {
            var id = r.get("idVotacao");
            if (!votos.containsKey(id)) {
                return;
            }
            var nova = new Afetada(numero(r.get("proposicao_id")), r.get("proposicao_siglaTipo"),
                    textoOuNulo(r.get("proposicao_titulo")), textoOuNulo(r.get("proposicao_ementa")));
            var atual = afetadas.get(id);
            if (atual == null || !TIPOS_PRINCIPAIS.contains(atual.sigla()) && TIPOS_PRINCIPAIS.contains(nova.sigla())) {
                afetadas.put(id, nova);
            }
        });

        Set<String> jaGravadas = repo.idsDoAno(ano);
        int novas = 0;
        int alteradas = 0;
        for (var entrada : votos.entrySet()) {
            var r = doPlenario.get(entrada.getKey());
            var afetada = afetadas.get(entrada.getKey());
            var descricao = r.get("descricao").trim();
            var objeto = textoOuNulo(r.get("ultimaAberturaVotacao_descricao"));
            repo.salvar(new Votacao(
                    r.get("id"),
                    data(r.get("data")),
                    dataHora(r.get("dataHoraRegistro")),
                    descricao,
                    objeto,
                    TipoVotacao.classificar(descricao, objeto).name(),
                    aprovada(r.get("aprovacao")),
                    (int) numero(r.get("votosSim")),
                    (int) numero(r.get("votosNao")),
                    (int) numero(r.get("votosOutros")),
                    afetada == null ? null : afetada.id(),
                    afetada == null ? null : afetada.titulo(),
                    afetada == null ? null : afetada.ementa()),
                    entrada.getValue());
            if (jaGravadas.contains(r.get("id"))) {
                alteradas++;
            } else {
                novas++;
            }
        }
        log.info("Votacoes {}: {} nominais do Plenario ({} novas)", ano, votos.size(), novas);
        return new Resultado(novas, alteradas);
    }

    /** Tema e classificacao oficial da Camara para a proposicao; nao atribuimos tema por conta propria. */
    private void preencherTemas() {
        Map<Long, List<String>> porProposicao = new HashMap<>();
        for (var pendente : repo.pendentesDeTema()) {
            var temas = porProposicao.computeIfAbsent(pendente.proposicaoId(), camara::temasDaProposicao);
            repo.gravarTemas(pendente.votacaoId(), temas);
        }
    }

    private Path baixar(Path pasta, String conjunto, int ano) {
        var nome = conjunto + "-" + ano + ".csv";
        var destino = pasta.resolve(nome);
        camara.baixarArquivo(conjunto + "/csv/" + nome, destino);
        return destino;
    }

    private static Path pastaTemporaria() {
        try {
            return Files.createTempDirectory("deolho-votacoes");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** No arquivo: "1" aprovada, "0" rejeitada, vazio quando nao se aplica (ex.: "Mantido o texto"). */
    private static Boolean aprovada(String texto) {
        return switch (texto.trim()) {
            case "1" -> Boolean.TRUE;
            case "0" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static LocalDate data(String texto) {
        return LocalDate.parse(texto.substring(0, 10));
    }

    private static LocalDateTime dataHora(String texto) {
        return texto.isBlank() ? null : LocalDateTime.parse(texto);
    }

    private static long numero(String texto) {
        return texto == null || texto.isBlank() ? 0 : Long.parseLong(texto.trim());
    }

    private static String textoOuNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
