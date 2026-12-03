package br.dev.deolho.api;

import br.dev.deolho.config.Propriedades;
import br.dev.deolho.ingestao.Planejador;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Disparo manual da ingestao. E a unica rota que escreve, e por isso nao e publica: exige
 * um token e fica fora do caminho /api, que e o unico que a frente repassa para a internet.
 *
 * <p>Na AWS e por aqui que o EventBridge Scheduler (ou uma Lambda) aciona a sincronizacao,
 * se o agendador interno for desligado.
 */
@RestController
class InternoController {

    private static final Logger log = LoggerFactory.getLogger(InternoController.class);

    private final Planejador planejador;
    private final TaskExecutor executor;
    private final String token;

    InternoController(Planejador planejador, @Qualifier("applicationTaskExecutor") TaskExecutor executor, Propriedades p) {
        this.planejador = planejador;
        this.executor = executor;
        this.token = p.ingestao().tokenInterno();
    }

    @PostMapping("/interno/sincronizar")
    ResponseEntity<Map<String, String>> sincronizar(
            @RequestHeader(value = "X-Token-Interno", required = false) String recebido,
            @RequestParam(defaultValue = "recentes") String alcance) {
        // Sem token configurado a rota fica fechada, em vez de aberta.
        if (token == null || token.isBlank() || recebido == null || !iguais(token, recebido)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!alcance.equals("recentes") && !alcance.equals("tudo")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "alcance deve ser recentes ou tudo");
        }
        // Responde na hora: so listar a bancada leva perto de um minuto.
        executor.execute(() -> {
            try {
                if (alcance.equals("tudo")) {
                    planejador.sincronizarTudo("manual");
                } else {
                    planejador.sincronizarRecentes("manual");
                }
            } catch (RuntimeException e) {
                log.error("Sincronizacao manual falhou", e);
            }
        });
        return ResponseEntity.accepted().body(Map.of("situacao", "aceita", "acompanhe", "/api/sincronizacoes"));
    }

    /** Comparacao em tempo constante, para o tempo de resposta nao revelar o token aos poucos. */
    private static boolean iguais(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
