package br.dev.deolho.ingestao;

import br.dev.deolho.config.Propriedades;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

/**
 * Guarda no S3 a resposta da Camara exatamente como chegou.
 *
 * <p>Serve para duas coisas: auditar ("de onde saiu este numero?") e reprocessar sem
 * depender da API estar no ar, por exemplo depois de corrigir uma regra de normalizacao.
 * A chave leva o hash do conteudo, entao regravar o mesmo arquivo nao cria copia.
 */
@Component
public class ArquivoCru {

    private final S3Client s3;
    private final Propriedades.Ingestao config;
    private boolean bucketConferido;

    ArquivoCru(S3Client s3, Propriedades p) {
        this.s3 = s3;
        this.config = p.ingestao();
    }

    /** @return a chave do objeto gravado */
    public String guardar(String chave, String json) {
        garantirBucket();
        s3.putObject(b -> b.bucket(config.bucket()).key(chave).contentType("application/json"),
                RequestBody.fromString(json, StandardCharsets.UTF_8));
        return chave;
    }

    public String ler(String chave) {
        return s3.getObjectAsBytes(b -> b.bucket(config.bucket()).key(chave)).asUtf8String();
    }

    private synchronized void garantirBucket() {
        if (bucketConferido || !config.criarRecursos()) {
            return;
        }
        try {
            s3.headBucket(b -> b.bucket(config.bucket()));
        } catch (NoSuchBucketException e) {
            s3.createBucket(b -> b.bucket(config.bucket()));
        }
        bucketConferido = true;
    }
}
