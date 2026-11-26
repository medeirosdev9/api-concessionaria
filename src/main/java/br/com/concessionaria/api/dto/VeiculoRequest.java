package br.com.concessionaria.api.dto;

import java.math.BigDecimal;
import java.util.Locale;

import br.com.concessionaria.api.model.StatusVeiculo;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Dados de entrada para cadastro e atualização completa de um veículo.
 * <p>
 * A placa é normalizada na construção do objeto (antes da validação): espaços externos
 * são removidos, as letras são convertidas para maiúsculas e o hífen opcional após as
 * três letras iniciais é removido. Ex.: {@code " abc-1d23 "} vira {@code "ABC1D23"}.
 */
@Schema(name = "VeiculoRequest", description = "Dados para cadastro ou atualização completa de um veículo")
public record VeiculoRequest(

        @Schema(description = "Marca do veículo (até 100 caracteres)", example = "Toyota", maxLength = 100)
        @NotBlank(message = "A marca é obrigatória.")
        @Size(max = 100, message = "A marca deve ter no máximo 100 caracteres.")
        String marca,

        @Schema(description = "Modelo do veículo (até 100 caracteres)", example = "Corolla XEi", maxLength = 100)
        @NotBlank(message = "O modelo é obrigatório.")
        @Size(max = 100, message = "O modelo deve ter no máximo 100 caracteres.")
        String modelo,

        @Schema(description = "Ano de fabricação, entre 1886 e o ano atual + 1", example = "2024", minimum = "1886")
        @NotNull(message = "O ano é obrigatório.")
        @Min(value = VeiculoRequest.ANO_MINIMO, message = "O ano deve ser maior ou igual a 1886.")
        Integer ano,

        @Schema(description = "Placa no formato antigo (ABC1234) ou Mercosul (ABC1D23). "
                + "Aceita letras minúsculas, espaços externos e hífen opcional (ABC-1234), que são normalizados.",
                example = "ABC1D23")
        @NotBlank(message = "A placa é obrigatória.")
        @Pattern(regexp = VeiculoRequest.PADRAO_PLACA,
                message = "A placa deve estar no formato antigo (ABC1234) ou Mercosul (ABC1D23).")
        String placa,

        @Schema(description = "Cor do veículo (até 50 caracteres)", example = "Prata", maxLength = 50)
        @NotBlank(message = "A cor é obrigatória.")
        @Size(max = 50, message = "A cor deve ter no máximo 50 caracteres.")
        String cor,

        @Schema(description = "Quilometragem rodada (maior ou igual a zero)", example = "15000", minimum = "0")
        @NotNull(message = "A quilometragem é obrigatória.")
        @Min(value = 0, message = "A quilometragem deve ser maior ou igual a zero.")
        Integer quilometragem,

        @Schema(description = "Preço de venda em reais, maior que zero e com até duas casas decimais",
                example = "125990.00")
        @NotNull(message = "O preço é obrigatório.")
        @DecimalMin(value = "0.00", inclusive = false, message = "O preço deve ser maior que zero.")
        @Digits(integer = 13, fraction = 2,
                message = "O preço deve ter no máximo 13 dígitos inteiros e 2 casas decimais.")
        BigDecimal preco,

        @Schema(description = "Situação do veículo no estoque", example = "DISPONIVEL")
        @NotNull(message = "O status é obrigatório.")
        StatusVeiculo status) {

    /** Primeiro ano aceito (ano de criação do automóvel). */
    public static final int ANO_MINIMO = 1886;

    /** Formato antigo (ABC1234) ou Mercosul (ABC1D23), já normalizado. */
    public static final String PADRAO_PLACA = "^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$";

    public VeiculoRequest {
        placa = normalizarPlaca(placa);
    }

    /**
     * Remove espaços externos, converte para maiúsculas e remove o hífen opcional
     * posicionado após as três letras iniciais.
     */
    public static String normalizarPlaca(String placa) {
        if (placa == null) {
            return null;
        }
        return placa.strip()
                .toUpperCase(Locale.ROOT)
                .replaceFirst("^([A-Z]{3})-", "$1");
    }
}
