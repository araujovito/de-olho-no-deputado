package br.dev.deolho.ingestao;

import br.dev.deolho.config.Propriedades;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.SendMessageBatchRequestEntry;

/**
 * Fila SQS da ingestao.
 *
 * <p>A fila separa "decidir o que buscar" de "buscar". O agendador enfileira milhares de
 * tarefas em segundos e termina; o trabalhador consome no ritmo que a API da Camara
 * aguenta. Se o processo cair no meio, o que nao foi confirmado volta para a fila sozinho.
 */
@Component
public class FilaIngestao {

    /** Depois disso a tarefa vai para a fila de descarte, para alguem olhar. */
    static final int MAXIMO_DE_ENTREGAS = 5;

    /** Tempo para o trabalhador concluir antes de a mensagem reaparecer. Votacoes baixam ~40 MB. */
    private static final String VISIBILIDADE_SEGUNDOS = "600";

    private static final Logger log = LoggerFactory.getLogger(FilaIngestao.class);

    public record Entrega(Tarefa tarefa, String recibo, int vezesEntregue) {}

    private final SqsClient sqs;
    private final ObjectMapper json;
    private final Propriedades.Ingestao config;
    private String urlFila;
    private String urlDescarte;

    FilaIngestao(SqsClient sqs, ObjectMapper json, Propriedades p) {
        this.sqs = sqs;
        this.json = json;
        this.config = p.ingestao();
    }

    public void enviar(List<Tarefa> tarefas) {
        // O SQS aceita no maximo 10 mensagens por chamada.
        for (int inicio = 0; inicio < tarefas.size(); inicio += 10) {
            var lote = tarefas.subList(inicio, Math.min(inicio + 10, tarefas.size()));
            List<SendMessageBatchRequestEntry> entradas = new ArrayList<>();
            for (int i = 0; i < lote.size(); i++) {
                entradas.add(SendMessageBatchRequestEntry.builder()
                        .id(String.valueOf(i))
                        .messageBody(escrever(lote.get(i)))
                        .build());
            }
            var resposta = sqs.sendMessageBatch(b -> b.queueUrl(fila()).entries(entradas));
            if (resposta.hasFailed() && !resposta.failed().isEmpty()) {
                throw new IllegalStateException("SQS recusou " + resposta.failed().size() + " mensagens");
            }
        }
    }

    /** Espera ate {@code esperaSegundos} por mensagens (long polling), para nao ficar martelando a fila vazia. */
    public List<Entrega> receber(int esperaSegundos) {
        var mensagens = sqs.receiveMessage(b -> b.queueUrl(fila())
                        .maxNumberOfMessages(10)
                        .waitTimeSeconds(esperaSegundos)
                        .messageSystemAttributeNames(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT))
                .messages();
        List<Entrega> entregas = new ArrayList<>();
        for (var m : mensagens) {
            int vezes = Integer.parseInt(
                    m.attributes().getOrDefault(MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT, "1"));
            try {
                entregas.add(new Entrega(json.readValue(m.body(), Tarefa.class), m.receiptHandle(), vezes));
            } catch (JsonProcessingException e) {
                // Mensagem que nao e nossa ou de versao antiga: tentar de novo nao muda nada.
                log.error("Mensagem ilegivel descartada: {}", m.body());
                descartar(m.body(), m.receiptHandle());
            }
        }
        return entregas;
    }

    public void confirmar(Entrega entrega) {
        sqs.deleteMessage(b -> b.queueUrl(fila()).receiptHandle(entrega.recibo()));
    }

    public void descartar(Entrega entrega) {
        descartar(escrever(entrega.tarefa()), entrega.recibo());
    }

    private void descartar(String corpo, String recibo) {
        sqs.sendMessage(b -> b.queueUrl(filaDescarte()).messageBody(corpo));
        sqs.deleteMessage(b -> b.queueUrl(fila()).receiptHandle(recibo));
    }

    private String escrever(Tarefa tarefa) {
        try {
            return json.writeValueAsString(tarefa);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private synchronized String fila() {
        if (urlFila == null) {
            urlFila = localizar(config.fila());
        }
        return urlFila;
    }

    private synchronized String filaDescarte() {
        if (urlDescarte == null) {
            urlDescarte = localizar(config.filaDescarte());
        }
        return urlDescarte;
    }

    private String localizar(String nome) {
        if (config.criarRecursos()) {
            // So na maquina local e nos testes. Na AWS a fila e criada pela infraestrutura,
            // e a aplicacao nem tem permissao para criar.
            return sqs.createQueue(b -> b.queueName(nome)
                            .attributes(Map.of(QueueAttributeName.VISIBILITY_TIMEOUT, VISIBILIDADE_SEGUNDOS)))
                    .queueUrl();
        }
        return sqs.getQueueUrl(b -> b.queueName(nome)).queueUrl();
    }
}
