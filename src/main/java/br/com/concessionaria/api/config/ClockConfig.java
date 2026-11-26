package br.com.concessionaria.api.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Disponibiliza o relógio do sistema como dependência injetável.
 * <p>
 * Permite que regras dependentes da data atual (como o ano máximo do veículo) sejam
 * testadas de forma determinística com {@link Clock#fixed}.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
