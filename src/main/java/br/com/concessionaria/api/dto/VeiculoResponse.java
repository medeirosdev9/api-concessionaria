package br.com.concessionaria.api.dto;

import java.math.BigDecimal;

import br.com.concessionaria.api.model.StatusVeiculo;
import br.com.concessionaria.api.model.Veiculo;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Representação de um veículo retornada pela API.
 */
@Schema(name = "VeiculoResponse", description = "Veículo cadastrado no estoque")
public record VeiculoResponse(
        @Schema(description = "Identificador gerado pelo banco de dados", example = "1") Long id,
        @Schema(example = "Toyota") String marca,
        @Schema(example = "Corolla XEi") String modelo,
        @Schema(example = "2024") Integer ano,
        @Schema(description = "Placa normalizada", example = "ABC1D23") String placa,
        @Schema(example = "Prata") String cor,
        @Schema(example = "15000") Integer quilometragem,
        @Schema(example = "125990.00") BigDecimal preco,
        @Schema(example = "DISPONIVEL") StatusVeiculo status) {

    /** Converte a entidade JPA para o DTO de saída. */
    public static VeiculoResponse de(Veiculo veiculo) {
        return new VeiculoResponse(
                veiculo.getId(),
                veiculo.getMarca(),
                veiculo.getModelo(),
                veiculo.getAno(),
                veiculo.getPlaca(),
                veiculo.getCor(),
                veiculo.getQuilometragem(),
                veiculo.getPreco(),
                veiculo.getStatus());
    }
}
