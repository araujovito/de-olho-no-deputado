package br.dev.deolho.camara;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.stereotype.Component;

@Component
class TransporteHttp implements Transporte {

    private static final String AGENTE = "de-olho-no-deputado (projeto de transparencia, leitura diaria)";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper json;

    TransporteHttp(ObjectMapper json) {
        this.json = json;
    }

    @Override
    public JsonNode json(URI uri) {
        var pedido = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(40))
                .header("Accept", "application/json")
                .header("User-Agent", AGENTE)
                .GET()
                .build();
        try {
            var resposta = http.send(pedido, HttpResponse.BodyHandlers.ofByteArray());
            conferirStatus(uri, resposta.statusCode());
            return json.readTree(resposta.body());
        } catch (IOException e) {
            throw new FalhaTemporaria("Falha de rede em " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CamaraIndisponivelException("Interrompido ao consultar " + uri, e);
        }
    }

    @Override
    public void baixar(URI uri, Path destino) {
        var pedido = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", AGENTE)
                .GET()
                .build();
        try {
            var resposta = http.send(pedido, HttpResponse.BodyHandlers.ofFile(destino));
            conferirStatus(uri, resposta.statusCode());
        } catch (IOException e) {
            throw new FalhaTemporaria("Falha de rede em " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CamaraIndisponivelException("Interrompido ao baixar " + uri, e);
        }
    }

    private static void conferirStatus(URI uri, int status) {
        if (status == 429 || status >= 500) {
            throw new FalhaTemporaria("HTTP " + status + " em " + uri, null);
        }
        if (status != 200) {
            throw new CamaraIndisponivelException("HTTP " + status + " em " + uri);
        }
    }
}
