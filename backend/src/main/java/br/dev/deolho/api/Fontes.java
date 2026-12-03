package br.dev.deolho.api;

import br.dev.deolho.api.Dto.Fonte;

/** Todo numero na tela tem um link para onde conferir. Os enderecos ficam num lugar so. */
final class Fontes {

    private static final String API = "https://dadosabertos.camara.leg.br/api/v2/";

    private Fontes() {}

    static Fonte despesasNaApi(long deputadoId, int ano, Integer mes) {
        var url = API + "deputados/" + deputadoId + "/despesas?ano=" + ano + (mes == null ? "" : "&mes=" + mes)
                + "&itens=100";
        return new Fonte("Dados brutos na API da Câmara", url);
    }

    static Fonte perfilNaCamara(long deputadoId, int ano) {
        return new Fonte("Página do deputado na Câmara", "https://www.camara.leg.br/deputados/" + deputadoId + "?ano=" + ano);
    }

    static Fonte cota() {
        return new Fonte("Regras e limites da cota parlamentar", br.dev.deolho.regras.Cota.FONTE);
    }

    static Fonte arquivosDaCota(int ano) {
        return new Fonte("Arquivo anual da cota (" + ano + ")", "https://www.camara.leg.br/cotas/Ano-" + ano + ".csv.zip");
    }

    static Fonte votacaoNaApi(String votacaoId) {
        return new Fonte("Votação na API da Câmara", API + "votacoes/" + votacaoId);
    }

    static Fonte votosNaApi(String votacaoId) {
        return new Fonte("Votos de todos os deputados", API + "votacoes/" + votacaoId + "/votos");
    }

    static Fonte proposicao(long proposicaoId) {
        return new Fonte("Proposta no site da Câmara", "https://www.camara.leg.br/propostas-legislativas/" + proposicaoId);
    }

    static Fonte arquivosDeVotacao() {
        return new Fonte("Arquivos de votações da Câmara", "https://dadosabertos.camara.leg.br/swagger/api.html#staticfile");
    }
}
