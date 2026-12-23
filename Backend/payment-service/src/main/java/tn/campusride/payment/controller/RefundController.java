package tn.campusride.payment.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.campusride.payment.dto.RefundRequest;
import tn.campusride.payment.dto.RefundResponse;
import tn.campusride.payment.service.RefundService;

import java.net.URI;
import java.util.List;

/**
 * Contrôleur REST pour les remboursements.
 *
 * TEMPORAIRE — EXERCICE : Ces endpoints sont créés dans le cadre de l'atelier CRUD.
 * Ils ne font PAS partie du contrat d'API validé par l'équipe. Ils ne sont PAS
 * sécurisés (pas de JWT, pas de X-Internal-Key). La logique de remboursement réelle
 * (vérification du paiement, appel au payment-service, notification) sera implémentée
 * dans une phase ultérieure. À REVOIR avant toute mise en production.
 *
 * Ce contrôleur ne contient aucune logique métier : il délègue tout au {@link RefundService}.
 * Injection par constructeur (sans Lombok).
 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequestMapping("/api/refunds")
@Tag(name = "Refunds", description = "Gestion des remboursements (CRUD)")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    // -------------------------------------------------------------------------
    // POST /api/refunds -> 201 Created + header Location
    // -------------------------------------------------------------------------

    /**
     * Crée un nouveau remboursement.
     *
     * @param request corps validé de la requête
     * @return 201 avec l'URI du remboursement créé dans le header Location
     */
    @Operation(summary = "Créer un remboursement", description = "Crée un nouveau remboursement pour un paiement donné.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Remboursement créé avec succès"),
            @ApiResponse(responseCode = "400", description = "Données de requête invalides"),
            @ApiResponse(responseCode = "409", description = "Un remboursement existe déjà pour ce paiement")
    })
    @PostMapping
    public ResponseEntity<RefundResponse> create(@Valid @RequestBody RefundRequest request) {
        RefundResponse created = refundService.create(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    // -------------------------------------------------------------------------
    // GET /api/refunds -> 200 OK
    // -------------------------------------------------------------------------

    /**
     * Retourne la liste de tous les remboursements.
     * À CONFIRMER AVEC L'ÉQUIPE : pagination non implémentée (format non défini).
     *
     * @return liste des remboursements
     */
    @Operation(summary = "Lister tous les remboursements", description = "Retourne la liste complète des remboursements enregistrés.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Liste des remboursements retournée")
    })
    @GetMapping
    public ResponseEntity<List<RefundResponse>> findAll() {
        return ResponseEntity.ok(refundService.findAll());
    }

    // -------------------------------------------------------------------------
    // GET /api/refunds/{id} -> 200 OK ou 404
    // -------------------------------------------------------------------------

    /**
     * Retourne un remboursement par son identifiant.
     *
     * @param id identifiant du remboursement
     * @return le remboursement, ou 404 s'il est introuvable
     */
    @Operation(summary = "Rechercher un remboursement par ID", description = "Retourne un remboursement existant selon son identifiant.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remboursement trouvé"),
            @ApiResponse(responseCode = "404", description = "Remboursement introuvable")
    })
    @GetMapping("/{id}")
    public ResponseEntity<RefundResponse> findById(@PathVariable Long id) {
        return ResponseEntity.ok(refundService.findById(id));
    }

    // -------------------------------------------------------------------------
    // PUT /api/refunds/{id} -> 200 OK ou 404
    // -------------------------------------------------------------------------

    /**
     * Met à jour un remboursement existant (amount et reason uniquement).
     *
     * @param id      identifiant du remboursement à modifier
     * @param request corps validé de la requête
     * @return le remboursement modifié
     */
    @Operation(summary = "Mettre à jour un remboursement", description = "Modifie le montant et le motif d'un remboursement existant.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Remboursement mis à jour"),
            @ApiResponse(responseCode = "400", description = "Données invalides"),
            @ApiResponse(responseCode = "404", description = "Remboursement introuvable")
    })
    @PutMapping("/{id}")
    public ResponseEntity<RefundResponse> update(@PathVariable Long id,
                                                  @Valid @RequestBody RefundRequest request) {
        return ResponseEntity.ok(refundService.update(id, request));
    }

    // -------------------------------------------------------------------------
    // DELETE /api/refunds/{id} -> 204 No Content ou 404
    // -------------------------------------------------------------------------

    /**
     * Supprime physiquement un remboursement.
     * EXERCICE : ne pas exposer en production (voir commentaire dans RefundService).
     *
     * @param id identifiant du remboursement à supprimer
     * @return 204 sans corps
     */
    @Operation(summary = "Supprimer un remboursement", description = "Supprime un remboursement par son identifiant.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Remboursement supprimé"),
            @ApiResponse(responseCode = "404", description = "Remboursement introuvable")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        refundService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
