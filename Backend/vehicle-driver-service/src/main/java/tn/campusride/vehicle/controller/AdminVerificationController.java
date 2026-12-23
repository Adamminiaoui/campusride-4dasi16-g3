package tn.campusride.vehicle.controller;

import tn.campusride.vehicle.entity.VehicleStatus;
import tn.campusride.vehicle.service.DriverFileService;
import tn.campusride.vehicle.service.DriverFileService.VerificationFile;
import tn.campusride.vehicle.service.DriverFileService.VerificationSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tn.campusride.vehicle.dto.VerificationDecisionRequest;
import tn.campusride.vehicle.dto.VerificationDecisionResponse;
import tn.campusride.vehicle.service.VerificationDecisionService;

@RestController
@RequestMapping("/api/admin/verifications")
@Tag(name = "admin-verification-controller", description = "Validation des demandes de vérification de véhicule")
public class AdminVerificationController {
    private final VerificationDecisionService decisionService;
    private final DriverFileService files;

    public AdminVerificationController(VerificationDecisionService decisionService, DriverFileService files) {
        this.files = files;
        this.decisionService = decisionService;
    }

    @PutMapping("/{id}")
    @Operation(summary = "Valider ou refuser une demande de vérification",
            description = "VERIFIED attribue le rôle DRIVER via le User Service. REJECTED n'attribue aucun rôle.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Demande mise à jour"),
            @ApiResponse(responseCode = "400", description = "Statut invalide", content = @Content),
            @ApiResponse(responseCode = "404", description = "Demande ou utilisateur introuvable", content = @Content),
            @ApiResponse(responseCode = "503", description = "User Service indisponible", content = @Content)
    })
    public VerificationDecisionResponse decide(@PathVariable("id") Long id,
                                               @Valid @RequestBody VerificationDecisionRequest body) {
        return decisionService.decide(id, body.status(), body.adminComment());
    }

    @GetMapping
    @Operation(summary = "Demandes de vérification, éventuellement filtrées par statut")
    public java.util.List<VerificationSummary> list(@RequestParam(name = "status", required = false) VehicleStatus status) {
        return files.list(status);
    }

    @GetMapping("/{id}/file")
    @Operation(summary = "Dossier de vérification (V-B1)", description = "Véhicule et documents, identité (User), réputation (Review).")
    public VerificationFile file(@PathVariable("id") Long id) { return files.file(id); }
}
