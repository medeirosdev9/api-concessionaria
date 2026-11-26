package br.com.concessionaria.api.exception;

/**
 * Lançada quando o ano do veículo está fora do intervalo permitido
 * (de 1886 até o ano atual + 1, limite que depende da data corrente).
 */
public class AnoInvalidoException extends RuntimeException {

    public AnoInvalidoException(int ano, int anoMinimo, int anoMaximo) {
        super("O ano " + ano + " é inválido. O ano deve estar entre " + anoMinimo + " e " + anoMaximo + ".");
    }
}
