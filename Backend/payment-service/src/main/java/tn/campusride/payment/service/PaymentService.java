package tn.campusride.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import tn.campusride.common.events.EventPublisher;
import tn.campusride.payment.client.UserClient;
import tn.campusride.payment.client.UserClientResponse;
import tn.campusride.payment.dto.InternalPaymentRequest;
import tn.campusride.payment.dto.InternalRefundRequest;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentRequest;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.entity.Payment;
import tn.campusride.payment.entity.Refund;
import tn.campusride.payment.entity.Transaction;
import tn.campusride.payment.enums.PaymentStatus;
import tn.campusride.payment.enums.TransactionType;
import tn.campusride.payment.exception.BookingNotRefundableException;
import tn.campusride.payment.exception.DuplicatePaymentException;
import tn.campusride.payment.exception.PaymentDeclinedException;
import tn.campusride.payment.exception.PaymentNotFoundException;
import tn.campusride.payment.exception.UserDisabledException;
import tn.campusride.payment.mapper.PaymentMapper;
import tn.campusride.payment.repository.DriverEarningRepository;
import tn.campusride.payment.repository.PaymentRepository;
import tn.campusride.payment.repository.RefundRepository;
import tn.campusride.payment.repository.TransactionRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Service métier pour la gestion des paiements et le scénario synchrone P-S1.
 *
 * <p>Payment ne rappelle jamais Booking dans ces deux flux : c'est Booking qui appelle (règle D4), et au
 * moment du paiement la réservation est encore PENDING. Booking garantit donc le montant et le statut.</p>
 *
 * <p><strong>Flux P-S1 (paiement) :</strong></p>
 * <ol>
 *   <li>Vérification de l'utilisateur via user-service (existence, activation)</li>
 *   <li>Vérification anti-doublon (réservation déjà payée localement)</li>
 *   <li>Simulation de refus carte (numéro finissant par 0002)</li>
 *   <li>Création du Payment et de la Transaction</li>
 * </ol>
 *
 * <p><strong>Flux P-S1 (remboursement) :</strong></p>
 * <ol>
 *   <li>Création idempotente du Refund, mise à jour du Payment et Transaction</li>
 * </ol>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final List<PaymentStatus> PAID_STATUSES = List.of(
            PaymentStatus.COMPLETED,
            PaymentStatus.SUCCESS,
            PaymentStatus.REFUNDED
    );

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final TransactionRepository transactionRepository;
    private final PaymentMapper paymentMapper;
    private final UserClient userClient;
    private final DriverEarningRepository earnings;
    private final EventPublisher events;
    private final TransactionOperations transactions;

    public PaymentService(PaymentRepository paymentRepository,
                          RefundRepository refundRepository,
                          TransactionRepository transactionRepository,
                          PaymentMapper paymentMapper,
                          UserClient userClient,
                          DriverEarningRepository earnings,
                          EventPublisher events,
                          TransactionOperations transactions) {
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.transactionRepository = transactionRepository;
        this.paymentMapper = paymentMapper;
        this.userClient = userClient;
        this.earnings = earnings;
        this.events = events;
        this.transactions = transactions;
    }

    // =========================================================================
    // SCÉNARIO P-S1 : PAIEMENT SYNCHRONE, REMBOURSEMENT IDEMPOTENT, BOOKING
    // =========================================================================

    /**
     * Traite un paiement complet (scénario P-S1).
     *
     * <p>Ordre des vérifications :</p>
     * <ol>
     *   <li><strong>User</strong> — utilisateur existant et actif</li>
     *   <li><strong>Anti-doublon local</strong> — pas de paiement COMPLETED pour ce bookingId</li>
     *   <li><strong>Carte</strong> — simulation refus (0002)</li>
     *   <li><strong>Création</strong> — Payment COMPLETED + Transaction PAYMENT</li>
     * </ol>
     *
     * @param request corps de la requête interne validé par {@code @Valid}
     * @return réponse contenant le paiement créé
     */
    public PaymentResponse processPayment(InternalPaymentRequest request) {
        log.info("Traitement paiement P-S1 pour bookingId={}, userId={}, rideId={}",
                request.bookingId(), request.userId(), request.rideId());

        // ---- 1. Utilisateur, vérifié hors transaction (appel réseau) ----
        UserClientResponse user = userClient.getUserById(request.userId());
        if (user.isDisabled()) {
            throw new UserDisabledException(request.userId());
        }

        // ---- 2. Anti-doublon local (vérification dans notre propre base) ----
        if (paymentRepository.existsByBookingIdAndStatusIn(request.bookingId(), PAID_STATUSES)) {
            throw new DuplicatePaymentException(request.bookingId());
        }

        // ---- 3. Simulation de refus carte ----
        String trimmedCard = request.cardNumber().trim();
        if (trimmedCard.endsWith("0002")) {
            throw new PaymentDeclinedException();
        }

        // ---- 4. Création du paiement ----
        String cardLast4 = trimmedCard.length() >= 4
                ? trimmedCard.substring(trimmedCard.length() - 4)
                : trimmedCard;

        return transactions.execute(status -> store(request, cardLast4));
    }

    private PaymentResponse store(InternalPaymentRequest request, String cardLast4) {
        LocalDateTime now = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setBookingId(request.bookingId());
        payment.setPayerId(request.userId());
        payment.setRideId(request.rideId());
        payment.setAmount(request.amount());
        payment.setCardLast4(cardLast4);
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setPaymentDate(now);

        Payment savedPayment = paymentRepository.save(payment);

        Transaction transaction = new Transaction();
        transaction.setPaymentId(savedPayment.getId());
        transaction.setType(TransactionType.PAYMENT);
        transaction.setAmount(savedPayment.getAmount());
        transaction.setSuccess(Boolean.TRUE);
        transaction.setMessage("Paiement complété pour la réservation " + request.bookingId());
        transaction.setTransactionDate(now);
        transactionRepository.save(transaction);

        publish("PaymentCompleted", "payment.completed.v1", savedPayment);

        log.info("Paiement P-S1 créé : paymentId={}, bookingId={}", savedPayment.getId(), request.bookingId());
        return paymentMapper.toResponse(savedPayment);
    }

    /**
     * Rembourse une réservation de manière idempotente (scénario P-S1).
     *
     * <p><strong>Garantie d'idempotence :</strong> la première vérification est
     * l'existence d'un {@link Refund} en base pour ce paiement. Si un Refund existe
     * déjà, la méthode retourne immédiatement {@code alreadyRefunded = true} sans
     * aucune écriture (ni Refund, ni Transaction, ni modification du Payment).</p>
     *
     * <p><strong>Ordre des vérifications :</strong></p>
     * <ol>
     *   <li>Existence du paiement en base</li>
     *   <li><strong>Existence d'un Refund en base</strong> → retour immédiat si trouvé</li>
     *   <li>Création du Refund, mise à jour du Payment, création de la Transaction</li>
     * </ol>
     *
     * @param request corps de la requête interne validé par {@code @Valid}
     * @return réponse avec {@code alreadyRefunded = false} (premier appel)
     *         ou {@code alreadyRefunded = true} (appels suivants, sans écriture)
     * @throws BookingNotRefundableException si le paiement n'a jamais été encaissé
     * @throws PaymentNotFoundException      si aucun paiement n'existe pour ce bookingId
     */
    @Transactional
    public InternalRefundResponse refundByBooking(InternalRefundRequest request) {
        return refund(request.bookingId(), request.reason(), "booking-service");
    }

    /** @param refundedBy service ou administrateur à l'origine du remboursement (trace) */
    @Transactional
    public InternalRefundResponse refund(Long bookingId, String reason, String refundedBy) {
        log.info("Demande de remboursement pour bookingId={} par {}", bookingId, refundedBy);

        // ---- 1. Récupération du paiement ----
        Payment payment = paymentRepository.findTopByBookingIdOrderByIdDesc(bookingId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Aucun paiement trouvé pour la réservation " + bookingId));

        // ---- 2. Vérification d'idempotence : un Refund existe-t-il déjà ? ----
        //
        // IMPORTANT : cette vérification porte sur la TABLE refunds, pas sur
        // payment.status. C'est la source de vérité pour l'idempotence.
        //
        // Si un Refund est trouvé → retour immédiat SANS AUCUNE ÉCRITURE,
        // qu'il s'agisse du 2e, 3e ou Nième appel identique.
        Optional<Refund> existingRefund = refundRepository.findByPaymentId(payment.getId());
        if (existingRefund.isPresent()) {
            Refund found = existingRefund.get();
            log.info("Remboursement idempotent détecté : refundId={}, paymentId={} — aucune écriture effectuée",
                    found.getId(), payment.getId());
            return new InternalRefundResponse(
                    found.getId(),
                    payment.getId(),
                    payment.getBookingId(),
                    found.getAmount(),
                    found.getReason(),
                    PaymentStatus.REFUNDED.name(),
                    true,
                    found.getRefundedAt()
            );
        }

        if (payment.getStatus() != PaymentStatus.COMPLETED && payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new BookingNotRefundableException(bookingId); // jamais encaissé
        }

        // ---- 3. Premier appel : création du Refund, mise à jour du Payment, Transaction ----
        Refund refund = new Refund(payment.getId(), payment.getAmount(), reason);
        refund.setRefundedBy(refundedBy);
        Refund savedRefund = refundRepository.save(refund);

        payment.setStatus(PaymentStatus.REFUNDED);
        paymentRepository.save(payment);

        Transaction transaction = new Transaction();
        transaction.setPaymentId(payment.getId());
        transaction.setType(TransactionType.REFUND);
        transaction.setAmount(payment.getAmount());
        transaction.setSuccess(Boolean.TRUE);
        transaction.setMessage(reason != null && !reason.isBlank()
                ? reason
                : "Remboursement effectué pour la réservation " + bookingId);
        transaction.setTransactionDate(LocalDateTime.now());
        transactionRepository.save(transaction);

        // Trajet déjà terminé : le gain du conducteur ne compte plus.
        earnings.findByBookingId(bookingId).ifPresent(e -> e.setRefunded(true));
        publish("PaymentRefunded", "payment.refunded.v1", payment);

        log.info("Remboursement P-S1 effectué : refundId={}, paymentId={}", savedRefund.getId(), payment.getId());
        return new InternalRefundResponse(
                savedRefund.getId(),
                payment.getId(),
                payment.getBookingId(),
                savedRefund.getAmount(),
                savedRefund.getReason(),
                PaymentStatus.REFUNDED.name(),
                false,
                savedRefund.getRefundedAt()
        );
    }

    /**
     * Retourne le paiement associé à une réservation (404 si absent).
     */
    @Transactional(readOnly = true)
    public PaymentResponse findSingleByBookingId(Long bookingId) {
        Payment payment = paymentRepository.findTopByBookingIdOrderByIdDesc(bookingId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Aucun paiement trouvé pour la réservation " + bookingId));
        return paymentMapper.toResponse(payment);
    }

    // =========================================================================
    // CRUD EXISTANT & SUMMARY
    // =========================================================================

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

    /**
     * Calcule le résumé financier d'un utilisateur pour l'appel synchrone interne.
     * Retourne des zéros si aucun paiement ou remboursement n'existe (jamais null, jamais 404).
     */
    @Transactional(readOnly = true)
    public PaymentSummaryResponse getPaymentSummary(Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Le paramètre 'userId' est obligatoire.");
        }

        BigDecimal totalSpent = paymentRepository.sumCompletedAmountByPayerId(userId);
        long paymentCount = paymentRepository.countCompletedByPayerId(userId);
        BigDecimal totalRefunded = refundRepository.sumRefundedAmountByUserId(userId);
        long refundCount = refundRepository.countRefundsByUserId(userId);

        return new PaymentSummaryResponse(
                userId,
                totalSpent != null ? totalSpent : BigDecimal.ZERO,
                totalRefunded != null ? totalRefunded : BigDecimal.ZERO,
                Math.toIntExact(paymentCount),
                Math.toIntExact(refundCount)
        );
    }

    @Transactional(readOnly = true)
    public PaymentSummaryResponse summary(Long userId) {
        return getPaymentSummary(userId);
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

    /** P-A3 : écrit dans l'outbox, dans la même transaction que le paiement. Jamais de donnée de carte. */
    private void publish(String type, String key, Payment payment) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("paymentId", payment.getId());
        data.put("bookingId", payment.getBookingId());
        data.put("payerId", payment.getPayerId());
        data.put("rideId", payment.getRideId());
        data.put("amount", payment.getAmount());
        data.put("status", payment.getStatus().name());
        events.publish(type, key, data);
    }
}
