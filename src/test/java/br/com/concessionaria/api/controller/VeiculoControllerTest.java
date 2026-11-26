package br.com.concessionaria.api.controller;

import static br.com.concessionaria.api.DadosDeTeste.PLACA_ANTIGA;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_MERCOSUL;
import static br.com.concessionaria.api.DadosDeTeste.request;
import static br.com.concessionaria.api.DadosDeTeste.response;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.exception.VeiculoNaoEncontradoException;
import br.com.concessionaria.api.service.VeiculoService;

/**
 * Testes unitários isolados do {@link VeiculoController}: chamadas diretas aos métodos,
 * sem servidor, sem MockMvc e sem contexto Spring.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("VeiculoController (unitário isolado)")
class VeiculoControllerTest {

    @Mock
    private VeiculoService service;

    private VeiculoController controller;

    @BeforeEach
    void configurar() {
        controller = new VeiculoController(service);
    }

    @Test
    @DisplayName("cadastrar retorna 201 com Location apontando para o recurso criado")
    void cadastrarRetorna201ComLocation() {
        // Arrange
        VeiculoRequest request = request().build();
        VeiculoResponse criado = response(10L, PLACA_MERCOSUL);
        when(service.cadastrar(request)).thenReturn(criado);

        // Act
        ResponseEntity<VeiculoResponse> resposta =
                controller.cadastrar(request, UriComponentsBuilder.fromUriString("http://localhost:8080"));

        // Assert
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resposta.getHeaders().getLocation()).isEqualTo(URI.create("http://localhost:8080/api/veiculos/10"));
        assertThat(resposta.getBody()).isEqualTo(criado);
    }

    @Test
    @DisplayName("listar delega ao serviço e retorna a lista recebida")
    void listarDelegaAoServico() {
        // Arrange
        List<VeiculoResponse> veiculos = List.of(response(1L, PLACA_MERCOSUL), response(2L, PLACA_ANTIGA));
        when(service.listar()).thenReturn(veiculos);

        // Act + Assert
        assertThat(controller.listar()).isEqualTo(veiculos);
    }

    @Test
    @DisplayName("buscarPorId retorna o veículo do serviço")
    void buscarPorIdRetornaVeiculo() {
        // Arrange
        VeiculoResponse veiculo = response(1L, PLACA_MERCOSUL);
        when(service.buscarPorId(1L)).thenReturn(veiculo);

        // Act + Assert
        assertThat(controller.buscarPorId(1L)).isEqualTo(veiculo);
    }

    @Test
    @DisplayName("buscarPorId propaga a exceção de veículo não encontrado")
    void buscarPorIdPropagaNaoEncontrado() {
        // Arrange
        when(service.buscarPorId(99L)).thenThrow(new VeiculoNaoEncontradoException(99L));

        // Act + Assert
        assertThatThrownBy(() -> controller.buscarPorId(99L)).isInstanceOf(VeiculoNaoEncontradoException.class);
    }

    @Test
    @DisplayName("atualizar retorna o veículo atualizado pelo serviço")
    void atualizarRetornaVeiculoAtualizado() {
        // Arrange
        VeiculoRequest request = request().placa(PLACA_ANTIGA).build();
        VeiculoResponse atualizado = response(1L, PLACA_ANTIGA);
        when(service.atualizar(1L, request)).thenReturn(atualizado);

        // Act + Assert
        assertThat(controller.atualizar(1L, request)).isEqualTo(atualizado);
    }

    @Test
    @DisplayName("excluir retorna 204 sem corpo e delega a exclusão")
    void excluirRetorna204SemCorpo() {
        // Act
        ResponseEntity<Void> resposta = controller.excluir(1L);

        // Assert
        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(resposta.getBody()).isNull();
        verify(service).excluir(1L);
    }
}
