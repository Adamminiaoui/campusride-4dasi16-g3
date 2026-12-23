package tn.campusride.ride.controller;

import java.math.BigDecimal;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.GetMapping;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import tn.campusride.ride.dto.StatusRequest;
import tn.campusride.ride.entity.RideStatus;
import tn.campusride.ride.service.RideCommandService;
import tn.campusride.ride.service.RideEditService;
import tn.campusride.ride.service.RideQueryService;
import tn.campusride.ride.service.RideSearchService;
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
import tn.campusride.ride.service.RidePublicationService;

/** Endpoints publics des trajets, appeles par le frontend via la Gateway (/api/rides/**). */
@Profile("crud")
@RestController
@RequestMapping("/api/rides")
@Tag(name = "Trajets", description = "Publication et consultation des trajets (via la Gateway)")
public class RideController {
    private final RidePublicationService publication;

    private final RideSearchService search;
    private final RideEditService edit;
    private final RideQueryService query;
    private final RideCommandService commands;

    public RideController(RidePublicationService publication, RideSearchService search, RideEditService edit,
                          RideQueryService query, RideCommandService commands) {
        this.publication = publication;
        this.search = search;
        this.edit = edit;
        this.query = query;
        this.commands = commands;
    }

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
            @Valid @RequestBody CreateRideRequest request) {
        RideResponse ride = publication.publish(AuthenticatedUser.current(), request);
        return ResponseEntity.created(URI.create("/api/rides/" + ride.id())).body(ride);
    }

    @Operation(summary = "R-S2 : rechercher un trajet, avec la reputation du conducteur (Review)",
            description = "sort = departure, price ou reputation. Review indisponible : trajets renvoyes sans note, "
                    + "filtre minReputation non applique, et review cite dans unavailableSections.")
    @GetMapping
    public RideSearchService.SearchResult search(
            @RequestParam(name = "departureCityId", required = false) Long from,
            @RequestParam(name = "destinationCityId", required = false) Long to,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice,
            @RequestParam(name = "minSeats", defaultValue = "1") int minSeats,
            @RequestParam(name = "minReputation", required = false) BigDecimal minReputation,
            @RequestParam(name = "sort", defaultValue = "departure") String sort) {
        return search.search(from, to, date, maxPrice, minSeats, minReputation, sort);
    }

    @Operation(summary = "Mes trajets de conducteur", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/mine")
    public List<RideResponse> mine() { return query.getDriverRides(AuthenticatedUser.current().id()); }

    @GetMapping("/{id}")
    public RideResponse one(@PathVariable("id") Long id) { return query.getRide(id); }

    @Operation(summary = "R-B1 : fiche complete (User + Review + Vehicle & Driver), reponse partielle si l'un manque")
    @GetMapping("/{id}/full")
    public RideSearchService.FullRide full(@PathVariable("id") Long id) { return search.full(id); }

    @Operation(summary = "R-B2 : modifier un trajet (Booking + Vehicle & Driver)", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{id}")
    public RideResponse edit(@PathVariable("id") Long id, @Valid @RequestBody CreateRideRequest request) {
        return edit.edit(id, AuthenticatedUser.current().id(), request);
    }

    @Operation(summary = "Annuler mon trajet : Booking annule les reservations et Payment rembourse, via RabbitMQ",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/{id}/cancel")
    public RideResponse cancel(@PathVariable("id") Long id) {
        return commands.changeStatus(id, new StatusRequest(RideStatus.CANCELLED, AuthenticatedUser.current().id()));
    }

    /** Montre quelle instance repond (test du load balancing). */
    @GetMapping("/hello")
    public String hello(@org.springframework.beans.factory.annotation.Value("${server.port}") String port) throws java.net.UnknownHostException {
        return "Ride Service OK - " + java.net.InetAddress.getLocalHost().getHostName() + ":" + port;
    }
}
