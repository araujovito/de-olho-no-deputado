package br.dev.deolho;

import br.dev.deolho.config.Propriedades;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableCaching
@EnableScheduling
@EnableConfigurationProperties(Propriedades.class)
public class DeOlhoApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeOlhoApplication.class, args);
    }
}
