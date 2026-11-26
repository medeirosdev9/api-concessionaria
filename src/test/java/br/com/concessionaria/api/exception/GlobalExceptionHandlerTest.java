package br.com.concessionaria.api.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.beans.PropertyChangeEvent;
import java.lang.reflect.Method;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import br.com.concessionaria.api.DadosDeTeste;
import br.com.concessionaria.api.dto.ErroCampo;
import br.com.concessionaria.api.dto.VeiculoRequest;

/**
 * Testes unitários do {@link GlobalExceptionHandler}: os métodos de tratamento são chamados
 * diretamente, sem MockMvc e sem contexto Spring. O comportamento HTTP completo é verificado
 * em {@code VeiculoControllerWebTest}.
 */
@DisplayName("GlobalExceptionHandler (unitário)")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest requisicao;
    private ServletWebRequest webRequest;

    @BeforeEach
    void configurar() {
        handler = new GlobalExceptionHandler();
        requisicao = new MockHttpServletRequest("POST", "/api/veiculos/1");
        webRequest = new ServletWebRequest(requisicao, new MockHttpServletResponse());
    }

    /** Método usado apenas para obter um MethodParameter real nas exceções do Spring. */
    @SuppressWarnings("unused")
    private void metodoDeReferencia(VeiculoRequest request, Long id) {
    }

    private static MethodParameter parametro(int indice) throws NoSuchMethodException {
        Method metodo = GlobalExceptionHandlerTest.class.getDeclaredMethod("metodoDeReferencia",
                VeiculoRequest.class, Long.class);
        return new MethodParameter(metodo, indice);
    }

    private static void assertEstruturaPadrao(ProblemDetail problema, HttpStatus status, String titulo,
            String instancia) {
        assertThat(problema.getStatus()).isEqualTo(status.value());
        assertThat(problema.getTitle()).isEqualTo(titulo);
        // No Spring Framework 7 o type padrão é nulo; pela RFC 9457, type ausente equivale a "about:blank"
        assertThat(problema.getType()).isNull();
        assertThat(problema.getInstance()).isEqualTo(URI.create(instancia));
        assertThat(problema.getProperties()).containsKey(GlobalExceptionHandler.PROPRIEDADE_TIMESTAMP);
        assertThat(problema.getProperties().get(GlobalExceptionHandler.PROPRIEDADE_TIMESTAMP))
                .isInstanceOf(OffsetDateTime.class);
    }

    private static ProblemDetail corpo(ResponseEntity<Object> resposta) {
        assertThat(resposta).isNotNull();
        assertThat(resposta.getBody()).isInstanceOf(ProblemDetail.class);
        return (ProblemDetail) resposta.getBody();
    }

    @Test
    @DisplayName("veículo não encontrado gera 404 com a mensagem da exceção")
    void veiculoNaoEncontrado() {
        ProblemDetail problema = handler.tratarVeiculoNaoEncontrado(new VeiculoNaoEncontradoException(1L), requisicao);

        assertEstruturaPadrao(problema, HttpStatus.NOT_FOUND, "Veículo não encontrado", "/api/veiculos/1");
        assertThat(problema.getDetail()).isEqualTo("Veículo com ID 1 não encontrado.");
    }

    @Test
    @DisplayName("placa duplicada gera 409 com a placa na mensagem")
    void placaDuplicada() {
        ProblemDetail problema = handler.tratarPlacaDuplicada(
                new PlacaDuplicadaException(DadosDeTeste.PLACA_MERCOSUL), requisicao);

        assertEstruturaPadrao(problema, HttpStatus.CONFLICT, "Placa duplicada", "/api/veiculos/1");
        assertThat(problema.getDetail()).isEqualTo("Já existe um veículo cadastrado com a placa ABC1D23.");
    }

    @Test
    @DisplayName("ano inválido gera 400 com o erro associado ao campo ano")
    void anoInvalido() {
        ProblemDetail problema = handler.tratarAnoInvalido(new AnoInvalidoException(2030, 1886, 2027), requisicao);

        String mensagem = "O ano 2030 é inválido. O ano deve estar entre 1886 e 2027.";
        assertEstruturaPadrao(problema, HttpStatus.BAD_REQUEST, "Dados inválidos", "/api/veiculos/1");
        assertThat(problema.getDetail()).isEqualTo(mensagem);
        assertThat(problema.getProperties().get(GlobalExceptionHandler.PROPRIEDADE_ERROS))
                .isEqualTo(List.of(new ErroCampo("ano", mensagem)));
    }

    @Test
    @DisplayName("violação de integridade gera 409 sem expor a mensagem técnica do banco")
    void violacaoDeIntegridade() {
        DataIntegrityViolationException violacao = new DataIntegrityViolationException("SQL [insert into veiculo]",
                new RuntimeException("Unique index violation: PUBLIC.UK_VEICULO_PLACA ON PUBLIC.VEICULO(PLACA)"));

        ProblemDetail problema = handler.tratarViolacaoDeIntegridade(violacao, requisicao);

        assertEstruturaPadrao(problema, HttpStatus.CONFLICT, "Conflito de dados", "/api/veiculos/1");
        assertThat(problema.getDetail())
                .isEqualTo("A operação viola uma restrição de integridade dos dados, como a unicidade da placa.")
                .doesNotContainIgnoringCase("sql")
                .doesNotContain("PUBLIC")
                .doesNotContain("insert");
    }

    @Test
    @DisplayName("erro inesperado gera 500 com mensagem genérica, sem detalhes internos")
    void erroInesperado() {
        RuntimeException erro = new IllegalStateException("Falha em jdbc:h2:mem:concessionaria usuario=sa");

        ProblemDetail problema = handler.tratarErroInesperado(erro, requisicao);

        assertEstruturaPadrao(problema, HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno", "/api/veiculos/1");
        assertThat(problema.getDetail())
                .isEqualTo("Ocorreu um erro interno inesperado. Tente novamente mais tarde.")
                .doesNotContain("jdbc")
                .doesNotContain("IllegalStateException");
        assertThat(problema.getProperties()).doesNotContainKeys("trace", "exception", "stackTrace");
    }

    @Test
    @DisplayName("erros de validação geram 400 com a lista de campos ordenada")
    void errosDeValidacao() throws Exception {
        // Arrange
        BeanPropertyBindingResult resultado = new BeanPropertyBindingResult(DadosDeTeste.request().build(),
                "veiculoRequest");
        resultado.addError(new FieldError("veiculoRequest", "placa", "Formato inválido."));
        resultado.addError(new FieldError("veiculoRequest", "marca", "A marca é obrigatória."));
        resultado.addError(new FieldError("veiculoRequest", "marca", "A marca deve ter no máximo 100 caracteres."));
        MethodArgumentNotValidException excecao = new MethodArgumentNotValidException(parametro(0), resultado);

        // Act
        ResponseEntity<Object> resposta = handler.handleMethodArgumentNotValid(excecao, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        // Assert
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ProblemDetail problema = corpo(resposta);
        assertEstruturaPadrao(problema, HttpStatus.BAD_REQUEST, "Dados inválidos", "/api/veiculos/1");
        assertThat(problema.getDetail()).isEqualTo("Um ou mais campos da requisição são inválidos.");
        assertThat(problema.getProperties().get(GlobalExceptionHandler.PROPRIEDADE_ERROS)).isEqualTo(List.of(
                new ErroCampo("marca", "A marca deve ter no máximo 100 caracteres."),
                new ErroCampo("marca", "A marca é obrigatória."),
                new ErroCampo("placa", "Formato inválido.")));
    }

    @Test
    @DisplayName("JSON ilegível gera 400 com orientação sobre o formato e o status")
    void jsonIlegivel() {
        HttpMessageNotReadableException excecao = new HttpMessageNotReadableException(
                "JSON parse error: Unexpected character", new MockHttpInputMessage(new byte[0]));

        ResponseEntity<Object> resposta = handler.handleHttpMessageNotReadable(excecao, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        ProblemDetail problema = corpo(resposta);
        assertEstruturaPadrao(problema, HttpStatus.BAD_REQUEST, "Requisição inválida", "/api/veiculos/1");
        assertThat(problema.getDetail())
                .contains("DISPONIVEL, RESERVADO ou VENDIDO")
                .doesNotContain("JSON parse error");
    }

    @Test
    @DisplayName("parâmetro de caminho com tipo incompatível gera 400 citando valor e parâmetro")
    void parametroDeCaminhoInvalido() throws Exception {
        MethodArgumentTypeMismatchException excecao = new MethodArgumentTypeMismatchException("abc", Long.class,
                "id", parametro(1), new NumberFormatException("For input string: \"abc\""));

        ResponseEntity<Object> resposta = handler.handleTypeMismatch(excecao, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        ProblemDetail problema = corpo(resposta);
        assertEstruturaPadrao(problema, HttpStatus.BAD_REQUEST, "Parâmetro inválido", "/api/veiculos/1");
        assertThat(problema.getDetail()).isEqualTo("O valor 'abc' não é válido para o parâmetro 'id'.");
    }

    @Test
    @DisplayName("incompatibilidade de tipo em propriedade usa o nome da propriedade")
    void propriedadeComTipoInvalido() {
        TypeMismatchException excecao = new TypeMismatchException(
                new PropertyChangeEvent(this, "ano", null, "dois mil"), Integer.class);

        ResponseEntity<Object> resposta = handler.handleTypeMismatch(excecao, new HttpHeaders(),
                HttpStatus.BAD_REQUEST, webRequest);

        assertThat(corpo(resposta).getDetail()).isEqualTo("O valor 'dois mil' não é válido para o parâmetro 'ano'.");
    }

    @Test
    @DisplayName("handleExceptionInternal preserva a instance já definida")
    void preservaInstanceExistente() {
        ProblemDetail problema = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problema.setInstance(URI.create("/outra"));

        ResponseEntity<Object> resposta = handler.handleExceptionInternal(new RuntimeException(), problema,
                new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);

        assertThat(corpo(resposta).getInstance()).isEqualTo(URI.create("/outra"));
        assertThat(corpo(resposta).getProperties()).containsKey(GlobalExceptionHandler.PROPRIEDADE_TIMESTAMP);
    }

    @Test
    @DisplayName("handleExceptionInternal não define instance quando a requisição não é servlet")
    void requisicaoNaoServlet() {
        ProblemDetail problema = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);

        ResponseEntity<Object> resposta = handler.handleExceptionInternal(new RuntimeException(), problema,
                new HttpHeaders(), HttpStatus.BAD_REQUEST, mock(WebRequest.class));

        assertThat(corpo(resposta).getInstance()).isNull();
        assertThat(corpo(resposta).getProperties()).containsKey(GlobalExceptionHandler.PROPRIEDADE_TIMESTAMP);
    }

    @Test
    @DisplayName("handleExceptionInternal mantém respostas sem corpo ProblemDetail inalteradas")
    void respostaSemProblemDetail() {
        ResponseEntity<Object> resposta = handler.handleExceptionInternal(new RuntimeException(), "texto",
                new HttpHeaders(), HttpStatus.BAD_REQUEST, webRequest);

        assertThat(resposta).isNotNull();
        assertThat(resposta.getBody()).isEqualTo("texto");
    }

    @Test
    @DisplayName("handleExceptionInternal retorna nulo quando a resposta já foi enviada")
    void respostaJaEnviada() {
        MockHttpServletResponse respostaEnviada = new MockHttpServletResponse();
        respostaEnviada.setCommitted(true);
        ServletWebRequest requisicaoEnviada = new ServletWebRequest(requisicao, respostaEnviada);

        ResponseEntity<Object> resposta = handler.handleExceptionInternal(new RuntimeException(),
                ProblemDetail.forStatus(HttpStatus.BAD_REQUEST), new HttpHeaders(), HttpStatus.BAD_REQUEST,
                requisicaoEnviada);

        assertThat(resposta).isNull();
    }
}
