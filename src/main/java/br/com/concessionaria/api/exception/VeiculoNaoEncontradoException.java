package br.com.concessionaria.api.exception;

/**
 * Lançada quando não existe veículo com o ID informado.
 */
public class VeiculoNaoEncontradoException extends RuntimeException {

    public VeiculoNaoEncontradoException(Long id) {
        super("Veículo com ID " + id + " não encontrado.");
    }
}
