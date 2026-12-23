package tn.campusride.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.campusride.payment.dto.InternalPaymentRequest;
import tn.campusride.payment.dto.InternalRefundRequest;
import tn.campusride.payment.dto.InternalRefundResponse;
import tn.campusride.payment.dto.PaymentResponse;
import tn.campusride.payment.dto.PaymentSummaryResponse;
import tn.campusride.payment.service.PaymentService;

import java.net.URI;

/**
 * Contrôleur interne exposé pour la communication synchrone REST
 * inter-microservices (P-S1 : booking-service, user-service).
 *
 * Aucune logique métier ici : délégation complète à {@link PaymentService}.
 */
@RestController
@RequestMapping("/internal/payments")
@Tag(name = "Internal Payments (P-S1)", description = "Endpoints internes synchrones pour le paiement, le remboursement et le résumé financier")
public class InternalPaymentController {

    private final PaymentService paymentService;

    public InternalPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Operation(summary = "Traiter un paiement synchrone (P-S1)",
            description = "Vérifie l'utilisateur via user-service, simule la carte (0002 => 402), crée le Payment COMPLETED et la Transaction PAYMENT.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Paiement créé"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "402", description = "Paiement refusé"),
            @ApiResponse(responseCode = "403", description = "Utilisateur désactivé"),
            @ApiResponse(responseCode = "404", description = "Utilisateur introuvable"),
            @ApiResponse(responseCode = "409", description = "Réservation déjà payée")
    })
    @PostMapping
    public ResponseEntity<PaymentResponse> processPayment(@Valid @RequestBody InternalPaymentRequest request) {
        PaymentResponse created = paymentService.processPayment(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/booking/{bookingId}")
                .buildAndExpand(created.bookingId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Rembourser une réservation de manière idempotente",
            description = "Crée le Refund, passe Payment à REFUNDED et enregistre une Transaction REFUND. Si déjà remboursé, retourne alreadyRefunded=true.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remboursement effectué ou déjà effectué"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Paiement introuvable pour cette réservation")
    })
    @PostMapping("/refund")
    public ResponseEntity<InternalRefundResponse> refundByBooking(@Valid @RequestBody InternalRefundRequest request) {
        return ResponseEntity.ok(paymentService.refundByBooking(request));
    }

    @Operation(summary = "Résumé financier d'un utilisateur",
            description = "Retourne totalSpent, totalRefunded, paymentCount et refundCount. Retourne 0 si aucun paiement (jamais 404).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Résumé financier retourné"),
            @ApiResponse(responseCode = "400", description = "Paramètre userId absent ou invalide")
    })
    @GetMapping("/summary")
    public ResponseEntity<PaymentSummaryResponse> getPaymentSummary(@RequestParam Long userId) {
        return ResponseEntity.ok(paymentService.getPaymentSummary(userId));
    }

    @Operation(summary = "Consulter le paiement d'une réservation",
            description = "Retourne le paiement associé au bookingId donné, ou 404 s'il n'existe pas.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Paiement trouvé"),
            @ApiResponse(responseCode = "404", description = "Aucun paiement trouvé pour cette réservation")
    })
    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<PaymentResponse> getByBookingId(@PathVariable Long bookingId) {
        return ResponseEntity.ok(paymentService.findSingleByBookingId(bookingId));
    }
}
