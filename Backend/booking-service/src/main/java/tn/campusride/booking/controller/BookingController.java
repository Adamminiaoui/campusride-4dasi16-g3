package tn.campusride.booking.controller;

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
import tn.campusride.booking.security.AuthenticatedUser;
import tn.campusride.booking.security.JwtAuthFilter;
import tn.campusride.booking.service.BookingFlowService;

/** Public booking scenarios, called through the Gateway with a JWT. */
@Profile("crud")
@RestController
@RequestMapping("/api/bookings")
@Tag(name = "Bookings", description = "Scenarios publics via la Gateway, avec un jeton JWT")
@SecurityRequirement(name = "bearerAuth")
public class BookingController {

    private final BookingFlowService flow;

    public BookingController(BookingFlowService flow) {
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
            @Parameter(hidden = true) @RequestAttribute(JwtAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user,
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(flow.book(user.id(), request));
    }
}
