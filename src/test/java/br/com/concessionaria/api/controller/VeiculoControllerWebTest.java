package br.com.concessionaria.api.controller;

import static br.com.concessionaria.api.DadosDeTeste.JSON_VALIDO;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_ANTIGA;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_MERCOSUL;
import static br.com.concessionaria.api.DadosDeTeste.response;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.exception.AnoInvalidoException;
import br.com.concessionaria.api.exception.PlacaDuplicadaException;
import br.com.concessionaria.api.exception.VeiculoNaoEncontradoException;
import br.com.concessionaria.api.service.VeiculoService;

/**
 * Testes da camada web com {@link WebMvcTest}: carrega somente o MVC (controller, conversão
 * JSON, Bean Validation e {@code GlobalExceptionHandler}), com o serviço substituído por um mock.
 * Não acessa o banco de dados.
 */
@WebMvcTest(VeiculoController.class)
@DisplayName("VeiculoController (camada web / MockMvc)")
class VeiculoControllerWebTest {

    private static final String URL = "/api/veiculos";
    private static final MediaType PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VeiculoService service;

    private ResultActions enviar(org.springframework.test.web.servlet.RequestBuilder requisicao) throws Exception {
        return mockMvc.perform(requisicao);
    }

    private static String jsonCom(String campo, String valorJson) {
        return JSON_VALIDO.replaceFirst("\"" + campo + "\": [^,\\n]+", "\"" + campo + "\": " + valorJson);
    }

    /** Verifica a estrutura comum das respostas de erro (Problem Details). */
    private static void assertProblema(ResultActions resultado, int status, String titulo) throws Exception {
        resultado.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                // Spring Framework 7 omite o type padrão; pela RFC 9457, type ausente equivale a "about:blank"
                .andExpect(jsonPath("$.type").doesNotExist())
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.title").value(titulo))
                .andExpect(jsonPath("$.detail", notNullValue()))
                .andExpect(jsonPath("$.instance", notNullValue()))
                .andExpect(jsonPath("$.timestamp", notNullValue()))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
    }

    @Nested
    @DisplayName("POST /api/veiculos")
    class Cadastrar {

        @Test
        @DisplayName("201 com corpo do veículo e cabeçalho Location")
        void cadastroValido() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class))).thenReturn(response(1L, PLACA_MERCOSUL));

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO));

            // Assert
            resultado.andExpect(status().isCreated())
                    .andExpect(header().string("Location", "http://localhost/api/veiculos/1"))
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.marca").value("Toyota"))
                    .andExpect(jsonPath("$.modelo").value("Corolla XEi"))
                    .andExpect(jsonPath("$.ano").value(2024))
                    .andExpect(jsonPath("$.placa").value(PLACA_MERCOSUL))
                    .andExpect(jsonPath("$.cor").value("Prata"))
                    .andExpect(jsonPath("$.quilometragem").value(15000))
                    .andExpect(jsonPath("$.preco").value(125990.5))
                    .andExpect(jsonPath("$.status").value("DISPONIVEL"));
        }

        @Test
        @DisplayName("envia ao serviço a placa normalizada")
        void enviaPlacaNormalizada() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class))).thenReturn(response(1L, PLACA_MERCOSUL));

            // Act
            enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(jsonCom("placa", "\" abc-1d23 \"")))
                    .andExpect(status().isCreated());

            // Assert
            ArgumentCaptor<VeiculoRequest> captor = ArgumentCaptor.forClass(VeiculoRequest.class);
            verify(service).cadastrar(captor.capture());
            assertThat(captor.getValue().placa()).isEqualTo(PLACA_MERCOSUL);
        }

        @Test
        @DisplayName("400 com a lista de campos inválidos, sem chamar o serviço")
        void dadosInvalidos() throws Exception {
            // Arrange
            String json = """
                    {
                      "marca": "",
                      "modelo": "Corolla",
                      "ano": 1800,
                      "placa": "1234ABC",
                      "cor": "Prata",
                      "quilometragem": -5,
                      "preco": 0,
                      "status": "DISPONIVEL"
                    }""";

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(json));

            // Assert
            assertProblema(resultado, 400, "Dados inválidos");
            resultado.andExpect(jsonPath("$.instance").value(URL))
                    .andExpect(jsonPath("$.detail").value("Um ou mais campos da requisição são inválidos."))
                    .andExpect(jsonPath("$.erros", hasSize(5)))
                    .andExpect(jsonPath("$.erros[*].campo", org.hamcrest.Matchers.contains(
                            "ano", "marca", "placa", "preco", "quilometragem")))
                    .andExpect(jsonPath("$.erros[?(@.campo == 'marca')].mensagem").value("A marca é obrigatória."));
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("400 quando o ano ultrapassa o limite validado pelo serviço")
        void anoAcimaDoLimite() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class))).thenThrow(new AnoInvalidoException(2099, 1886, 2027));

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON)
                    .content(jsonCom("ano", "2099")));

            // Assert
            assertProblema(resultado, 400, "Dados inválidos");
            resultado.andExpect(jsonPath("$.erros[0].campo").value("ano"));
        }

        @Test
        @DisplayName("409 quando a placa já está cadastrada")
        void placaDuplicada() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class))).thenThrow(new PlacaDuplicadaException(PLACA_MERCOSUL));

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO));

            // Assert
            assertProblema(resultado, 409, "Placa duplicada");
            resultado.andExpect(jsonPath("$.detail").value("Já existe um veículo cadastrado com a placa ABC1D23."));
        }

        @Test
        @DisplayName("409 sem detalhes técnicos quando o banco rejeita a operação por integridade")
        void violacaoDeIntegridade() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class))).thenThrow(new DataIntegrityViolationException(
                    "could not execute statement [insert into veiculo ...]"));

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO));

            // Assert
            assertProblema(resultado, 409, "Conflito de dados");
            resultado.andExpect(content().string(not(containsString("insert into"))));
        }

        @Test
        @DisplayName("400 para JSON malformado")
        void jsonMalformado() throws Exception {
            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"marca\": \"Toyota\", "));

            // Assert
            assertProblema(resultado, 400, "Requisição inválida");
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("400 para status inexistente no enum")
        void statusInvalido() throws Exception {
            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON)
                    .content(jsonCom("status", "\"USADO\"")));

            // Assert
            assertProblema(resultado, 400, "Requisição inválida");
            resultado.andExpect(jsonPath("$.detail", containsString("DISPONIVEL, RESERVADO ou VENDIDO")));
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("400 para tipo incompatível em campo numérico")
        void tipoIncompativel() throws Exception {
            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON)
                    .content(jsonCom("quilometragem", "\"muitos\"")));

            // Assert
            assertProblema(resultado, 400, "Requisição inválida");
        }

        @Test
        @DisplayName("415 para Content-Type incompatível")
        void contentTypeIncompativel() throws Exception {
            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.TEXT_PLAIN).content("Toyota Corolla"));

            // Assert
            assertProblema(resultado, 415, "Tipo de mídia não suportado");
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("500 com mensagem genérica, sem expor detalhes internos")
        void erroInesperado() throws Exception {
            // Arrange
            when(service.cadastrar(any(VeiculoRequest.class)))
                    .thenThrow(new IllegalStateException("Conexão recusada em jdbc:h2:mem:concessionaria"));

            // Act
            ResultActions resultado = enviar(post(URL).contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO));

            // Assert
            assertProblema(resultado, 500, "Erro interno");
            resultado.andExpect(jsonPath("$.detail")
                            .value("Ocorreu um erro interno inesperado. Tente novamente mais tarde."))
                    .andExpect(content().string(not(containsString("jdbc"))))
                    .andExpect(content().string(not(containsString("IllegalStateException"))));
        }
    }

    @Nested
    @DisplayName("GET /api/veiculos")
    class Listar {

        @Test
        @DisplayName("200 com os veículos cadastrados")
        void listaComVeiculos() throws Exception {
            // Arrange
            when(service.listar()).thenReturn(List.of(response(1L, PLACA_MERCOSUL), response(2L, PLACA_ANTIGA)));

            // Act + Assert
            enviar(get(URL))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].id").value(1))
                    .andExpect(jsonPath("$[0].placa").value(PLACA_MERCOSUL))
                    .andExpect(jsonPath("$[1].id").value(2))
                    .andExpect(jsonPath("$[1].placa").value(PLACA_ANTIGA));
        }

        @Test
        @DisplayName("200 com lista vazia quando não há veículos")
        void listaVazia() throws Exception {
            // Arrange
            when(service.listar()).thenReturn(List.of());

            // Act + Assert
            enviar(get(URL))
                    .andExpect(status().isOk())
                    .andExpect(content().json("[]"));
        }
    }

    @Nested
    @DisplayName("GET /api/veiculos/{id}")
    class BuscarPorId {

        @Test
        @DisplayName("200 com o veículo encontrado")
        void encontrado() throws Exception {
            // Arrange
            when(service.buscarPorId(1L)).thenReturn(response(1L, PLACA_MERCOSUL));

            // Act + Assert
            enviar(get(URL + "/1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.placa").value(PLACA_MERCOSUL));
        }

        @Test
        @DisplayName("404 para veículo inexistente")
        void inexistente() throws Exception {
            // Arrange
            when(service.buscarPorId(99L)).thenThrow(new VeiculoNaoEncontradoException(99L));

            // Act
            ResultActions resultado = enviar(get(URL + "/99"));

            // Assert
            assertProblema(resultado, 404, "Veículo não encontrado");
            resultado.andExpect(jsonPath("$.detail").value("Veículo com ID 99 não encontrado."))
                    .andExpect(jsonPath("$.instance").value(URL + "/99"));
        }

        @Test
        @DisplayName("400 para ID em formato inválido")
        void idInvalido() throws Exception {
            // Act
            ResultActions resultado = enviar(get(URL + "/abc"));

            // Assert
            assertProblema(resultado, 400, "Parâmetro inválido");
            resultado.andExpect(jsonPath("$.detail").value("O valor 'abc' não é válido para o parâmetro 'id'."));
            verifyNoInteractions(service);
        }
    }

    @Nested
    @DisplayName("PUT /api/veiculos/{id}")
    class Atualizar {

        @Test
        @DisplayName("200 com o veículo atualizado")
        void atualizacaoValida() throws Exception {
            // Arrange
            when(service.atualizar(eq(1L), any(VeiculoRequest.class))).thenReturn(response(1L, PLACA_MERCOSUL));

            // Act + Assert
            enviar(put(URL + "/1").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(1))
                    .andExpect(jsonPath("$.placa").value(PLACA_MERCOSUL));
            verify(service).atualizar(eq(1L), any(VeiculoRequest.class));
        }

        @Test
        @DisplayName("404 para veículo inexistente")
        void inexistente() throws Exception {
            // Arrange
            when(service.atualizar(eq(99L), any(VeiculoRequest.class)))
                    .thenThrow(new VeiculoNaoEncontradoException(99L));

            // Act + Assert
            assertProblema(enviar(put(URL + "/99").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO)),
                    404, "Veículo não encontrado");
        }

        @Test
        @DisplayName("400 para dados inválidos, sem chamar o serviço")
        void dadosInvalidos() throws Exception {
            // Act
            ResultActions resultado = enviar(put(URL + "/1").contentType(MediaType.APPLICATION_JSON)
                    .content(jsonCom("preco", "10.999")));

            // Assert
            assertProblema(resultado, 400, "Dados inválidos");
            resultado.andExpect(jsonPath("$.erros[0].campo").value("preco"));
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("409 para placa pertencente a outro veículo")
        void placaDuplicada() throws Exception {
            // Arrange
            when(service.atualizar(eq(1L), any(VeiculoRequest.class)))
                    .thenThrow(new PlacaDuplicadaException(PLACA_MERCOSUL));

            // Act + Assert
            assertProblema(enviar(put(URL + "/1").contentType(MediaType.APPLICATION_JSON).content(JSON_VALIDO)),
                    409, "Placa duplicada");
        }
    }

    @Nested
    @DisplayName("DELETE /api/veiculos/{id}")
    class Excluir {

        @Test
        @DisplayName("204 sem corpo")
        void exclusaoValida() throws Exception {
            // Act + Assert
            enviar(delete(URL + "/1"))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));
            verify(service).excluir(1L);
        }

        @Test
        @DisplayName("404 para veículo inexistente")
        void inexistente() throws Exception {
            // Arrange
            doThrow(new VeiculoNaoEncontradoException(99L)).when(service).excluir(99L);

            // Act + Assert
            assertProblema(enviar(delete(URL + "/99")), 404, "Veículo não encontrado");
        }
    }

    @Nested
    @DisplayName("erros do Spring MVC")
    class ErrosDoSpringMvc {

        @Test
        @DisplayName("405 para método HTTP não permitido, com cabeçalho Allow")
        void metodoNaoPermitido() throws Exception {
            // Act
            ResultActions resultado = enviar(patch(URL + "/1").contentType(MediaType.APPLICATION_JSON)
                    .content(JSON_VALIDO));

            // Assert
            assertProblema(resultado, 405, "Método não permitido");
            resultado.andExpect(header().string("Allow", containsString("PUT")))
                    .andExpect(jsonPath("$.detail").value("O método HTTP utilizado não é suportado por este recurso."));
            verifyNoInteractions(service);
        }

        @Test
        @DisplayName("404 para rota inexistente")
        void rotaInexistente() throws Exception {
            // Act
            ResultActions resultado = enviar(get("/api/rota-inexistente"));

            // Assert
            assertProblema(resultado, 404, "Recurso não encontrado");
            resultado.andExpect(jsonPath("$.detail").value("O recurso solicitado não existe."));
        }
    }
}
