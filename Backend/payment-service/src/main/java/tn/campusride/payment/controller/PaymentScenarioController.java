package tn.campusride.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.campusride.common.security.CurrentUser;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.service.PaymentScenarioService;
import tn.campusride.payment.service.PaymentService;

/** Scenarios publics de Payment. L'identite vient toujours du jeton. /api/admin/** est reserve au role ADMIN. */
@RestController
@Tag(name = "Payment scenarios")
public class PaymentScenarioController {
    public record RefundReason(@NotBlank @Size(max = 255) String reason) {}
    private final PaymentScenarioService scenarios;
    private final PaymentService payments;

    public PaymentScenarioController(PaymentScenarioService scenarios, PaymentService payments) {
        this.scenarios = scenarios;
        this.payments = payments;
    }

    @Operation(summary = "Mes paiements")
    @GetMapping("/api/payments/mine")
    public List<PaymentResponse> mine() { return payments.findByPayer(CurrentUser.id()); }

    @Operation(summary = "P-B1 : mes gains de conducteur (Ride + Booking)")
    @PreAuthorize("hasRole('DRIVER')")
    @GetMapping("/api/payments/driver/earnings")
    public PaymentScenarioService.Earnings earnings() { return scenarios.earnings(CurrentUser.id()); }

    @Operation(summary = "P-S2 : rembourser un paiement (verifie la reservation dans Booking)")
    @PostMapping("/api/admin/payments/{id}/refund")
    public InternalRefundResponse refund(@PathVariable("id") Long id, @Valid @RequestBody RefundReason body) {
        return scenarios.adminRefund(id, body.reason(), CurrentUser.id());
    }

    @Operation(summary = "P-B2 : rapport financier (User + Booking + Ride)")
    @GetMapping("/api/admin/payments/report")
    public PaymentScenarioService.Report report(
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return scenarios.report(from, to);
    }
}
