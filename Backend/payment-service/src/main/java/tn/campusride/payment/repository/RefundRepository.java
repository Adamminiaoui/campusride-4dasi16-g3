package tn.campusride.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.campusride.payment.entity.Refund;

/**
 * Repository Spring Data JPA pour l'entité {@link Refund}.
 *
 * Fournit automatiquement les opérations CRUD de base (save, findById,
 * findAll, deleteById...) ainsi que la méthode de vérification de doublon.
 * Aucune requête personnalisée n'est ajoutée au-delà du strict nécessaire.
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
}
