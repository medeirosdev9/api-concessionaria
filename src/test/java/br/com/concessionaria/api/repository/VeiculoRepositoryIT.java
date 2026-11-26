package br.com.concessionaria.api.repository;

import static br.com.concessionaria.api.DadosDeTeste.PLACA_ANTIGA;
import static br.com.concessionaria.api.DadosDeTeste.PLACA_MERCOSUL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;

import br.com.concessionaria.api.model.StatusVeiculo;
import br.com.concessionaria.api.model.Veiculo;

/**
 * Teste de integração da camada de persistência com H2 em memória ({@link DataJpaTest}).
 * Cada teste executa em uma transação revertida ao final, garantindo o isolamento dos dados.
 */
@DataJpaTest
@DisplayName("VeiculoRepository (integração com H2)")
class VeiculoRepositoryIT {

    @Autowired
    private VeiculoRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    private static Veiculo novoVeiculo(String placa) {
        return new Veiculo("Volkswagen", "Gol 1.0", 2020, placa, "Branco", 45000,
                new BigDecimal("52900.90"), StatusVeiculo.DISPONIVEL);
    }

    /** Persiste, sincroniza com o banco e limpa o contexto para forçar a releitura do H2. */
    private Veiculo persistir(Veiculo veiculo) {
        Veiculo salvo = entityManager.persistFlushFind(veiculo);
        entityManager.clear();
        return salvo;
    }

    @Test
    @DisplayName("persiste o veículo gerando o ID automaticamente e preservando todos os campos")
    void persisteComIdGerado() {
        // Act
        Veiculo salvo = repository.saveAndFlush(novoVeiculo(PLACA_MERCOSUL));
        entityManager.clear();

        // Assert
        assertThat(salvo.getId()).isNotNull().isPositive();
        Veiculo lido = repository.findById(salvo.getId()).orElseThrow();
        assertThat(lido.getMarca()).isEqualTo("Volkswagen");
        assertThat(lido.getModelo()).isEqualTo("Gol 1.0");
        assertThat(lido.getAno()).isEqualTo(2020);
        assertThat(lido.getPlaca()).isEqualTo(PLACA_MERCOSUL);
        assertThat(lido.getCor()).isEqualTo("Branco");
        assertThat(lido.getQuilometragem()).isEqualTo(45000);
        assertThat(lido.getPreco()).isEqualByComparingTo("52900.90");
        assertThat(lido.getStatus()).isEqualTo(StatusVeiculo.DISPONIVEL);
    }

    @Test
    @DisplayName("gera IDs distintos e crescentes para veículos diferentes")
    void geraIdsDistintos() {
        Veiculo primeiro = persistir(novoVeiculo(PLACA_MERCOSUL));
        Veiculo segundo = persistir(novoVeiculo(PLACA_ANTIGA));

        assertThat(segundo.getId()).isGreaterThan(primeiro.getId());
    }

    @Test
    @DisplayName("armazena o preço com duas casas decimais")
    void armazenaPrecoComEscalaDois() {
        Veiculo salvo = persistir(novoVeiculo(PLACA_MERCOSUL));

        Veiculo lido = repository.findById(salvo.getId()).orElseThrow();
        assertThat(lido.getPreco()).isEqualTo(new BigDecimal("52900.90"));
        assertThat(lido.getPreco().scale()).isEqualTo(2);
    }

    @Test
    @DisplayName("persiste o status como texto (nome do enum)")
    void persisteStatusComoTexto() {
        // Arrange
        Veiculo veiculo = novoVeiculo(PLACA_MERCOSUL);
        veiculo.setStatus(StatusVeiculo.RESERVADO);
        Veiculo salvo = persistir(veiculo);

        // Act
        Object valorNaColuna = entityManager.getEntityManager()
                .createNativeQuery("select status from veiculo where id = ?1")
                .setParameter(1, salvo.getId())
                .getSingleResult();

        // Assert
        assertThat(valorNaColuna).isEqualTo("RESERVADO");
    }

    @Test
    @DisplayName("existsByPlaca indica se a placa está cadastrada")
    void existsByPlaca() {
        persistir(novoVeiculo(PLACA_MERCOSUL));

        assertThat(repository.existsByPlaca(PLACA_MERCOSUL)).isTrue();
        assertThat(repository.existsByPlaca(PLACA_ANTIGA)).isFalse();
    }

    @Test
    @DisplayName("existsByPlacaAndIdNot ignora o próprio veículo e detecta placa de outro")
    void existsByPlacaAndIdNot() {
        // Arrange
        Veiculo primeiro = persistir(novoVeiculo(PLACA_MERCOSUL));
        Veiculo segundo = persistir(novoVeiculo(PLACA_ANTIGA));

        // Act + Assert
        assertThat(repository.existsByPlacaAndIdNot(PLACA_MERCOSUL, primeiro.getId()))
                .as("a placa do próprio veículo não é duplicidade").isFalse();
        assertThat(repository.existsByPlacaAndIdNot(PLACA_MERCOSUL, segundo.getId()))
                .as("a placa pertence a outro veículo").isTrue();
        assertThat(repository.existsByPlacaAndIdNot("QWE4R56", primeiro.getId()))
                .as("placa livre").isFalse();
    }

    @Test
    @DisplayName("a restrição única do banco rejeita placa duplicada, identificada por uk_veiculo_placa")
    void restricaoUnicaDaPlaca() {
        // Arrange
        persistir(novoVeiculo(PLACA_MERCOSUL));

        // Act + Assert
        assertThatThrownBy(() -> repository.saveAndFlush(novoVeiculo(PLACA_MERCOSUL)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(erro -> assertThat(((DataIntegrityViolationException) erro).getMostSpecificCause()
                        .getMessage().toLowerCase(Locale.ROOT)).contains(Veiculo.UK_PLACA));
    }

    @Test
    @DisplayName("atualiza os dados de um registro existente")
    void atualizaRegistro() {
        // Arrange
        Veiculo salvo = persistir(novoVeiculo(PLACA_MERCOSUL));
        Veiculo paraAtualizar = repository.findById(salvo.getId()).orElseThrow();

        // Act
        paraAtualizar.setStatus(StatusVeiculo.VENDIDO);
        paraAtualizar.setQuilometragem(46000);
        repository.saveAndFlush(paraAtualizar);
        entityManager.clear();

        // Assert
        Veiculo lido = repository.findById(salvo.getId()).orElseThrow();
        assertThat(lido.getStatus()).isEqualTo(StatusVeiculo.VENDIDO);
        assertThat(lido.getQuilometragem()).isEqualTo(46000);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("exclui um registro existente")
    void excluiRegistro() {
        // Arrange
        Veiculo salvo = persistir(novoVeiculo(PLACA_MERCOSUL));

        // Act
        repository.delete(repository.findById(salvo.getId()).orElseThrow());
        repository.flush();

        // Assert
        assertThat(repository.findById(salvo.getId())).isEmpty();
        assertThat(repository.existsByPlaca(PLACA_MERCOSUL)).isFalse();
    }

    @Test
    @DisplayName("findAll com ordenação por ID retorna os veículos em ordem crescente")
    void listaOrdenadaPorId() {
        Veiculo primeiro = persistir(novoVeiculo(PLACA_MERCOSUL));
        Veiculo segundo = persistir(novoVeiculo(PLACA_ANTIGA));

        assertThat(repository.findAll(Sort.by(Sort.Direction.ASC, "id")))
                .extracting(Veiculo::getId)
                .containsExactly(primeiro.getId(), segundo.getId());
    }
}
