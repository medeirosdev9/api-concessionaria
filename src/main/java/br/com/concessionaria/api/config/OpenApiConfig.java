package br.com.concessionaria.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

/**
 * Metadados da documentação OpenAPI exibida no Swagger UI.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI apiConcessionariaOpenApi() {
        return new OpenAPI().info(new Info()
                .title("API Concessionária")
                .version("1.0.0")
                .description("""
                        API REST para gerenciamento do estoque de veículos de uma concessionária.

                        Regras principais:
                        - A placa é obrigatória, única e aceita os formatos antigo (ABC1234) e Mercosul (ABC1D23); \
                        espaços externos, letras minúsculas e o hífen opcional (ABC-1234) são normalizados.
                        - O ano deve estar entre 1886 e o ano atual + 1.
                        - A quilometragem deve ser maior ou igual a zero.
                        - O preço deve ser maior que zero, com até duas casas decimais.
                        - O status deve ser DISPONIVEL, RESERVADO ou VENDIDO.

                        Erros são retornados no formato Problem Details (RFC 9457), com mensagens em português."""));
    }
}
