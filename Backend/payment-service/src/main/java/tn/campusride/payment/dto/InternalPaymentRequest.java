package tn.campusride.payment.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

/**
 * DTO d'entrée pour le traitement synchrone d'un paiement (P-S1).
 */
@Schema(description = "Requête de création d'un paiement interne (P-S1)")
public record InternalPaymentRequest(

        @Schema(description = "Identifiant de la réservation", example = "101")
        @NotNull(message = "Le champ bookingId est obligatoire")
        @Positive(message = "Le champ bookingId doit être un entier positif")
        Long bookingId,

        @Schema(description = "Identifiant de l'utilisateur payeur", example = "2")
        @NotNull(message = "Le champ userId est obligatoire")
        @Positive(message = "Le champ userId doit être un entier positif")
        Long userId,

        @Schema(description = "Identifiant du trajet associé", example = "55")
        @NotNull(message = "Le champ rideId est obligatoire")
        @Positive(message = "Le champ rideId doit être un entier positif")
        Long rideId,

        @Schema(description = "Montant du paiement (positif)", example = "15.00")
        @NotNull(message = "Le champ amount est obligatoire")
        @Positive(message = "Le montant doit être strictement positif")
        @Digits(integer = 8, fraction = 2,
                message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @Schema(description = "Numéro de carte simulé (finissant par 0002 => refus 402)", example = "4242424242424242")
        @NotBlank(message = "Le champ cardNumber est obligatoire")
        String cardNumber
) {
}
