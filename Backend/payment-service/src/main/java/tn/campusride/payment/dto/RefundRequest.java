package tn.campusride.payment.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * DTO de création / modification d'un remboursement.
 *
 * Implémenté en {@code record} (Java 16+) : immuable, sans boilerplate.
 *
 * Champs absents intentionnellement :
 * - {@code refundedBy} : jamais fourni par le client, sera extrait du JWT plus tard.
 * - {@code refundedAt} : renseigné par le serveur à la création, jamais par le client.
 *
 * Pourquoi ne pas exposer l'entité directement ?
 * L'entité Refund est un objet de persistance géré par JPA : elle contient des
 * métadonnées internes (id, refundedAt, refundedBy) que le client ne doit ni lire
 * telles quelles ni modifier. Le DTO définit un contrat d'API stable, indépendant
 * du schéma de base, et empêche la sur-exposition de données sensibles ou internes.
 */
public record RefundRequest(

        /**
         * Identifiant du paiement à rembourser. Obligatoire, doit être positif.
         * À CONFIRMER AVEC L'ÉQUIPE : faut-il vérifier l'existence du paiement ?
         */
        @NotNull(message = "Le champ paymentId est obligatoire")
        @Positive(message = "Le champ paymentId doit être un entier positif")
        Long paymentId,

        /**
         * Montant du remboursement. Obligatoire, positif, max 8 chiffres entiers et 2 décimales.
         * À CONFIRMER AVEC L'ÉQUIPE : précision (10,2) choisie par défaut.
         */
        @NotNull(message = "Le champ amount est obligatoire")
        @Positive(message = "Le montant doit être strictement positif")
        @Digits(integer = 8, fraction = 2,
                message = "Le montant doit avoir au plus 8 chiffres entiers et 2 décimales")
        BigDecimal amount,

        /**
         * Motif du remboursement (optionnel, 255 caractères max).
         */
        @Size(max = 255, message = "Le motif ne peut pas dépasser 255 caractères")
        String reason
) {
}
