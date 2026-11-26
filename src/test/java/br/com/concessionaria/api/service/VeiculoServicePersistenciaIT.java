package br.com.concessionaria.api.service;

import static br.com.concessionaria.api.DadosDeTeste.PLACA_ANTIGA;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_MERCOSUL;
import static br.com.concessionaria.api.DadosDeTeste.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.exception.PlacaDuplicadaException;
import br.com.concessionaria.api.repository.VeiculoRepository;

/**
 * Teste de integração do {@link VeiculoService} com o banco H2 real.
 * <p>
 * Simula a condição de corrida em que duas requisições simultâneas passam pela verificação
 * prévia de placa: o repository real é envolvido de forma que {@code existsByPlaca} e
 * {@code existsByPlacaAndIdNot} sempre respondam "livre", e todas as demais operações são
 * delegadas ao banco. Assim, é a restrição única do H2 que rejeita a gravação, e o teste
 * comprova que o serviço converte essa violação real em {@link PlacaDuplicadaException}.
 */
@DataJpaTest
@DisplayName("VeiculoService + H2 (integração: restrição única sob concorrência)")
class VeiculoServicePersistenciaIT {

    private static final Clock RELOGIO_FIXO = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);

    @Autowired
    private VeiculoRepository repositoryReal;

    private VeiculoService service;

    @BeforeEach
    void configurar() {
        VeiculoRepository repositorySemVerificacaoPrevia =
                mock(VeiculoRepository.class, AdditionalAnswers.delegatesTo(repositoryReal));
        doReturn(false).when(repositorySemVerificacaoPrevia).existsByPlaca(anyString());
        doReturn(false).when(repositorySemVerificacaoPrevia).existsByPlacaAndIdNot(anyString(), anyLong());
        service = new VeiculoService(repositorySemVerificacaoPrevia, RELOGIO_FIXO);
    }

    @Test
    @DisplayName("cadastro concorrente com mesma placa é barrado pelo banco e convertido em PlacaDuplicadaException")
    void cadastroConcorrente() {
        // Arrange
        service.cadastrar(request().build());

        // Act + Assert
        assertThatThrownBy(() -> service.cadastrar(request().placa("abc-1d23").build()))
                .isInstanceOf(PlacaDuplicadaException.class)
                .hasMessage("Já existe um veículo cadastrado com a placa ABC1D23.")
                .hasCauseInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("atualização concorrente para placa de outro veículo é barrada pelo banco")
    void atualizacaoConcorrente() {
        // Arrange
        service.cadastrar(request().build());
        VeiculoResponse outro = service.cadastrar(request().placa(PLACA_ANTIGA).build());

        // Act + Assert
        assertThatThrownBy(() -> service.atualizar(outro.id(), request().placa(PLACA_MERCOSUL).build()))
                .isInstanceOf(PlacaDuplicadaException.class)
                .hasCauseInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("cadastro com placa livre é gravado normalmente no banco")
    void cadastroSemConflito() {
        // Act
        VeiculoResponse criado = service.cadastrar(request().build());

        // Assert
        assertThat(criado.id()).isNotNull();
        assertThat(repositoryReal.existsByPlaca(PLACA_MERCOSUL)).isTrue();
    }
}
