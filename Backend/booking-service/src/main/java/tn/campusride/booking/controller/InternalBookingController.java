package tn.campusride.booking.controller;

import tn.campusride.booking.service.BookingQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import tn.campusride.booking.dto.BookingResponse;
import tn.campusride.booking.dto.EligibilityResponse;
import tn.campusride.common.security.InternalKeyFilter;
import tn.campusride.booking.service.BookingCrudService;
import tn.campusride.booking.service.EligibilityService;

/** Provider (leaf) endpoints called by the other services, never through the Gateway. */
@Profile("crud")
@RestController
@RequestMapping("/internal/bookings")
@Tag(name = "Internal", description = "Appels inter-services uniquement : en-tete X-Internal-Key, hors Gateway")
public class InternalBookingController {
    private final EligibilityService eligibility;
    private final BookingCrudService bookings;
    private final BookingQueryService queries;

    public InternalBookingController(EligibilityService eligibility, BookingCrudService bookings, BookingQueryService queries) {
        this.queries = queries;
        this.eligibility = eligibility;
        this.bookings = bookings;
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detail d'une reservation (Payment P-S2)",
        description = "Champs proposes a Payment, A CONFIRMER dans docs/CONTRATS.md. Lit uniquement booking_db.",
        parameters = @Parameter(in = ParameterIn.HEADER, name = InternalKeyFilter.HEADER, required = true))
    @ApiResponse(responseCode = "200", description = "Reservation trouvee")
    @ApiResponse(responseCode = "400", description = "Identifiant non positif ou non numerique")
    @ApiResponse(responseCode = "401", description = "X-Internal-Key absent ou invalide")
    @ApiResponse(responseCode = "404", description = "Reservation introuvable")
    public BookingResponse booking(@PathVariable("id") @Positive Long id) {
        return bookings.getBooking(id);
    }

    @GetMapping("/eligibility")
    @Operation(summary = "Eligibilite a un avis (Review W-S1)",
        description = "Toujours 200 : eligible=false avec reason si l'avis est refuse. Lit uniquement booking_db.",
        parameters = @Parameter(in = ParameterIn.HEADER, name = InternalKeyFilter.HEADER, required = true))
    @ApiResponse(responseCode = "200", description = "Decision d'eligibilite")
    @ApiResponse(responseCode = "400", description = "Parametre manquant ou non positif")
    @ApiResponse(responseCode = "401", description = "X-Internal-Key absent ou invalide")
    public EligibilityResponse eligibility(
            @RequestParam("rideId") @NotNull @Positive Long rideId,
            @RequestParam("authorId") @NotNull @Positive Long authorId,
            @RequestParam("targetId") @NotNull @Positive Long targetId) {
        return eligibility.check(rideId, authorId, targetId);
    }

    @GetMapping("/active")
    public java.util.List<BookingResponse> active(@RequestParam("userId") @Positive Long userId) { return queries.active(userId); }

    @GetMapping
    public java.util.List<BookingResponse> byUser(@RequestParam("userId") @Positive Long userId,
            @RequestParam(name = "status", required = false) tn.campusride.booking.entity.BookingStatus status) {
        return queries.byUser(userId, status);
    }

    @GetMapping("/ride/{rideId}/participants")
    public java.util.List<BookingResponse> participants(@PathVariable("rideId") @Positive Long rideId) { return queries.participants(rideId); }

    /** Sans status : reservations actives (PENDING et CONFIRMED). */
    @GetMapping("/ride/{rideId}/count")
    public BookingQueryService.RideCount count(@PathVariable("rideId") @Positive Long rideId,
            @RequestParam(name = "status", required = false) tn.campusride.booking.entity.BookingStatus status) {
        return queries.count(rideId, status);
    }

    @GetMapping("/driver/{driverId}")
    public java.util.List<BookingResponse> byDriver(@PathVariable("driverId") @Positive Long driverId) { return queries.byDriver(driverId); }

    @GetMapping("/driver-stats")
    public BookingQueryService.DriverStats driverStats(@RequestParam("driverId") @Positive Long driverId) { return queries.driverStats(driverId); }

    @GetMapping("/stats")
    public java.util.Map<String, Long> stats(@RequestParam("from") java.time.LocalDate from, @RequestParam("to") java.time.LocalDate to) {
        return queries.stats(from, to);
    }
}
