package tn.userservice.service;

import org.springframework.stereotype.Service;
import tn.userservice.client.PaymentClient;
import tn.userservice.client.PaymentSummaryResponse;
import tn.userservice.dto.InternalUserResponse;
import tn.userservice.dto.PaymentProfileResponse;
import tn.userservice.exception.DownstreamUnavailableException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class PaymentProfileService {

    public static final int WATCH_MIN_PAYMENTS = 3;

    private final UserService userService;
    private final PaymentClient paymentClient;

    public PaymentProfileService(UserService userService, PaymentClient paymentClient) {
        this.userService = userService;
        this.paymentClient = paymentClient;
    }

    public PaymentProfileResponse getPaymentProfile(Long id) {
        InternalUserResponse user = userService.getInternalUser(id);   // 404 si inconnu

        PaymentSummaryResponse summary;
        try {
            summary = paymentClient.getSummary(id);
        } catch (DownstreamUnavailableException ex) {
            // réponse partielle : le profil reste affiché
            return new PaymentProfileResponse(user.id(), user.firstName(), user.lastName(),
                    user.status(), user.roles(), null, null, null, null, null, null, null,
                    List.of("payment"));
        }

        BigDecimal totalSpent = nz(summary.totalSpent());
        BigDecimal totalRefunded = nz(summary.totalRefunded());
        int paymentCount = summary.paymentCount() == null ? 0 : summary.paymentCount();
        int refundCount = summary.refundCount() == null ? 0 : summary.refundCount();

        BigDecimal netSpent = totalSpent.subtract(totalRefunded);
        BigDecimal refundRate = paymentCount == 0
                ? BigDecimal.ZERO.setScale(2)
                : BigDecimal.valueOf(refundCount)
                .divide(BigDecimal.valueOf(paymentCount), 2, RoundingMode.HALF_UP);

        return new PaymentProfileResponse(user.id(), user.firstName(), user.lastName(),
                user.status(), user.roles(), totalSpent, totalRefunded, netSpent,
                paymentCount, refundCount, refundRate,
                financialStatus(paymentCount, refundCount), List.of());
    }

    /** NO_ACTIVITY : aucun paiement ; WATCH : au moins 3 paiements dont la moitié (ou plus) remboursés ; sinon NORMAL. */
    public static String financialStatus(int paymentCount, int refundCount) {
        if (paymentCount == 0) {
            return "NO_ACTIVITY";
        }
        if (paymentCount >= WATCH_MIN_PAYMENTS && refundCount * 2 >= paymentCount) {
            return "WATCH";
        }
        return "NORMAL";
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}