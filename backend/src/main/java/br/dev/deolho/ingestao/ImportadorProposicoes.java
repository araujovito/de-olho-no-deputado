package br.dev.deolho.ingestao;

import br.dev.deolho.camara.CamaraClient;
import br.dev.deolho.camara.LeitorCsv;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.DeputadoRepo;
import br.dev.deolho.dados.ProposicaoRepo;
import br.dev.deolho.dados.ProposicaoRepo.Autor;
import br.dev.deolho.dados.ProposicaoRepo.Proposicao;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

/** Importa os projetos apresentados por deputados da bancada, a partir dos arquivos anuais. */
@Service
public class ImportadorProposicoes {

    /**
     * So o que vira (ou tenta virar) norma: projeto de lei, PEC, lei complementar, decreto
     * legislativo e resolucao. Requerimentos e indicacoes sao dezenas de milhares por ano e
     * esconderiam os projetos.
     */
    static final Set<String> TIPOS = Set.of("PL", "PEC", "PLP", "PDL", "PRC");

    private final CamaraClient camara;
    private final ProposicaoRepo repo;
    private final DeputadoRepo deputados;
    private final CacheDeLeitura cache;
    private final Propriedades p;

    ImportadorProposicoes(CamaraClient camara, ProposicaoRepo repo, DeputadoRepo deputados, CacheDeLeitura cache,
                          Propriedades p) {
        this.camara = camara;
        this.repo = repo;
        this.deputados = deputados;
        this.cache = cache;
        this.p = p;
    }

    public Resultado importar(int ano) {
        Path pasta;
        try {
            pasta = Files.createTempDirectory("deolho-proposicoes");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try {
            var arquivoAutores = pasta.resolve("autores.csv");
            var arquivoProposicoes = pasta.resolve("proposicoes.csv");
            camara.baixarArquivo("proposicoesAutores/csv/proposicoesAutores-" + ano + ".csv", arquivoAutores);
            camara.baixarArquivo("proposicoes/csv/proposicoes-" + ano + ".csv", arquivoProposicoes);

            Set<Long> bancada = deputados.ids();
            Map<Long, List<Autor>> autores = new HashMap<>();
            LeitorCsv.ler(arquivoAutores, r -> {
                var idDeputado = r.get("idDeputadoAutor").trim();
                if (idDeputado.isEmpty() || !bancada.contains(Long.parseLong(idDeputado))) {
                    return;
                }
                var ordem = r.get("ordemAssinatura").trim();
                autores.computeIfAbsent(Long.parseLong(r.get("idProposicao").trim()), k -> new ArrayList<>())
                        .add(new Autor(Long.parseLong(idDeputado), ordem.isEmpty() ? null : Integer.valueOf(ordem)));
            });

            int[] contagem = new int[2];
            LeitorCsv.ler(arquivoProposicoes, r -> {
                long id = Long.parseLong(r.get("id").trim());
                var daBancada = autores.get(id);
                if (daBancada == null || !TIPOS.contains(r.get("siglaTipo"))) {
                    return;
                }
                var apresentacao = data(r.get("dataApresentacao"));
                if (apresentacao == null || apresentacao.isBefore(p.inicioLegislatura())) {
                    return;
                }
                var proposicao = new Proposicao(
                        id,
                        r.get("siglaTipo"),
                        Integer.parseInt(r.get("numero").trim()),
                        Integer.parseInt(r.get("ano").trim()),
                        textoOuNulo(r.get("ementa")),
                        apresentacao,
                        textoOuNulo(r.get("ultimoStatus_descricaoSituacao")),
                        "https://www.camara.leg.br/propostas-legislativas/" + id);
                contagem[repo.salvar(proposicao, daBancada) ? 0 : 1]++;
            });
            cache.bancadaMudou();
            return new Resultado(contagem[0], contagem[1]);
        } finally {
            try {
                FileSystemUtils.deleteRecursively(pasta);
            } catch (IOException e) {
                // pasta temporaria: o sistema operacional limpa depois
            }
        }
    }

    private static LocalDate data(String texto) {
        return texto == null || texto.length() < 10 ? null : LocalDate.parse(texto.substring(0, 10));
    }

    private static String textoOuNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
