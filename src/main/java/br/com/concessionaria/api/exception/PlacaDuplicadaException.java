package br.com.concessionaria.api.exception;

/**
 * Lançada quando a placa informada já pertence a outro veículo.
 */
public class PlacaDuplicadaException extends RuntimeException {

    public PlacaDuplicadaException(String placa) {
        super("Já existe um veículo cadastrado com a placa " + placa + ".");
    }

    public PlacaDuplicadaException(String placa, Throwable causa) {
        super("Já existe um veículo cadastrado com a placa " + placa + ".", causa);
    }
}
