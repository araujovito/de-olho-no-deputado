package br.dev.deolho.api;

import br.dev.deolho.api.Dto.*;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.SincronizacaoRepo;
import br.dev.deolho.dados.SincronizacaoRepo.Sincronizacao;
import br.dev.deolho.ingestao.Planejador;
import br.dev.deolho.regras.Categoria;
import br.dev.deolho.regras.TipoVotacao;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * A API publica: so leitura, so GET.
 *
 * <p>Toda entrada e validada aqui, antes de chegar ao banco ou ao cache. Um parametro
 * invalido vira 400 com uma frase que diz o que corrigir, nunca 500.
 */
@RestController
@RequestMapping("/api")
class ApiController {

    private static final int MAXIMO_POR_PAGINA = 100;

    private final ConsultaGastos gastos;
    private final ConsultaVotacoes votacoes;
    private final ConsultaGeral geral;
    private final SincronizacaoRepo sincronizacoes;
    private final Propriedades p;

    ApiController(ConsultaGastos gastos, ConsultaVotacoes votacoes, ConsultaGeral geral,
                  SincronizacaoRepo sincronizacoes, Propriedades p) {
        this.gastos = gastos;
        this.votacoes = votacoes;
        this.geral = geral;
        this.sincronizacoes = sincronizacoes;
        this.p = p;
    }

    @GetMapping("/meta")
    Meta meta() {
        return geral.meta();
    }

    @GetMapping("/sincronizacoes")
    List<Sincronizacao> sincronizacoes() {
        return sincronizacoes.ultimas(10);
    }

    @GetMapping("/deputados")
    List<DeputadoResumo> deputados(@RequestParam(required = false) String busca) {
        var todos = gastos.deputados();
        if (busca == null || busca.isBlank()) {
            return todos;
        }
        var termo = semAcento(busca);
        return todos.stream()
                .filter(d -> semAcento(d.nome()).contains(termo) || semAcento(d.partido()).equals(termo))
                .toList();
    }

    @GetMapping("/ranking")
    Ranking ranking(@RequestParam(required = false) Integer ano,
                    @RequestParam(required = false) Integer mes,
                    @RequestParam(required = false) String categoria,
                    @RequestParam(defaultValue = "maior") String ordem) {
        if (!List.of("maior", "menor", "nome").contains(ordem)) {
            throw invalido("ordem deve ser maior, menor ou nome");
        }
        int anoPedido = ano == null ? geral.meta().ultimoMes().ano() : ano;
        conferirPeriodo(anoPedido, mes);
        return gastos.ranking(anoPedido, mes, categoria(categoria), ordem);
    }

    @GetMapping("/deputados/{id}")
    Perfil perfil(@PathVariable long id,
                  @RequestParam(required = false) Integer ano,
                  @RequestParam(required = false) Integer mes) {
        var ultimo = geral.meta().ultimoMes();
        int anoPedido = ano == null ? ultimo.ano() : ano;
        int mesPedido = mes != null ? mes : anoPedido == ultimo.ano() ? ultimo.mes() : 12;
        conferirPeriodo(anoPedido, mesPedido);
        return gastos.perfil(id, anoPedido, mesPedido).orElseThrow(ApiController::deputadoNaoEncontrado);
    }

    @GetMapping("/deputados/{id}/despesas")
    Pagina<Nota> despesas(@PathVariable long id,
                          @RequestParam int ano,
                          @RequestParam(required = false) Integer mes,
                          @RequestParam(required = false) String categoria,
                          @RequestParam(defaultValue = "1") int pagina,
                          @RequestParam(defaultValue = "20") int itens) {
        conferirPeriodo(ano, mes);
        conferirPagina(pagina, itens);
        return gastos.notas(id, ano, mes, categoria(categoria), pagina, itens);
    }

    @GetMapping("/deputados/{id}/votos")
    Pagina<VotoDoDeputado> votos(@PathVariable long id,
                                 @RequestParam(required = false) String tema,
                                 @RequestParam(required = false) String tipo,
                                 @RequestParam(defaultValue = "1") int pagina,
                                 @RequestParam(defaultValue = "20") int itens) {
        conferirPagina(pagina, itens);
        return votacoes.votosDoDeputado(id, vazioComoNulo(tema), tipo(tipo), pagina, itens);
    }

    @GetMapping("/deputados/{id}/proposicoes")
    Pagina<ProposicaoResumo> proposicoes(@PathVariable long id,
                                         @RequestParam(defaultValue = "1") int pagina,
                                         @RequestParam(defaultValue = "20") int itens) {
        conferirPagina(pagina, itens);
        return votacoes.proposicoesDoDeputado(id, pagina, itens);
    }

    @GetMapping("/votacoes")
    Pagina<VotacaoResumo> votacoes(@RequestParam(required = false) String tema,
                                   @RequestParam(required = false) String tipo,
                                   @RequestParam(required = false) LocalDate de,
                                   @RequestParam(required = false) LocalDate ate,
                                   @RequestParam(defaultValue = "1") int pagina,
                                   @RequestParam(defaultValue = "20") int itens) {
        conferirPagina(pagina, itens);
        if (de != null && ate != null && de.isAfter(ate)) {
            throw invalido("a data inicial deve vir antes da final");
        }
        return votacoes.votacoes(vazioComoNulo(tema), tipo(tipo), de, ate, pagina, itens);
    }

    @GetMapping("/votacoes/temas")
    List<String> temas() {
        return votacoes.temas();
    }

    @GetMapping("/votacoes/{id}")
    VotacaoDetalhe votacao(@PathVariable String id) {
        return votacoes.votacao(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Votação não encontrada"));
    }

    @GetMapping("/comparar")
    Comparacao comparar(@RequestParam String ids,
                        @RequestParam(required = false) Integer ano,
                        @RequestParam(required = false) String tema) {
        List<Long> lista;
        try {
            lista = Arrays.stream(ids.split(",")).map(String::trim).filter(s -> !s.isEmpty())
                    .map(Long::valueOf).distinct().toList();
        } catch (NumberFormatException e) {
            throw invalido("ids deve ser uma lista de números separados por vírgula");
        }
        if (lista.size() < 2 || lista.size() > 3) {
            throw invalido("escolha 2 ou 3 deputados para comparar");
        }
        int anoPedido = ano == null ? geral.meta().ultimoMes().ano() : ano;
        conferirPeriodo(anoPedido, null);
        return geral.comparar(lista, anoPedido, vazioComoNulo(tema)).orElseThrow(ApiController::deputadoNaoEncontrado);
    }

    /** So a 57a legislatura, e nada no futuro: fora disso nao ha dado, e nao queremos cachear o vazio. */
    private void conferirPeriodo(int ano, Integer mes) {
        var agora = YearMonth.now(Planejador.BRASILIA);
        if (mes != null && (mes < 1 || mes > 12)) {
            throw invalido("mes deve estar entre 1 e 12");
        }
        var primeiro = p.primeiroMes();
        boolean fora = mes == null
                ? ano < primeiro.getYear() || ano > agora.getYear()
                : YearMonth.of(ano, mes).isBefore(primeiro) || YearMonth.of(ano, mes).isAfter(agora);
        if (fora) {
            throw invalido("período fora da legislatura atual (a partir de fevereiro de 2023) ou no futuro");
        }
    }

    private static void conferirPagina(int pagina, int itens) {
        if (pagina < 1 || pagina > 10_000 || itens < 1 || itens > MAXIMO_POR_PAGINA) {
            throw invalido("pagina deve ser 1 ou mais, e itens entre 1 e " + MAXIMO_POR_PAGINA);
        }
    }

    private static String categoria(String categoria) {
        var valor = vazioComoNulo(categoria);
        if (valor != null && !Categoria.todas().contains(valor)) {
            throw invalido("categoria desconhecida; veja a lista em /api/meta");
        }
        return valor;
    }

    private static String tipo(String tipo) {
        var valor = vazioComoNulo(tipo);
        if (valor == null) {
            return null;
        }
        try {
            return TipoVotacao.valueOf(valor).name();
        } catch (IllegalArgumentException e) {
            throw invalido("tipo de votação desconhecido");
        }
    }

    private static String vazioComoNulo(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static String semAcento(String texto) {
        return texto == null ? "" : java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase().trim();
    }

    private static ResponseStatusException invalido(String mensagem) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, mensagem);
    }

    private static ResponseStatusException deputadoNaoEncontrado() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Deputado não encontrado");
    }
}
