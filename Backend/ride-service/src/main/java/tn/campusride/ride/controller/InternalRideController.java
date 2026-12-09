package tn.campusride.ride.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.security.InternalKeyFilter;
import tn.campusride.ride.service.RideQueryService;

/** Endpoints internes : appeles par les autres services, jamais routes par la Gateway. */
@Profile("crud")
@RestController
@RequestMapping("/internal/rides")
@Tag(name = "Trajets (interne)", description = "Reserve aux microservices : en-tete X-Internal-Key obligatoire")
public class InternalRideController {
    private final RideQueryService service;

    public InternalRideController(RideQueryService service) { this.service = service; }

    @Operation(summary = "Lire un trajet (statut, prix, conducteur, date)",
            description = "Consommateurs : Booking (B-B1, B-B2), Review (W-B1).")
    @Parameter(name = InternalKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @ApiResponse(responseCode = "200", description = "Trajet trouve")
    @ApiResponse(responseCode = "401", description = "Cle interne absente ou invalide")
    @ApiResponse(responseCode = "404", description = "Trajet introuvable")
    @GetMapping("/{id}")
    public RideResponse get(@PathVariable("id") Long id) {
        return service.getRide(id);
    }
}
