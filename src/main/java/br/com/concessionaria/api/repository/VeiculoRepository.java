package br.com.concessionaria.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.concessionaria.api.model.Veiculo;

public interface VeiculoRepository extends JpaRepository<Veiculo, Long> {

    /** Indica se existe algum veículo cadastrado com a placa informada (cadastro). */
    boolean existsByPlaca(String placa);

    /** Indica se a placa pertence a outro veículo que não o de ID informado (atualização). */
    boolean existsByPlacaAndIdNot(String placa, Long id);
}
