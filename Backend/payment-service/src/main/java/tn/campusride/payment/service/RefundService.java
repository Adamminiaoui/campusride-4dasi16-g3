package tn.campusride.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.campusride.payment.dto.RefundRequest;
import tn.campusride.payment.dto.RefundResponse;
import tn.campusride.payment.entity.Refund;
import tn.campusride.payment.exception.DuplicateRefundException;
import tn.campusride.payment.exception.RefundNotFoundException;
import tn.campusride.payment.repository.RefundRepository;

import java.util.List;

/**
 * Service métier pour les remboursements.
 *
 * Toute la logique applicative est ici ; le contrôleur ne fait que déléguer.
 * Injection par constructeur (sans Lombok) : obligatoire, testé, sans ambiguïté.
 *
 * Stratégie @Transactional :
 * - Les opérations de lecture portent {@code readOnly = true} : Hibernate n'ouvre
 *   pas de dirty-checking, ce qui améliore les performances.
 * - Les opérations d'écriture portent {@code @Transactional} sans readOnly.
 */
@Service
public class RefundService {

    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundRepository refundRepository;

    public RefundService(RefundRepository refundRepository) {
        this.refundRepository = refundRepository;
    }

    // =========================================================================
    // CRÉATION
    // =========================================================================

    /**
     * Crée un nouveau remboursement.
     *
     * Pourquoi double vérification (existsByPaymentId + catch DataIntegrityViolationException) ?
     * La vérification applicative ({@code existsByPaymentId}) écarte les doublons dans le cas
     * nominal. Cependant, en cas de requêtes simultanées (race condition), deux threads peuvent
     * passer la vérification en même temps avant que l'un d'eux ne committe. La contrainte UNIQUE
     * en base lève alors une {@link DataIntegrityViolationException}, attrapée ici et dans le
     * {@link tn.campusride.payment.exception.GlobalExceptionHandler} pour renvoyer un 409 propre.
     *
     * @param request corps validé de la requête
     * @return le remboursement créé sous forme de DTO
     * @throws DuplicateRefundException si un remboursement existe déjà pour ce paymentId
     */
    @Transactional
    public RefundResponse create(RefundRequest request) {
        log.info("Création d'un remboursement pour le paiement {}", request.paymentId());

        if (refundRepository.existsByPaymentId(request.paymentId())) {
            throw new DuplicateRefundException(request.paymentId());
        }

        Refund refund = new Refund(request.paymentId(), request.amount(), request.reason());

        try {
            Refund saved = refundRepository.save(refund);
            log.info("Remboursement créé avec l'identifiant {}", saved.getId());
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Race condition : deux requêtes simultanées ont passé la vérification.
            // La contrainte UNIQUE de la base protège l'intégrité des données.
            log.warn("Race condition détectée pour paymentId={} — contrainte UNIQUE activée",
                    request.paymentId());
            throw ex; // Re-propagé et géré par GlobalExceptionHandler (-> 409)
        }
    }

    // =========================================================================
    // LECTURE
    // =========================================================================

    /**
     * Retourne tous les remboursements.
     * À CONFIRMER AVEC L'ÉQUIPE : pagination non implémentée (format non défini).
     *
     * @return liste de tous les remboursements
     */
    @Transactional(readOnly = true)
    public List<RefundResponse> findAll() {
        log.info("Récupération de tous les remboursements");
        return refundRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Retourne un remboursement par son identifiant.
     *
     * @param id identifiant du remboursement
     * @return le remboursement sous forme de DTO
     * @throws RefundNotFoundException si aucun remboursement ne correspond à cet identifiant
     */
    @Transactional(readOnly = true)
    public RefundResponse findById(Long id) {
        log.info("Récupération du remboursement {}", id);
        Refund refund = refundRepository.findById(id)
                .orElseThrow(() -> new RefundNotFoundException(id));
        return toResponse(refund);
    }

    // =========================================================================
    // MISE À JOUR
    // =========================================================================

    /**
     * Met à jour uniquement {@code amount} et {@code reason} d'un remboursement existant.
     *
     * Pourquoi ignorer {@code paymentId} du corps ?
     * Le paymentId identifie le paiement remboursé : le changer reviendrait à changer
     * la nature même de l'opération, ce qui n'a pas de sens métier et pourrait violer
     * la contrainte UNIQUE. L'identifiant du paiement est immutable après création.
     *
     * @param id      identifiant du remboursement à modifier
     * @param request corps validé de la requête (seuls amount et reason sont lus)
     * @return le remboursement modifié sous forme de DTO
     * @throws RefundNotFoundException si aucun remboursement ne correspond à cet identifiant
     */
    @Transactional
    public RefundResponse update(Long id, RefundRequest request) {
        log.info("Mise à jour du remboursement {}", id);
        Refund refund = refundRepository.findById(id)
                .orElseThrow(() -> new RefundNotFoundException(id));

        refund.setAmount(request.amount());
        refund.setReason(request.reason());
        // paymentId intentionnellement ignoré — voir Javadoc ci-dessus.

        Refund saved = refundRepository.save(refund);
        log.info("Remboursement {} mis à jour", id);
        return toResponse(saved);
    }

    // =========================================================================
    // SUPPRESSION
    // =========================================================================

    /**
     * Supprime physiquement un remboursement.
     *
     * EXERCICE : ne pas exposer cet endpoint en production.
     * Un remboursement est un enregistrement financier : la suppression physique
     * détruit la traçabilité. En production, préférer une suppression logique
     * (ex. champ {@code cancelled = true}).
     *
     * @param id identifiant du remboursement à supprimer
     * @throws RefundNotFoundException si aucun remboursement ne correspond à cet identifiant
     */
    @Transactional
    public void delete(Long id) {
        log.info("Suppression du remboursement {}", id);
        if (!refundRepository.existsById(id)) {
            throw new RefundNotFoundException(id);
        }
        refundRepository.deleteById(id);
        log.info("Remboursement {} supprimé", id);
    }

    // =========================================================================
    // MAPPING (méthode centralisée entité -> DTO)
    // =========================================================================

    /**
     * Convertit une entité {@link Refund} en {@link RefundResponse}.
     * Méthode centralisée : un seul endroit à modifier si le DTO évolue.
     */
    private RefundResponse toResponse(Refund refund) {
        return new RefundResponse(
                refund.getId(),
                refund.getPaymentId(),
                refund.getAmount(),
                refund.getReason(),
                refund.getRefundedBy(),
                refund.getRefundedAt()
        );
    }
}
