package tn.campusride.payment.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Entité JPA représentant un remboursement dans la table {@code refunds}.
 *
 * Règles métier encodées ici :
 * - paymentId est l'identifiant du paiement remboursé (NOT NULL, UNIQUE).
 *   Pas de @ManyToOne car l'entité Payment n'existe pas encore.
 *   À CONFIRMER AVEC L'ÉQUIPE : ajouter la clé étrangère JPA quand Payment sera disponible.
 * - refundedBy est nullable : il sera rempli depuis le JWT dans une phase ultérieure.
 * - refundedAt est renseigné par le serveur à la création, jamais par le client.
 *
 * Pas de Lombok : chaque ligne est intentionnelle et lisible.
 */
@Entity
@Table(name = "refunds")
public class Refund {

    // -------------------------------------------------------------------------
    // Clé primaire générée par la base (IDENTITY = AUTO_INCREMENT en MySQL/MariaDB)
    // -------------------------------------------------------------------------
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // -------------------------------------------------------------------------
    // Lien avec le paiement remboursé.
    // NOT NULL + UNIQUE : un paiement ne peut être remboursé qu'une seule fois.
    // À CONFIRMER AVEC L'ÉQUIPE : precision de la contrainte métier.
    // -------------------------------------------------------------------------
    @Column(name = "payment_id", nullable = false, unique = true)
    private Long paymentId;

    // -------------------------------------------------------------------------
    // Montant du remboursement.
    // À CONFIRMER AVEC L'ÉQUIPE : précision (10,2) et échelle choisies par défaut.
    // -------------------------------------------------------------------------
    @Column(name = "amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    // -------------------------------------------------------------------------
    // Motif du remboursement (optionnel, 255 caractères max).
    // -------------------------------------------------------------------------
    @Column(name = "reason", length = 255)
    private String reason;

    // -------------------------------------------------------------------------
    // Identifiant de l'agent qui a effectué le remboursement.
    // Nullable : sera rempli depuis le JWT dans une phase ultérieure.
    // JAMAIS accepté dans le corps des requêtes client.
    // -------------------------------------------------------------------------
    @Column(name = "refunded_by")
    private String refundedBy;

    // -------------------------------------------------------------------------
    // Horodatage de création du remboursement.
    // Renseigné par le constructeur métier, jamais par le client.
    // -------------------------------------------------------------------------
    @Column(name = "refunded_at", nullable = false)
    private LocalDateTime refundedAt;

    // -------------------------------------------------------------------------
    // Constructeur protégé requis par JPA (ne pas utiliser directement).
    // -------------------------------------------------------------------------
    protected Refund() {
    }

    // -------------------------------------------------------------------------
    // Constructeur métier : seuls les champs fournis par le client sont acceptés.
    // refundedAt est renseigné par le serveur. refundedBy reste null pour l'instant.
    // -------------------------------------------------------------------------
    public Refund(Long paymentId, BigDecimal amount, String reason) {
        this.paymentId  = paymentId;
        this.amount     = amount;
        this.reason     = reason;
        this.refundedAt = LocalDateTime.now();
        // refundedBy = null : sera rempli depuis le JWT dans une phase ultérieure.
    }

    // -------------------------------------------------------------------------
    // Getters (tous les champs)
    // -------------------------------------------------------------------------
    public Long getId() {
        return id;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReason() {
        return reason;
    }

    public String getRefundedBy() {
        return refundedBy;
    }

    public LocalDateTime getRefundedAt() {
        return refundedAt;
    }

    // -------------------------------------------------------------------------
    // Setters UNIQUEMENT pour amount et reason :
    // paymentId, refundedBy et refundedAt ne changent pas via l'API.
    // -------------------------------------------------------------------------
    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public void setRefundedBy(String refundedBy) {
        this.refundedBy = refundedBy;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    // -------------------------------------------------------------------------
    // equals / hashCode basés sur l'id (convention JPA recommandée).
    // Si id est null (entité non encore persistée), deux instances distinctes
    // ne sont jamais égales, ce qui est le comportement correct avant la persistance.
    // -------------------------------------------------------------------------
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Refund)) return false;
        Refund refund = (Refund) o;
        return id != null && Objects.equals(id, refund.id);
    }

    @Override
    public int hashCode() {
        // Constante fixe recommandée pour les entités JPA dont l'id peut être null.
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "Refund{id=" + id + ", paymentId=" + paymentId + ", refundedAt=" + refundedAt + "}";
    }
}
