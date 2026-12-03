package br.dev.deolho.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.dev.deolho.api.Dto.DeputadoResumo;
import br.dev.deolho.api.Dto.MesDisponivel;
import br.dev.deolho.api.Dto.Meta;
import br.dev.deolho.api.Dto.Ranking;
import br.dev.deolho.config.Propriedades;
import br.dev.deolho.dados.SincronizacaoRepo;
import br.dev.deolho.ingestao.Planejador;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Regras de entrada e saida da API, sem banco: as consultas sao simuladas com Mockito. */
@WebMvcTest({ApiController.class, InternoController.class})
@EnableConfigurationProperties(Propriedades.class)
@TestPropertySource(properties = "deolho.ingestao.token-interno=segredo-de-teste")
class ApiControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean ConsultaGastos gastos;
    @MockitoBean ConsultaVotacoes votacoes;
    @MockitoBean ConsultaGeral geral;
    @MockitoBean SincronizacaoRepo sincronizacoes;
    @MockitoBean Planejador planejador;

    @BeforeEach
    void ultimoMesComDados() {
        when(geral.meta()).thenReturn(new Meta("RJ", 57, new BigDecimal("47267.41"), "fonte", "2026-12-03",
                new MesDisponivel(2023, 2), new MesDisponivel(2024, 11), List.of(), List.of(), 57, 46, 0, 0, null));
    }

    @Test
    void rankingSemAnoUsaOUltimoMesComDadosEOrdenaDoMaiorParaOMenor() throws Exception {
        when(gastos.ranking(2024, null, null, "maior")).thenReturn(new Ranking(2024, null, null,
                "Do maior para o menor valor", BigDecimal.TEN, BigDecimal.ONE, null, null, null, List.of(), List.of()));

        mvc.perform(get("/api/ranking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ano").value(2024))
                .andExpect(jsonPath("$.criterio").value("Do maior para o menor valor"));
    }

    @Test
    void janeiroDe2023PertenceALegislaturaAnterior() throws Exception {
        mvc.perform(get("/api/ranking?ano=2023&mes=1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("legislatura")));
        verify(gastos, org.mockito.Mockito.never()).ranking(anyInt(), any(), any(), any());
    }

    @Test
    void periodoNoFuturoERecusado() throws Exception {
        mvc.perform(get("/api/ranking?ano=2999")).andExpect(status().isBadRequest());
    }

    @Test
    void mesInexistenteOrdemECategoriaDesconhecidasSaoRecusados() throws Exception {
        mvc.perform(get("/api/ranking?ano=2024&mes=13")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/ranking?ano=2024&ordem=melhor")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/ranking?ano=2024&categoria=Mordomias")).andExpect(status().isBadRequest());
    }

    @Test
    void deputadoDesconhecidoDa404() throws Exception {
        when(gastos.perfil(999, 2024, 11)).thenReturn(Optional.empty());

        mvc.perform(get("/api/deputados/999")).andExpect(status().isNotFound());
    }

    @Test
    void buscaPorNomeIgnoraAcentoEMaiusculas() throws Exception {
        when(gastos.deputados()).thenReturn(List.of(
                new DeputadoResumo(1, "Altineu Côrtes", "PL", "RJ", null, "Exercício", "Titular", true),
                new DeputadoResumo(2, "Benedita da Silva", "PT", "RJ", null, "Exercício", "Titular", true)));

        mvc.perform(get("/api/deputados?busca=CORTES"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1));
        mvc.perform(get("/api/deputados?busca=pt"))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(2));
    }

    @Test
    void paginaGrandeDemaisERecusadaAntesDeChegarAoBanco() throws Exception {
        mvc.perform(get("/api/deputados/1/despesas?ano=2024&itens=5000")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/votacoes?pagina=0")).andExpect(status().isBadRequest());
        verifyNoInteractions(votacoes);
    }

    @Test
    void compararExigeDoisOuTresDeputados() throws Exception {
        mvc.perform(get("/api/comparar?ids=1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/comparar?ids=1,2,3,4")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/comparar?ids=1,abc")).andExpect(status().isBadRequest());

        when(geral.comparar(eq(List.of(1L, 2L)), eq(2024), isNull())).thenReturn(Optional.empty());
        mvc.perform(get("/api/comparar?ids=1,2,1")).andExpect(status().isNotFound());
    }

    @Test
    void sincronizacaoManualExigeOToken() throws Exception {
        mvc.perform(post("/interno/sincronizar")).andExpect(status().isForbidden());
        mvc.perform(post("/interno/sincronizar").header("X-Token-Interno", "errado")).andExpect(status().isForbidden());
        verifyNoInteractions(planejador);

        mvc.perform(post("/interno/sincronizar").header("X-Token-Interno", "segredo-de-teste"))
                .andExpect(status().isAccepted());
    }
}
