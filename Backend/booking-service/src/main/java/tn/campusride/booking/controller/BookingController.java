package tn.campusride.booking.controller;

import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.campusride.booking.dto.BookingResponse;
import tn.campusride.booking.service.BookingScenarioService;
import tn.campusride.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.campusride.booking.dto.BookingCreatedResponse;
import tn.campusride.booking.dto.CreateBookingRequest;
import tn.campusride.booking.service.BookingFlowService;

/** Public booking scenarios, called through the Gateway with a JWT. */
@Profile("crud")
@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Bookings", description = "Scenarios publics via la Gateway, avec un jeton JWT")
@SecurityRequirement(name = "bearerAuth")
public class BookingController {

    private final BookingFlowService flow;
    private final BookingScenarioService scenarios;

    public BookingController(BookingFlowService flow, BookingScenarioService scenarios) {
        this.scenarios = scenarios;
        this.flow = flow;
    }

    @PostMapping
    @Operation(summary = "Reserver et payer (B-B1)",
        description = "Passager = jeton JWT. Prix = places x prix du trajet (Ride). Paiement via Payment ; "
            + "en cas de refus, les places sont rendues et la reservation est annulee.")
    @ApiResponse(responseCode = "201", description = "Reservation CONFIRMED et payee")
    @ApiResponse(responseCode = "400", description = "Corps invalide")
    @ApiResponse(responseCode = "401", description = "Jeton absent, invalide ou expire")
    @ApiResponse(responseCode = "402", description = "Carte refusee : places rendues, reservation CANCELLED")
    @ApiResponse(responseCode = "403", description = "Compte du passager desactive")
    @ApiResponse(responseCode = "404", description = "Trajet ou passager introuvable")
    @ApiResponse(responseCode = "409", description = "Trajet complet, parti, ferme, propre trajet, ou reservation deja active")
    @ApiResponse(responseCode = "503", description = "Ride ou Payment indisponible")
    public ResponseEntity<BookingCreatedResponse> book(
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(flow.book(CurrentUser.id(), request));
    }

    @GetMapping("/mine")
    @Operation(summary = "Mes reservations de passager")
    public List<BookingResponse> mine() { return scenarios.mine(CurrentUser.id()); }

    @GetMapping("/ride/{rideId}")
    @Operation(summary = "Passagers de mon trajet (B-S1)", description = "Conducteur du trajet uniquement ; contacts lus dans User.")
    public BookingScenarioService.RideBookings rideBookings(@PathVariable("rideId") Long rideId) {
        return scenarios.rideBookings(rideId, CurrentUser.id());
    }

    @PostMapping("/ride/{rideId}/complete-ride")
    @Operation(summary = "Cloturer mon trajet (B-S2)", description = "Ride le passe a COMPLETED, puis les reservations confirmees aussi.")
    public BookingScenarioService.CompletedRide completeRide(@PathVariable("rideId") Long rideId) {
        return scenarios.completeRide(rideId, CurrentUser.id());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Annuler ma reservation (B-B2)", description = "Jusqu'a 2 h avant le depart : places rendues (Ride) et remboursement (Payment).")
    public BookingScenarioService.Cancellation cancel(@PathVariable("id") Long id) { return scenarios.cancel(id, CurrentUser.id()); }

    /** Montre quelle instance repond (test du load balancing). */
    @GetMapping("/hello")
    public String hello(@org.springframework.beans.factory.annotation.Value("${server.port}") String port) throws java.net.UnknownHostException {
        return "Booking Service OK - " + java.net.InetAddress.getLocalHost().getHostName() + ":" + port;
    }
}
