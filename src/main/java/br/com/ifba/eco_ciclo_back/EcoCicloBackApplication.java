package br.com.ifba.eco_ciclo_back;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication(scanBasePackages = "br.com.ifba")
@EntityScan(basePackages = "br.com.ifba")
@EnableJpaRepositories(basePackages = "br.com.ifba")
@EnableAsync
public class EcoCicloBackApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcoCicloBackApplication.class, args);
    }

}