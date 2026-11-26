package br.com.concessionaria.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Detalhe de um erro de validação em um campo específico da requisição.
 */
@Schema(name = "ErroCampo", description = "Erro de validação de um campo")
public record ErroCampo(
        @Schema(example = "placa") String campo,
        @Schema(example = "A placa deve estar no formato antigo (ABC1234) ou Mercosul (ABC1D23).") String mensagem) {
}
