package tn.campusride.payment.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tn.campusride.payment.enums.TransactionType;

import java.math.BigDecimal;

/**
 * DTO de création / mise à jour d'une transaction.
 */
public record TransactionRequest(

        @NotNull(message = "Le champ paymentId est obligatoire")
        @Positive(message = "Le champ paymentId doit être un entier positif")
        Long paymentId,

        @NotNull(message = "Le champ type est obligatoire")
        TransactionType type,

        @NotNull(message = "Le champ amount est obligatoire")
        @Positive(message = "Le montant doit être strictement positif")
        @Digits(integer = 8, fraction = 2,
                message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        @NotNull(message = "Le champ success est obligatoire")
        Boolean success,

        @Size(max = 255, message = "Le message ne peut pas dépasser 255 caractères")
        String message
) {
}
