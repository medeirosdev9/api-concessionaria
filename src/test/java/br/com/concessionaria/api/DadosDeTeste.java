package br.com.concessionaria.api;

import java.math.BigDecimal;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.model.StatusVeiculo;
import br.com.concessionaria.api.model.Veiculo;

/**
 * Dados fictícios reutilizados pelos testes. Nenhum dado pessoal real é utilizado.
 */
public final class DadosDeTeste {

    public static final String PLACA_MERCOSUL = "ABC1D23";
    public static final String PLACA_ANTIGA = "XYZ9876";

    public static final String JSON_VALIDO = """
            {
              "marca": "Toyota",
              "modelo": "Corolla XEi",
              "ano": 2024,
              "placa": "ABC1D23",
              "cor": "Prata",
              "quilometragem": 15000,
              "preco": 125990.50,
              "status": "DISPONIVEL"
            }""";

    private DadosDeTeste() {
    }

    /** Construtor fluente de {@link VeiculoRequest} a partir de um veículo válido. */
    public static RequestBuilder request() {
        return new RequestBuilder();
    }

    public static Veiculo veiculo(Long id, String placa) {
        Veiculo veiculo = new Veiculo("Toyota", "Corolla XEi", 2024, placa, "Prata", 15000,
                new BigDecimal("125990.50"), StatusVeiculo.DISPONIVEL);
        veiculo.setId(id);
        return veiculo;
    }

    public static VeiculoResponse response(Long id, String placa) {
        return VeiculoResponse.de(veiculo(id, placa));
    }

    public static final class RequestBuilder {
        private String marca = "Toyota";
        private String modelo = "Corolla XEi";
        private Integer ano = 2024;
        private String placa = PLACA_MERCOSUL;
        private String cor = "Prata";
        private Integer quilometragem = 15000;
        private BigDecimal preco = new BigDecimal("125990.50");
        private StatusVeiculo status = StatusVeiculo.DISPONIVEL;

        public RequestBuilder marca(String marca) {
            this.marca = marca;
            return this;
        }

        public RequestBuilder modelo(String modelo) {
            this.modelo = modelo;
            return this;
        }

        public RequestBuilder ano(Integer ano) {
            this.ano = ano;
            return this;
        }

        public RequestBuilder placa(String placa) {
            this.placa = placa;
            return this;
        }

        public RequestBuilder cor(String cor) {
            this.cor = cor;
            return this;
        }

        public RequestBuilder quilometragem(Integer quilometragem) {
            this.quilometragem = quilometragem;
            return this;
        }

        public RequestBuilder preco(BigDecimal preco) {
            this.preco = preco;
            return this;
        }

        public RequestBuilder status(StatusVeiculo status) {
            this.status = status;
            return this;
        }

        public VeiculoRequest build() {
            return new VeiculoRequest(marca, modelo, ano, placa, cor, quilometragem, preco, status);
        }
    }
}
