package tn.campusride.payment.exception;

/**
 * Exception levée quand on tente de créer un remboursement pour un paiement
 * qui en possède déjà un (contrainte UNIQUE sur paymentId).
 * Mappée en HTTP 409 par le {@link GlobalExceptionHandler}.
 */
public class DuplicateRefundException extends RuntimeException {

    public DuplicateRefundException(Long paymentId) {
        super("Un remboursement existe déjà pour le paiement " + paymentId);
    }
}
