package br.com.concessionaria.api.service;

import java.time.Clock;
import java.time.Year;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.concessionaria.api.dto.VeiculoRequest;
import br.com.concessionaria.api.dto.VeiculoResponse;
import br.com.concessionaria.api.exception.AnoInvalidoException;
import br.com.concessionaria.api.exception.PlacaDuplicadaException;
import br.com.concessionaria.api.exception.VeiculoNaoEncontradoException;
import br.com.concessionaria.api.model.Veiculo;
import br.com.concessionaria.api.repository.VeiculoRepository;

/**
 * Regras de negócio do estoque de veículos.
 */
@Service
public class VeiculoService {

    private final VeiculoRepository veiculoRepository;
    private final Clock clock;

    public VeiculoService(VeiculoRepository veiculoRepository, Clock clock) {
        this.veiculoRepository = veiculoRepository;
        this.clock = clock;
    }

    @Transactional
    public VeiculoResponse cadastrar(VeiculoRequest request) {
        validarAno(request.ano());
        if (veiculoRepository.existsByPlaca(request.placa())) {
            throw new PlacaDuplicadaException(request.placa());
        }

        Veiculo veiculo = new Veiculo(
                request.marca(),
                request.modelo(),
                request.ano(),
                request.placa(),
                request.cor(),
                request.quilometragem(),
                request.preco(),
                request.status());

        return VeiculoResponse.de(salvar(veiculo));
    }

    @Transactional(readOnly = true)
    public List<VeiculoResponse> listar() {
        return veiculoRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(VeiculoResponse::de)
                .toList();
    }

    @Transactional(readOnly = true)
    public VeiculoResponse buscarPorId(Long id) {
        return VeiculoResponse.de(buscarEntidade(id));
    }

    @Transactional
    public VeiculoResponse atualizar(Long id, VeiculoRequest request) {
        Veiculo veiculo = buscarEntidade(id);
        validarAno(request.ano());
        if (veiculoRepository.existsByPlacaAndIdNot(request.placa(), id)) {
            throw new PlacaDuplicadaException(request.placa());
        }

        veiculo.setMarca(request.marca());
        veiculo.setModelo(request.modelo());
        veiculo.setAno(request.ano());
        veiculo.setPlaca(request.placa());
        veiculo.setCor(request.cor());
        veiculo.setQuilometragem(request.quilometragem());
        veiculo.setPreco(request.preco());
        veiculo.setStatus(request.status());

        return VeiculoResponse.de(salvar(veiculo));
    }

    @Transactional
    public void excluir(Long id) {
        Veiculo veiculo = buscarEntidade(id);
        veiculoRepository.delete(veiculo);
    }

    private Veiculo buscarEntidade(Long id) {
        return veiculoRepository.findById(id)
                .orElseThrow(() -> new VeiculoNaoEncontradoException(id));
    }

    /**
     * O limite inferior (1886) é validado de forma declarativa no DTO. O limite superior
     * depende da data atual e, por isso, é verificado aqui com o {@link Clock} injetado.
     */
    private void validarAno(Integer ano) {
        int anoMaximo = Year.now(clock).getValue() + 1;
        if (ano != null && ano > anoMaximo) {
            throw new AnoInvalidoException(ano, VeiculoRequest.ANO_MINIMO, anoMaximo);
        }
    }

    /**
     * Grava imediatamente (flush) para que uma violação da restrição de unicidade da placa,
     * causada por requisições concorrentes que passaram pela verificação prévia, seja
     * convertida em {@link PlacaDuplicadaException} ainda dentro do serviço.
     */
    private Veiculo salvar(Veiculo veiculo) {
        try {
            return veiculoRepository.saveAndFlush(veiculo);
        } catch (DataIntegrityViolationException e) {
            if (violouUnicidadeDaPlaca(e)) {
                throw new PlacaDuplicadaException(veiculo.getPlaca(), e);
            }
            throw e;
        }
    }

    private static boolean violouUnicidadeDaPlaca(DataIntegrityViolationException e) {
        String mensagem = e.getMostSpecificCause().getMessage();
        return mensagem != null && mensagem.toLowerCase(Locale.ROOT).contains(Veiculo.UK_PLACA);
    }
}
