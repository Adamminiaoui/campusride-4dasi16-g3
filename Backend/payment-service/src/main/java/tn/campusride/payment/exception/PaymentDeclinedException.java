package tn.campusride.payment.exception;

/**
 * Exception levée lorsque le paiement est refusé par le simulateur (402 Payment Required).
 */
public class PaymentDeclinedException extends RuntimeException {

    public PaymentDeclinedException() {
        super("Paiement refusé par l'émetteur de carte.");
    }
}
