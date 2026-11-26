package br.com.concessionaria.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.swagger.v3.oas.models.OpenAPI;

/**
 * Testes unitários das classes de configuração, sem contexto Spring.
 */
@DisplayName("Configurações (unitário)")
class ConfiguracaoTest {

    @Test
    @DisplayName("ClockConfig fornece o relógio do sistema no fuso padrão")
    void relogioDoSistema() {
        Clock relogio = new ClockConfig().clock();

        assertThat(relogio.getZone()).isEqualTo(ZoneId.systemDefault());
        assertThat(relogio).isEqualTo(Clock.systemDefaultZone());
    }

    @Test
    @DisplayName("OpenApiConfig define título, versão e descrição das regras da API")
    void metadadosOpenApi() {
        OpenAPI openApi = new OpenApiConfig().apiConcessionariaOpenApi();

        assertThat(openApi.getInfo().getTitle()).isEqualTo("API Concessionária");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("1.0.0");
        assertThat(openApi.getInfo().getDescription())
                .contains("estoque de veículos")
                .contains("ABC1234")
                .contains("ABC1D23")
                .contains("1886")
                .contains("DISPONIVEL, RESERVADO ou VENDIDO");
    }
}
