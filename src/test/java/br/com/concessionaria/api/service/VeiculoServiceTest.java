package br.com.concessionaria.api.service;

import static br.com.concessionaria.api.DadosDeTeste.PLACA_ANTIGA;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_MERCOSUL;
import static br.com.concessionaria.api.DadosDeTeste.request;
import static br.com.concessionaria.api.DadosDeTeste.veiculo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.exception.AnoInvalidoException;
import br.com.concessionaria.api.exception.PlacaDuplicadaException;
import br.com.concessionaria.api.exception.VeiculoNaoEncontradoException;
import br.com.concessionaria.api.model.StatusVeiculo;
import br.com.concessionaria.api.model.Veiculo;
import br.com.concessionaria.api.repository.VeiculoRepository;

/**
 * Testes unitários do {@link VeiculoService}: sem contexto Spring e sem banco de dados.
 * O relógio é fixado em 15/06/2026, portanto o ano máximo permitido é 2027.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("VeiculoService (unitário)")
class VeiculoServiceTest {

    private static final Clock RELOGIO_FIXO = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);
    private static final Sort ORDENACAO_POR_ID = Sort.by(Sort.Direction.ASC, "id");

    @Mock
    private VeiculoRepository repository;

    private VeiculoService service;

    @BeforeEach
    void configurar() {
        service = new VeiculoService(repository, RELOGIO_FIXO);
    }

    /** Simula o banco atribuindo o ID gerado ao salvar. */
    private void simularGravacaoComId(Long idGerado) {
        when(repository.saveAndFlush(any(Veiculo.class))).thenAnswer(invocacao -> {
            Veiculo veiculo = invocacao.getArgument(0);
            if (veiculo.getId() == null) {
                veiculo.setId(idGerado);
            }
            return veiculo;
        });
    }

    private static DataIntegrityViolationException violacaoDaRestricaoDePlaca() {
        return new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("Unique index or primary key violation: \"PUBLIC.UK_VEICULO_PLACA_INDEX_5 "
                        + "ON PUBLIC.VEICULO(PLACA NULLS FIRST) VALUES ( /* 1 */ 'ABC1D23' )\""));
    }

    @Nested
    @DisplayName("cadastrar")
    class Cadastrar {

        @Test
        @DisplayName("cadastra veículo válido mapeando todos os campos para a entidade e para a resposta")
        void cadastraVeiculoValido() {
            // Arrange
            VeiculoRequest request = request().build();
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.cadastrar(request);

            // Assert
            ArgumentCaptor<Veiculo> captor = ArgumentCaptor.forClass(Veiculo.class);
            verify(repository).saveAndFlush(captor.capture());
            Veiculo gravado = captor.getValue();
            assertThat(gravado.getMarca()).isEqualTo("Toyota");
            assertThat(gravado.getModelo()).isEqualTo("Corolla XEi");
            assertThat(gravado.getAno()).isEqualTo(2024);
            assertThat(gravado.getPlaca()).isEqualTo(PLACA_MERCOSUL);
            assertThat(gravado.getCor()).isEqualTo("Prata");
            assertThat(gravado.getQuilometragem()).isEqualTo(15000);
            assertThat(gravado.getPreco()).isEqualByComparingTo("125990.50");
            assertThat(gravado.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);

            assertThat(resposta).isEqualTo(new VeiculoResponse(1L, "Toyota", "Corolla XEi", 2024,
                    PLACA_MERCOSUL, "Prata", 15000, new BigDecimal("125990.50"), StatusVeiculo.DISPONIVEL));
        }

        @Test
        @DisplayName("grava a placa já normalizada pelo DTO")
        void gravaPlacaNormalizada() {
            // Arrange
            VeiculoRequest request = request().placa(" abc-1234 ").build();
            when(repository.existsByPlaca("ABC1234")).thenReturn(false);
            simularGravacaoComId(7L);

            // Act
            VeiculoResponse resposta = service.cadastrar(request);

            // Assert
            assertThat(resposta.placa()).isEqualTo("ABC1234");
            verify(repository).existsByPlaca("ABC1234");
        }

        @Test
        @DisplayName("rejeita placa duplicada sem gravar")
        void rejeitaPlacaDuplicada() {
            // Arrange
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(true);

            // Act + Assert
            assertThatThrownBy(() -> service.cadastrar(request().build()))
                    .isInstanceOf(PlacaDuplicadaException.class)
                    .hasMessage("Já existe um veículo cadastrado com a placa ABC1D23.");
            verify(repository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("rejeita ano superior ao ano atual + 1 sem consultar nem gravar")
        void rejeitaAnoAcimaDoLimite() {
            // Act + Assert
            assertThatThrownBy(() -> service.cadastrar(request().ano(2028).build()))
                    .isInstanceOf(AnoInvalidoException.class)
                    .hasMessage("O ano 2028 é inválido. O ano deve estar entre 1886 e 2027.");
            verifyNoInteractions(repository);
        }

        @Test
        @DisplayName("aceita ano exatamente igual ao ano atual + 1")
        void aceitaAnoNoLimite() {
            // Arrange
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.cadastrar(request().ano(2027).build());

            // Assert
            assertThat(resposta.ano()).isEqualTo(2027);
        }

        @Test
        @DisplayName("não valida ano nulo, cuja obrigatoriedade é responsabilidade do Bean Validation no DTO")
        void anoNuloNaoEValidadoPeloServico() {
            // Arrange
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.cadastrar(request().ano(null).build());

            // Assert
            assertThat(resposta.ano()).isNull();
            verify(repository).saveAndFlush(any(Veiculo.class));
        }

        @Test
        @DisplayName("usa o fuso horário do relógio para definir o ano atual")
        void usaFusoHorarioDoRelogio() {
            // Arrange: 01/01/2027 01:00 UTC ainda é 31/12/2026 em São Paulo (ano máximo 2027)
            Clock relogioSaoPaulo = Clock.fixed(Instant.parse("2027-01-01T01:00:00Z"), ZoneId.of("America/Sao_Paulo"));
            VeiculoService serviceSaoPaulo = new VeiculoService(repository, relogioSaoPaulo);

            // Act + Assert
            assertThatThrownBy(() -> serviceSaoPaulo.cadastrar(request().ano(2028).build()))
                    .isInstanceOf(AnoInvalidoException.class)
                    .hasMessageContaining("entre 1886 e 2027");
        }

        @Test
        @DisplayName("converte violação da restrição única da placa (concorrência) em PlacaDuplicadaException")
        void converteViolacaoDeUnicidade() {
            // Arrange: a verificação prévia passou, mas outra requisição gravou a mesma placa antes
            DataIntegrityViolationException violacao = violacaoDaRestricaoDePlaca();
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            when(repository.saveAndFlush(any(Veiculo.class))).thenThrow(violacao);

            // Act + Assert
            assertThatThrownBy(() -> service.cadastrar(request().build()))
                    .isInstanceOf(PlacaDuplicadaException.class)
                    .hasMessage("Já existe um veículo cadastrado com a placa ABC1D23.")
                    .hasCause(violacao);
        }

        @Test
        @DisplayName("propaga sem conversão outras violações de integridade")
        void propagaOutrasViolacoes() {
            // Arrange
            DataIntegrityViolationException violacao = new DataIntegrityViolationException("erro",
                    new RuntimeException("NULL not allowed for column \"MARCA\""));
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            when(repository.saveAndFlush(any(Veiculo.class))).thenThrow(violacao);

            // Act + Assert
            assertThatThrownBy(() -> service.cadastrar(request().build())).isSameAs(violacao);
        }

        @Test
        @DisplayName("propaga violação de integridade sem mensagem")
        void propagaViolacaoSemMensagem() {
            // Arrange
            DataIntegrityViolationException violacao = new DataIntegrityViolationException(null);
            when(repository.existsByPlaca(PLACA_MERCOSUL)).thenReturn(false);
            when(repository.saveAndFlush(any(Veiculo.class))).thenThrow(violacao);

            // Act + Assert
            assertThatThrownBy(() -> service.cadastrar(request().build())).isSameAs(violacao);
        }
    }

    @Nested
    @DisplayName("listar")
    class Listar {

        @Test
        @DisplayName("retorna os veículos convertidos para resposta, ordenados por ID")
        void listaVeiculos() {
            // Arrange
            when(repository.findAll(ORDENACAO_POR_ID))
                    .thenReturn(List.of(veiculo(1L, PLACA_MERCOSUL), veiculo(2L, PLACA_ANTIGA)));

            // Act
            List<VeiculoResponse> resposta = service.listar();

            // Assert
            assertThat(resposta).extracting(VeiculoResponse::id, VeiculoResponse::placa)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(1L, PLACA_MERCOSUL),
                            org.assertj.core.groups.Tuple.tuple(2L, PLACA_ANTIGA));
            verify(repository).findAll(ORDENACAO_POR_ID);
        }

        @Test
        @DisplayName("retorna lista vazia quando não há veículos")
        void listaVazia() {
            // Arrange
            when(repository.findAll(ORDENACAO_POR_ID)).thenReturn(List.of());

            // Act + Assert
            assertThat(service.listar()).isEmpty();
        }
    }

    @Nested
    @DisplayName("buscarPorId")
    class BuscarPorId {

        @Test
        @DisplayName("retorna o veículo existente")
        void buscaExistente() {
            // Arrange
            when(repository.findById(1L)).thenReturn(Optional.of(veiculo(1L, PLACA_MERCOSUL)));

            // Act
            VeiculoResponse resposta = service.buscarPorId(1L);

            // Assert
            assertThat(resposta.id()).isEqualTo(1L);
            assertThat(resposta.placa()).isEqualTo(PLACA_MERCOSUL);
        }

        @Test
        @DisplayName("lança VeiculoNaoEncontradoException para ID inexistente")
        void buscaInexistente() {
            // Arrange
            when(repository.findById(99L)).thenReturn(Optional.empty());

            // Act + Assert
            assertThatThrownBy(() -> service.buscarPorId(99L))
                    .isInstanceOf(VeiculoNaoEncontradoException.class)
                    .hasMessage("Veículo com ID 99 não encontrado.");
        }
    }

    @Nested
    @DisplayName("atualizar")
    class Atualizar {

        @Test
        @DisplayName("atualiza todos os campos do veículo existente")
        void atualizaTodosOsCampos() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            VeiculoRequest novosDados = request()
                    .marca("Honda").modelo("Civic Touring").ano(2025).placa(PLACA_ANTIGA).cor("Preto")
                    .quilometragem(0).preco(new BigDecimal("189900.00")).status(StatusVeiculo.RESERVADO)
                    .build();
            when(repository.findById(1L)).thenReturn(Optional.of(existente));
            when(repository.existsByPlacaAndIdNot(PLACA_ANTIGA, 1L)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.atualizar(1L, novosDados);

            // Assert
            verify(repository).saveAndFlush(existente);
            assertThat(existente.getId()).isEqualTo(1L);
            assertThat(existente.getMarca()).isEqualTo("Honda");
            assertThat(existente.getModelo()).isEqualTo("Civic Touring");
            assertThat(existente.getAno()).isEqualTo(2025);
            assertThat(existente.getPlaca()).isEqualTo(PLACA_ANTIGA);
            assertThat(existente.getCor()).isEqualTo("Preto");
            assertThat(existente.getQuilometragem()).isZero();
            assertThat(existente.getPreco()).isEqualByComparingTo("189900.00");
            assertThat(existente.getStatus()).isEqualTo(StatusVeiculo.RESERVADO);
            assertThat(resposta).isEqualTo(new VeiculoResponse(1L, "Honda", "Civic Touring", 2025,
                    PLACA_ANTIGA, "Preto", 0, new BigDecimal("189900.00"), StatusVeiculo.RESERVADO));
        }

        @Test
        @DisplayName("permite manter a placa do próprio veículo")
        void mantemPlacaOriginal() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));
            when(repository.existsByPlacaAndIdNot(PLACA_MERCOSUL, 1L)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.atualizar(1L, request().cor("Branco").build());

            // Assert
            assertThat(resposta.placa()).isEqualTo(PLACA_MERCOSUL);
            assertThat(resposta.cor()).isEqualTo("Branco");
            verify(repository).existsByPlacaAndIdNot(PLACA_MERCOSUL, 1L);
            verify(repository, never()).existsByPlaca(anyString());
        }

        @Test
        @DisplayName("permite trocar para uma nova placa disponível")
        void trocaParaPlacaDisponivel() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));
            when(repository.existsByPlacaAndIdNot("DEF5G67", 1L)).thenReturn(false);
            simularGravacaoComId(1L);

            // Act
            VeiculoResponse resposta = service.atualizar(1L, request().placa("def-5g67").build());

            // Assert
            assertThat(resposta.placa()).isEqualTo("DEF5G67");
        }

        @Test
        @DisplayName("lança VeiculoNaoEncontradoException para ID inexistente sem gravar")
        void atualizaInexistente() {
            // Arrange
            when(repository.findById(99L)).thenReturn(Optional.empty());

            // Act + Assert
            assertThatThrownBy(() -> service.atualizar(99L, request().build()))
                    .isInstanceOf(VeiculoNaoEncontradoException.class)
                    .hasMessage("Veículo com ID 99 não encontrado.");
            verify(repository).findById(99L);
            verifyNoMoreInteractions(repository);
        }

        @Test
        @DisplayName("rejeita placa pertencente a outro veículo sem alterar nem gravar")
        void rejeitaPlacaDeOutroVeiculo() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));
            when(repository.existsByPlacaAndIdNot(PLACA_ANTIGA, 1L)).thenReturn(true);

            // Act + Assert
            assertThatThrownBy(() -> service.atualizar(1L, request().placa(PLACA_ANTIGA).marca("Honda").build()))
                    .isInstanceOf(PlacaDuplicadaException.class)
                    .hasMessage("Já existe um veículo cadastrado com a placa XYZ9876.");
            verify(repository, never()).saveAndFlush(any());
            assertThat(existente.getPlaca()).isEqualTo(PLACA_MERCOSUL);
            assertThat(existente.getMarca()).isEqualTo("Toyota");
        }

        @Test
        @DisplayName("rejeita ano inválido sem verificar placa nem gravar")
        void rejeitaAnoInvalido() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));

            // Act + Assert
            assertThatThrownBy(() -> service.atualizar(1L, request().ano(2028).build()))
                    .isInstanceOf(AnoInvalidoException.class);
            verify(repository, never()).existsByPlacaAndIdNot(anyString(), anyLong());
            verify(repository, never()).saveAndFlush(any());
            assertThat(existente.getAno()).isEqualTo(2024);
        }

        @Test
        @DisplayName("converte violação de unicidade durante a gravação em PlacaDuplicadaException")
        void converteViolacaoNaAtualizacao() {
            // Arrange
            DataIntegrityViolationException violacao = violacaoDaRestricaoDePlaca();
            when(repository.findById(1L)).thenReturn(Optional.of(veiculo(1L, PLACA_ANTIGA)));
            when(repository.existsByPlacaAndIdNot(PLACA_MERCOSUL, 1L)).thenReturn(false);
            when(repository.saveAndFlush(any(Veiculo.class))).thenThrow(violacao);

            // Act + Assert
            assertThatThrownBy(() -> service.atualizar(1L, request().build()))
                    .isInstanceOf(PlacaDuplicadaException.class)
                    .hasCause(violacao);
        }
    }

    @Nested
    @DisplayName("excluir")
    class Excluir {

        @Test
        @DisplayName("exclui o veículo existente")
        void excluiExistente() {
            // Arrange
            Veiculo existente = veiculo(1L, PLACA_MERCOSUL);
            when(repository.findById(1L)).thenReturn(Optional.of(existente));

            // Act
            service.excluir(1L);

            // Assert
            verify(repository).delete(existente);
        }

        @Test
        @DisplayName("lança VeiculoNaoEncontradoException para ID inexistente sem excluir")
        void excluiInexistente() {
            // Arrange
            when(repository.findById(99L)).thenReturn(Optional.empty());

            // Act + Assert
            assertThatThrownBy(() -> service.excluir(99L))
                    .isInstanceOf(VeiculoNaoEncontradoException.class);
            verify(repository, never()).delete(any(Veiculo.class));
        }
    }
}
