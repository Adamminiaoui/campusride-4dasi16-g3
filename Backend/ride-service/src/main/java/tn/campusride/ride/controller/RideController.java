package tn.campusride.ride.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.campusride.ride.dto.CreateRideRequest;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.security.AuthenticatedUser;
import tn.campusride.ride.security.JwtAuthFilter;
import tn.campusride.ride.service.RidePublicationService;

/** Endpoints publics des trajets, appeles par le frontend via la Gateway (/api/rides/**). */
@Profile("crud")
@RestController
@RequestMapping("/api/rides")
@Tag(name = "Trajets", description = "Publication et consultation des trajets (via la Gateway)")
public class RideController {
    private final RidePublicationService publication;

    public RideController(RidePublicationService publication) { this.publication = publication; }

    @Operation(summary = "R-S1 : publier un trajet (conducteur)",
            description = "Le conducteur est lu dans le JWT, jamais dans le corps. Controles : role DRIVER, villes connues "
                    + "et differentes, depart dans le futur, pas de chevauchement avec un autre trajet du conducteur, "
                    + "puis appel a Vehicle & Driver : vehicule VERIFIED, au conducteur, et places <= capacite.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "201", description = "Trajet publie (statut PUBLISHED), en-tete Location")
    @ApiResponse(responseCode = "400", description = "Champ invalide, depart passe, villes identiques ou inconnues, trop de places")
    @ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire")
    @ApiResponse(responseCode = "403", description = "Pas le role DRIVER, vehicule introuvable, non verifie ou pas a vous")
    @ApiResponse(responseCode = "409", description = "RIDE_OVERLAP : un autre de vos trajets part trop pres de cette heure")
    @ApiResponse(responseCode = "503", description = "Vehicle & Driver indisponible : le trajet n'est pas cree")
    @PostMapping
    public ResponseEntity<RideResponse> publish(
            @Parameter(hidden = true) @RequestAttribute(name = JwtAuthFilter.USER_ATTRIBUTE, required = false)
            AuthenticatedUser user,
            @Valid @RequestBody CreateRideRequest request) {
        if (user == null) throw new CrudException(HttpStatus.UNAUTHORIZED, "Jeton absent.");
        RideResponse ride = publication.publish(user, request);
        return ResponseEntity.created(URI.create("/api/rides/" + ride.id())).body(ride);
    }
}
