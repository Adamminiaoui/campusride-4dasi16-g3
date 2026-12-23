package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.campusride.payment.entity.Refund;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Repository Spring Data JPA pour l'entité {@link Refund}.
 *
 * Fournit automatiquement les opérations CRUD de base (save, findById,
 * findAll, deleteById...) ainsi que la méthode de vérification de doublon.
 */
public interface RefundRepository extends JpaRepository<Refund, Long> {

    /**
     * Vérifie si un remboursement existe déjà pour le paymentId donné.
     * Utilisé par le service pour refuser un doublon avant la persistance.
     * Note : cette vérification seule ne suffit pas contre les requêtes simultanées
     * (race condition) — la contrainte UNIQUE en base constitue le filet de sécurité final.
     *
     * @param paymentId identifiant du paiement
     * @return true si un remboursement existe déjà pour ce paymentId
     */
    boolean existsByPaymentId(Long paymentId);

    Optional<Refund> findByPaymentId(Long paymentId);

    /**
     * Calcule le montant total remboursé pour les paiements d'un utilisateur.
     * Retourne 0 si aucun remboursement n'existe.
     */
    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM Refund r " +
           "WHERE r.paymentId IN (SELECT p.id FROM Payment p WHERE p.payerId = :userId)")
    BigDecimal sumRefundedAmountByUserId(@Param("userId") Long userId);

    /**
     * Compte le nombre de remboursements liés aux paiements d'un utilisateur.
     */
    @Query("SELECT COUNT(r) FROM Refund r " +
           "WHERE r.paymentId IN (SELECT p.id FROM Payment p WHERE p.payerId = :userId)")
    long countRefundsByUserId(@Param("userId") Long userId);
}
