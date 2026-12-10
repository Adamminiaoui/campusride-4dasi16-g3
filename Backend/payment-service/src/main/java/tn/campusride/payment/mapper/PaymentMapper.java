package tn.campusride.payment.mapper;

import org.springframework.stereotype.Component;
import tn.campusride.payment.dto.PaymentRequest;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;

import java.time.LocalDateTime;

/**
 * Mapper entre l'entité {@link Payment} et ses DTOs {@link PaymentRequest} / {@link PaymentResponse}.
 */
@Component
public class PaymentMapper {

    /**
     * Convertit un {@link PaymentRequest} en entité {@link Payment} prête à être persistée.
     */
    public Payment toEntity(PaymentRequest request) {
        Payment payment = new Payment();
        payment.setBookingId(request.bookingId());
        payment.setPayerId(request.payerId());
        payment.setAmount(request.amount());
        payment.setCardLast4(request.cardLast4());
        payment.setStatus(request.status() != null ? request.status() : PaymentStatus.PENDING);
        payment.setPaymentDate(LocalDateTime.now());
        return payment;
    }

    /**
     * Convertit une entité {@link Payment} en {@link PaymentResponse}.
     */
    public PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getBookingId(),
                payment.getPayerId(),
                payment.getAmount(),
                payment.getCardLast4(),
                payment.getStatus(),
                payment.getPaymentDate()
        );
    }
}
