package tn.campusride.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.payment.dto.PaymentRequest;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.mapper.PaymentMapper;
import tn.campusride.payment.repository.PaymentRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Service métier pour la gestion des paiements.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentMapper paymentMapper;

    public PaymentService(PaymentRepository paymentRepository, PaymentMapper paymentMapper) {
        this.paymentRepository = paymentRepository;
        this.paymentMapper = paymentMapper;
    }

    @Transactional
    public PaymentResponse create(PaymentRequest request) {
        log.info("Création d'un paiement pour bookingId={} et payerId={}",
                request.bookingId(), request.payerId());
        Payment saved = paymentRepository.save(paymentMapper.toEntity(request));
        return paymentMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findAll() {
        return mapList(paymentRepository.findAll());
    }

    @Transactional(readOnly = true)
    public PaymentResponse findById(Long id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));
        return paymentMapper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findByBookingId(Long bookingId) {
        return mapList(paymentRepository.findByBookingId(bookingId));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findByPayer(Long payerId) {
        return mapList(paymentRepository.findByPayerId(payerId));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findByStatus(PaymentStatus status) {
        return mapList(paymentRepository.findByStatus(status));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> findBetweenDates(LocalDateTime start, LocalDateTime end) {
        return mapList(paymentRepository.findByPaymentDateBetween(start, end));
    }

    @Transactional(readOnly = true)
    public PaymentSummaryResponse summary(Long userId) {
        List<Payment> payments = paymentRepository.findByPayerId(userId);

        BigDecimal totalPaid = sumByStatus(payments, PaymentStatus.SUCCESS);
        BigDecimal totalRefunded = sumByStatus(payments, PaymentStatus.REFUNDED);
        long paymentCount = countByStatus(payments, PaymentStatus.SUCCESS);
        long refundCount = countByStatus(payments, PaymentStatus.REFUNDED);

        return new PaymentSummaryResponse(totalPaid, totalRefunded, paymentCount, refundCount);
    }

    @Transactional
    public PaymentResponse update(Long id, PaymentRequest request) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new PaymentNotFoundException(id));

        payment.setAmount(request.amount());
        payment.setCardLast4(request.cardLast4());
        if (request.status() != null) {
            payment.setStatus(request.status());
        }

        return paymentMapper.toResponse(paymentRepository.save(payment));
    }

    @Transactional
    public void delete(Long id) {
        if (!paymentRepository.existsById(id)) {
            throw new PaymentNotFoundException(id);
        }
        paymentRepository.deleteById(id);
    }

    private List<PaymentResponse> mapList(List<Payment> payments) {
        return payments.stream()
                .map(paymentMapper::toResponse)
                .toList();
    }

    private BigDecimal sumByStatus(List<Payment> payments, PaymentStatus status) {
        return payments.stream()
                .filter(p -> p.getStatus() == status)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private long countByStatus(List<Payment> payments, PaymentStatus status) {
        return payments.stream()
                .filter(p -> p.getStatus() == status)
                .count();
    }
}
