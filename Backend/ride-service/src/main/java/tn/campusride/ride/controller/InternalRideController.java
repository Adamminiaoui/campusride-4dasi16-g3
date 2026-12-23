package tn.campusride.ride.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.common.security.InternalKeyFilter;
import tn.campusride.ride.dto.SeatsRequest;
import tn.campusride.ride.dto.StatusRequest;
import tn.campusride.ride.service.RideCommandService;
import tn.campusride.ride.service.RideQueryService;

/** Endpoints internes : appeles par les autres services, jamais routes par la Gateway. */
@Profile("crud")
@RestController
@RequestMapping("/internal/rides")
@Tag(name = "Trajets (interne)", description = "Reserve aux microservices : en-tete X-Internal-Key obligatoire")
public class InternalRideController {
    private final RideQueryService service;
    private final RideCommandService commands;

    public InternalRideController(RideQueryService service, RideCommandService commands) {
        this.service = service;
        this.commands = commands;
    }

    @Operation(summary = "Reserver (delta < 0) ou liberer (delta > 0) des places",
            description = "Corps : {\"delta\": -2} pour reserver 2 places, {\"delta\": 2} pour les liberer. "
                    + "Reservation atomique : deux demandes simultanees de la derniere place ne reussissent pas toutes "
                    + "les deux. Liberer sur un trajet annule ou termine repond 200 sans effet. Consommateur : Booking.")
    @Parameter(name = InternalKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @ApiResponse(responseCode = "200", description = "Places mises a jour (statut FULL ou PUBLISHED recalcule)")
    @ApiResponse(responseCode = "400", description = "delta absent ou egal a 0")
    @ApiResponse(responseCode = "401", description = "Cle interne absente ou invalide")
    @ApiResponse(responseCode = "404", description = "Trajet introuvable")
    @ApiResponse(responseCode = "409", description = "RIDE_FULL, RIDE_CLOSED, RIDE_DEPARTED ou SEATS_OVERFLOW")
    @PutMapping("/{id}/seats")
    public RideResponse changeSeats(@PathVariable("id") Long id, @Valid @RequestBody SeatsRequest request) {
        return commands.changeSeats(id, request);
    }

    @Operation(summary = "Annuler (CANCELLED) ou cloturer (COMPLETED) un trajet, a la demande du conducteur",
            description = "Corps : {\"status\":\"CANCELLED\",\"driverId\":11}. Rejouable : une demande identique "
                    + "sur un trajet deja dans ce statut repond 200 sans effet. Cloture seulement apres l'heure de depart. "
                    + "Consommateur : Booking (cancel-ride, complete-ride).")
    @Parameter(name = InternalKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @ApiResponse(responseCode = "200", description = "Statut applique (ou deja applique)")
    @ApiResponse(responseCode = "400", description = "Statut absent ou different de CANCELLED / COMPLETED")
    @ApiResponse(responseCode = "401", description = "Cle interne absente ou invalide")
    @ApiResponse(responseCode = "403", description = "driverId n'est pas le conducteur du trajet")
    @ApiResponse(responseCode = "404", description = "Trajet introuvable")
    @ApiResponse(responseCode = "409", description = "RIDE_CLOSED (statut definitif) ou RIDE_NOT_DEPARTED")
    @PutMapping("/{id}/status")
    public RideResponse changeStatus(@PathVariable("id") Long id, @Valid @RequestBody StatusRequest request) {
        return commands.changeStatus(id, request);
    }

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

    @Operation(summary = "Lire plusieurs trajets en un appel (ids=1,2,3)",
            description = "Doublons ignores, " + RideQueryService.MAX_IDS + " ids maximum. Les ids inconnus sont "
                    + "absents de la liste (pas d'erreur). Consommateurs : Payment (P-B1, P-B2), Review.")
    @Parameter(name = InternalKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @ApiResponse(responseCode = "200", description = "Trajets trouves, tries par id")
    @ApiResponse(responseCode = "400", description = "ids absent, vide, non numerique, negatif ou trop nombreux")
    @ApiResponse(responseCode = "401", description = "Cle interne absente ou invalide")
    @GetMapping
    public List<RideResponse> getMany(@RequestParam("ids") List<Long> ids) {
        return service.getRides(ids);
    }

    @Operation(summary = "Trajets non clotures (PUBLISHED ou FULL) d'un conducteur ou d'un vehicule",
            description = "Un seul critere : driverId ou vehicleId. Liste vide = aucun trajet actif. "
                    + "Consommateurs : User (U-B1, suppression de compte), Vehicle & Driver (V-S2, suppression de vehicule).")
    @Parameter(name = InternalKeyFilter.HEADER, in = ParameterIn.HEADER, required = true)
    @ApiResponse(responseCode = "200", description = "Trajets actifs, tries par date de depart")
    @ApiResponse(responseCode = "400", description = "Aucun critere, les deux criteres, ou identifiant invalide")
    @ApiResponse(responseCode = "401", description = "Cle interne absente ou invalide")
    @GetMapping("/active")
    public List<RideResponse> getActive(@RequestParam(value = "driverId", required = false) Long driverId,
                                        @RequestParam(value = "vehicleId", required = false) Long vehicleId) {
        return service.getActiveRides(driverId, vehicleId);
    }

    @Operation(summary = "Nombre de trajets actifs, termines et annules d'un conducteur")
    @GetMapping("/stats")
    public RideQueryService.Stats stats(@RequestParam("driverId") Long driverId) { return service.getStats(driverId); }
}
