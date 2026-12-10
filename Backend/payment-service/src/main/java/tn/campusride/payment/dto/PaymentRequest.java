package tn.campusride.payment.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tn.campusride.payment.enums.PaymentStatus;

import java.math.BigDecimal;

/**
 * DTO de création / mise à jour d'un paiement.
 * {@code status} est optionnel à la création (par défaut {@link PaymentStatus#PENDING}).
 */
public record PaymentRequest(

        @NotNull(message = "Le champ bookingId est obligatoire")
        @Positive(message = "Le champ bookingId doit être un entier positif")
        Long bookingId,

        @NotNull(message = "Le champ payerId est obligatoire")
        @Positive(message = "Le champ payerId doit être un entier positif")
        Long payerId,

        @NotNull(message = "Le champ amount est obligatoire")
        @Positive(message = "Le montant doit être strictement positif")
        @Digits(integer = 8, fraction = 2,
                message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @Size(min = 4, max = 4, message = "cardLast4 doit contenir exactement 4 caractères")
        String cardLast4,

        PaymentStatus status
) {
}
