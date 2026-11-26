package br.com.concessionaria.api.dto;

import static br.com.concessionaria.api.DadosDeTeste.request;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.concessionaria.api.DadosDeTeste.RequestBuilder;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/**
 * Testes unitários das restrições declarativas (Jakarta Bean Validation) do {@link VeiculoRequest}
 * e da normalização da placa. Utilizam o validador real do Hibernate Validator, sem Spring.
 */
@DisplayName("VeiculoRequest (validação unitária)")
class VeiculoRequestValidacaoTest {

    private static ValidatorFactory fabrica;
    private static Validator validador;

    @BeforeAll
    static void criarValidador() {
        fabrica = Validation.buildDefaultValidatorFactory();
        validador = fabrica.getValidator();
    }

    @AfterAll
    static void fecharValidador() {
        fabrica.close();
    }

    private static Set<ConstraintViolation<VeiculoRequest>> validar(RequestBuilder builder) {
        return validador.validate(builder.build());
    }

    /** Verifica que existe exatamente uma violação, no campo e com a mensagem esperados. */
    private static void assertViolacaoUnica(RequestBuilder builder, String campo, String mensagem) {
        Set<ConstraintViolation<VeiculoRequest>> violacoes = validar(builder);
        assertThat(violacoes).hasSize(1);
        ConstraintViolation<VeiculoRequest> violacao = violacoes.iterator().next();
        assertThat(violacao.getPropertyPath()).hasToString(campo);
        assertThat(violacao.getMessage()).isEqualTo(mensagem);
    }

    @Test
    @DisplayName("veículo com todos os campos válidos não gera violações")
    void veiculoValido() {
        assertThat(validar(request())).isEmpty();
    }

    @Test
    @DisplayName("todos os campos nulos geram uma violação por campo obrigatório")
    void todosOsCamposNulos() {
        // Arrange
        VeiculoRequest vazio = new VeiculoRequest(null, null, null, null, null, null, null, null);

        // Act
        Set<ConstraintViolation<VeiculoRequest>> violacoes = validador.validate(vazio);

        // Assert
        assertThat(violacoes).extracting(v -> v.getPropertyPath().toString())
                .containsExactlyInAnyOrder("marca", "modelo", "ano", "placa", "cor", "quilometragem", "preco",
                        "status");
    }

    @Nested
    @DisplayName("textos obrigatórios")
    class TextosObrigatorios {

        @ParameterizedTest(name = "marca [{0}] é rejeitada")
        @NullAndEmptySource
        @ValueSource(strings = { "   " })
        void marcaAusente(String marca) {
            assertViolacaoUnica(request().marca(marca), "marca", "A marca é obrigatória.");
        }

        @ParameterizedTest(name = "modelo [{0}] é rejeitado")
        @NullAndEmptySource
        @ValueSource(strings = { "   " })
        void modeloAusente(String modelo) {
            assertViolacaoUnica(request().modelo(modelo), "modelo", "O modelo é obrigatório.");
        }

        @ParameterizedTest(name = "cor [{0}] é rejeitada")
        @NullAndEmptySource
        @ValueSource(strings = { "   " })
        void corAusente(String cor) {
            assertViolacaoUnica(request().cor(cor), "cor", "A cor é obrigatória.");
        }

        @Test
        @DisplayName("marca e modelo com exatamente 100 caracteres e cor com 50 são aceitos")
        void tamanhosNoLimite() {
            assertThat(validar(request().marca("M".repeat(100)).modelo("m".repeat(100)).cor("C".repeat(50))))
                    .isEmpty();
        }

        @Test
        @DisplayName("marca com 101 caracteres é rejeitada")
        void marcaAcimaDoLimite() {
            assertViolacaoUnica(request().marca("M".repeat(101)), "marca",
                    "A marca deve ter no máximo 100 caracteres.");
        }

        @Test
        @DisplayName("modelo com 101 caracteres é rejeitado")
        void modeloAcimaDoLimite() {
            assertViolacaoUnica(request().modelo("m".repeat(101)), "modelo",
                    "O modelo deve ter no máximo 100 caracteres.");
        }

        @Test
        @DisplayName("cor com 51 caracteres é rejeitada")
        void corAcimaDoLimite() {
            assertViolacaoUnica(request().cor("C".repeat(51)), "cor", "A cor deve ter no máximo 50 caracteres.");
        }
    }

    @Nested
    @DisplayName("ano")
    class Ano {

        @Test
        @DisplayName("ano nulo é rejeitado")
        void anoNulo() {
            assertViolacaoUnica(request().ano(null), "ano", "O ano é obrigatório.");
        }

        @ParameterizedTest(name = "ano {0} é rejeitado")
        @ValueSource(ints = { 1885, 0, -1 })
        void anoAbaixoDoMinimo(int ano) {
            assertViolacaoUnica(request().ano(ano), "ano", "O ano deve ser maior ou igual a 1886.");
        }

        @ParameterizedTest(name = "ano {0} é aceito pela validação declarativa")
        @ValueSource(ints = { 1886, 1887, 2024 })
        void anoValido(int ano) {
            assertThat(validar(request().ano(ano))).isEmpty();
        }
    }

    @Nested
    @DisplayName("placa")
    class Placa {

        @ParameterizedTest(name = "placa [{0}] é rejeitada como obrigatória")
        @NullAndEmptySource
        @ValueSource(strings = { "   " })
        void placaAusente(String placa) {
            Set<ConstraintViolation<VeiculoRequest>> violacoes = validar(request().placa(placa));

            assertThat(violacoes).extracting(ConstraintViolation::getMessage).contains("A placa é obrigatória.");
            assertThat(violacoes).allSatisfy(v -> assertThat(v.getPropertyPath()).hasToString("placa"));
        }

        @ParameterizedTest(name = "placa [{0}] tem formato inválido")
        @ValueSource(strings = { "AB1234", "ABCD123", "ABC12345", "1BC1234", "ABC1D2E", "ABC 1234",
                "AB-C1234", "ABC--1234", "ABC1234-", "ÁBC1234", "ABC_1234", "ABC1DD3" })
        void placaComFormatoInvalido(String placa) {
            assertViolacaoUnica(request().placa(placa), "placa",
                    "A placa deve estar no formato antigo (ABC1234) ou Mercosul (ABC1D23).");
        }

        @ParameterizedTest(name = "placa [{0}] é aceita")
        @ValueSource(strings = { "ABC1234", "XYZ9876", "ABC1D23", "BRA2E19" })
        void placaComFormatoValido(String placa) {
            assertThat(validar(request().placa(placa))).isEmpty();
        }

        @ParameterizedTest(name = "[{0}] é normalizada para [{1}]")
        @CsvSource(delimiter = '|', value = {
                "abc1234     | ABC1234",
                "abc1d23     | ABC1D23",
                "'  ABC1234 '| ABC1234",
                "ABC-1234    | ABC1234",
                "abc-1d23    | ABC1D23",
                "' xyz-9876 '| XYZ9876" })
        void normalizaPlaca(String informada, String esperada) {
            // Act
            VeiculoRequest normalizado = request().placa(informada).build();

            // Assert
            assertThat(normalizado.placa()).isEqualTo(esperada);
            assertThat(validador.validate(normalizado)).isEmpty();
        }

        @Test
        @DisplayName("normalização preserva hífen fora da posição esperada, que segue inválido")
        void preservaHifenForaDaPosicao() {
            assertThat(VeiculoRequest.normalizarPlaca("abc1-234")).isEqualTo("ABC1-234");
        }

        @Test
        @DisplayName("normalização de placa nula retorna nulo")
        void normalizaPlacaNula() {
            assertThat(VeiculoRequest.normalizarPlaca(null)).isNull();
        }
    }

    @Nested
    @DisplayName("quilometragem")
    class Quilometragem {

        @Test
        @DisplayName("quilometragem nula é rejeitada")
        void quilometragemNula() {
            assertViolacaoUnica(request().quilometragem(null), "quilometragem", "A quilometragem é obrigatória.");
        }

        @ParameterizedTest(name = "quilometragem {0} é rejeitada")
        @ValueSource(ints = { -1, -1000 })
        void quilometragemNegativa(int quilometragem) {
            assertViolacaoUnica(request().quilometragem(quilometragem), "quilometragem",
                    "A quilometragem deve ser maior ou igual a zero.");
        }

        @ParameterizedTest(name = "quilometragem {0} é aceita")
        @ValueSource(ints = { 0, 1, 250000 })
        void quilometragemValida(int quilometragem) {
            assertThat(validar(request().quilometragem(quilometragem))).isEmpty();
        }
    }

    @Nested
    @DisplayName("preço")
    class Preco {

        @Test
        @DisplayName("preço nulo é rejeitado")
        void precoNulo() {
            assertViolacaoUnica(request().preco(null), "preco", "O preço é obrigatório.");
        }

        @ParameterizedTest(name = "preço {0} é rejeitado por não ser maior que zero")
        @ValueSource(strings = { "0", "0.00", "-0.01", "-100.00" })
        void precoNaoPositivo(String preco) {
            assertViolacaoUnica(request().preco(new BigDecimal(preco)), "preco", "O preço deve ser maior que zero.");
        }

        static Stream<Arguments> precosComPrecisaoInvalida() {
            return Stream.of(
                    Arguments.of("10.999"),
                    Arguments.of("0.001"),
                    Arguments.of("10000000000000.00"));
        }

        @ParameterizedTest(name = "preço {0} excede a precisão monetária")
        @MethodSource("precosComPrecisaoInvalida")
        void precoComPrecisaoInvalida(String preco) {
            assertViolacaoUnica(request().preco(new BigDecimal(preco)), "preco",
                    "O preço deve ter no máximo 13 dígitos inteiros e 2 casas decimais.");
        }

        @ParameterizedTest(name = "preço {0} é aceito")
        @ValueSource(strings = { "0.01", "10", "10.5", "125990.50", "9999999999999.99" })
        void precoValido(String preco) {
            assertThat(validar(request().preco(new BigDecimal(preco)))).isEmpty();
        }
    }

    @Test
    @DisplayName("status nulo é rejeitado")
    void statusNulo() {
        assertViolacaoUnica(request().status(null), "status", "O status é obrigatório.");
    }
}
