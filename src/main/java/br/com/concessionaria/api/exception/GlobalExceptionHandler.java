package br.com.concessionaria.api.exception;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import br.com.concessionaria.api.dto.ErroCampo;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Tratamento global de exceções. Todas as respostas de erro seguem o formato
 * Problem Details (RFC 9457), com mensagens em português.
 * <p>
 * Estende {@link ResponseEntityExceptionHandler} para que as exceções padrão do Spring MVC
 * (método não suportado, tipo de mídia não suportado, rota inexistente etc.) mantenham
 * seus códigos HTTP corretos em vez de caírem no tratamento genérico de erro 500.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final String PROPRIEDADE_ERROS = "erros";
    static final String PROPRIEDADE_TIMESTAMP = "timestamp";

    @ExceptionHandler(VeiculoNaoEncontradoException.class)
    public ProblemDetail tratarVeiculoNaoEncontrado(VeiculoNaoEncontradoException ex, HttpServletRequest request) {
        return criarProblema(HttpStatus.NOT_FOUND, "Veículo não encontrado", ex.getMessage(), request);
    }

    @ExceptionHandler(PlacaDuplicadaException.class)
    public ProblemDetail tratarPlacaDuplicada(PlacaDuplicadaException ex, HttpServletRequest request) {
        return criarProblema(HttpStatus.CONFLICT, "Placa duplicada", ex.getMessage(), request);
    }

    @ExceptionHandler(AnoInvalidoException.class)
    public ProblemDetail tratarAnoInvalido(AnoInvalidoException ex, HttpServletRequest request) {
        ProblemDetail problema = criarProblema(HttpStatus.BAD_REQUEST, "Dados inválidos", ex.getMessage(), request);
        problema.setProperty(PROPRIEDADE_ERROS, List.of(new ErroCampo("ano", ex.getMessage())));
        return problema;
    }

    /**
     * Violações de integridade que escaparam da camada de serviço (salvaguarda).
     * A mensagem técnica do banco não é exposta ao cliente.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail tratarViolacaoDeIntegridade(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Violação de integridade de dados: {}", ex.getMostSpecificCause().getMessage());
        return criarProblema(HttpStatus.CONFLICT, "Conflito de dados",
                "A operação viola uma restrição de integridade dos dados, como a unicidade da placa.", request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail tratarErroInesperado(Exception ex, HttpServletRequest request) {
        log.error("Erro interno inesperado ao processar {} {}", request.getMethod(), request.getRequestURI(), ex);
        return criarProblema(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno",
                "Ocorreu um erro interno inesperado. Tente novamente mais tarde.", request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErroCampo> erros = ex.getBindingResult().getFieldErrors().stream()
                .map(erro -> new ErroCampo(erro.getField(), erro.getDefaultMessage()))
                .sorted(Comparator.comparing(ErroCampo::campo).thenComparing(ErroCampo::mensagem))
                .toList();

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Um ou mais campos da requisição são inválidos.");
        problema.setTitle("Dados inválidos");
        problema.setProperty(PROPRIEDADE_ERROS, erros);
        return handleExceptionInternal(ex, problema, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** JSON malformado, tipo incompatível em um campo ou valor inexistente no enum de status. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "O corpo da requisição é inválido. Verifique a sintaxe do JSON, os tipos dos campos "
                        + "e se o status é DISPONIVEL, RESERVADO ou VENDIDO.");
        problema.setTitle("Requisição inválida");
        return handleExceptionInternal(ex, problema, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** Parâmetro de caminho em formato incompatível, como {@code /api/veiculos/abc}. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        String parametro = ex instanceof MethodArgumentTypeMismatchException m ? m.getName() : ex.getPropertyName();
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "O valor '" + ex.getValue() + "' não é válido para o parâmetro '" + parametro + "'.");
        problema.setTitle("Parâmetro inválido");
        return handleExceptionInternal(ex, problema, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** Completa todas as respostas tratadas pela classe base com instance e timestamp. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> resposta = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (resposta != null && resposta.getBody() instanceof ProblemDetail problema) {
            if (problema.getInstance() == null && request instanceof ServletWebRequest servletRequest) {
                problema.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
            }
            problema.setProperty(PROPRIEDADE_TIMESTAMP, OffsetDateTime.now());
        }
        return resposta;
    }

    private static ProblemDetail criarProblema(HttpStatus status, String titulo, String detalhe,
            HttpServletRequest request) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo);
        problema.setInstance(URI.create(request.getRequestURI()));
        problema.setProperty(PROPRIEDADE_TIMESTAMP, OffsetDateTime.now());
        return problema;
    }
}
