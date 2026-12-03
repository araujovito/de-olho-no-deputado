package br.dev.deolho.config;

import java.net.URI;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.sqs.SqsClient;

/**
 * Clientes de SQS e S3.
 *
 * <p>Com {@code deolho.aws.endpoint} preenchido, falam com o LocalStack (maquina local e
 * testes) usando credenciais de mentira. Vazio, usam a cadeia padrao da AWS, ou seja, o
 * papel (role) da instancia. Nenhuma chave real passa pelo codigo ou pelo repositorio.
 */
@Configuration
class AwsConfig {

    @Bean
    SqsClient sqsClient(Propriedades p) {
        var builder = SqsClient.builder().region(Region.of(p.aws().region())).credentialsProvider(credenciais(p));
        if (local(p)) {
            builder.endpointOverride(URI.create(p.aws().endpoint()));
        }
        return builder.build();
    }

    @Bean
    S3Client s3Client(Propriedades p) {
        var builder = S3Client.builder().region(Region.of(p.aws().region())).credentialsProvider(credenciais(p));
        if (local(p)) {
            // O LocalStack nao resolve bucket por subdominio.
            builder.endpointOverride(URI.create(p.aws().endpoint())).forcePathStyle(true);
        }
        return builder.build();
    }

    private static boolean local(Propriedades p) {
        return p.aws().endpoint() != null && !p.aws().endpoint().isBlank();
    }

    private static AwsCredentialsProvider credenciais(Propriedades p) {
        return local(p)
                ? StaticCredentialsProvider.create(AwsBasicCredentials.create("local", "local"))
                : DefaultCredentialsProvider.create();
    }
}
