package tn.campusride.ride.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tn.campusride.common.error.RemoteException;
import tn.campusride.common.http.ServiceCaller;
import tn.campusride.ride.client.VehicleClient;
import tn.campusride.ride.client.VehicleServiceException;
import tn.campusride.ride.dto.RideResponse;
import tn.campusride.ride.exception.CrudException;
import tn.campusride.ride.repository.RideRepository;

/** R-S2 (recherche + Review) et R-B1 (fiche complete : User + Review + Vehicle & Driver). */
@Profile("crud")
@Service
public class RideSearchService {
    public record Reputation(Long userId, BigDecimal averageRating, Integer reviewCount) {}
    public record Item(RideResponse ride, Reputation driverReputation) {}
    public record SearchResult(List<Item> content, List<String> unavailableSections) {}
    /** Prenom seulement : la fiche est publique. */
    public record Driver(Long id, String firstName) {}
    public record Vehicle(String brand, String model, String color, int seats) {}
    public record FullRide(RideResponse ride, Driver driver, Reputation driverReputation, Vehicle vehicle,
                           List<String> unavailableSections) {}
    private static final int MAX_RESULTS = 50;
    private static final ParameterizedTypeReference<List<Reputation>> REPUTATIONS = new ParameterizedTypeReference<>() {};

    private final RideRepository rides;
    private final RideQueryService query;
    private final VehicleClient vehicles;
    private final ServiceCaller review;
    private final ServiceCaller user;

    public RideSearchService(RideRepository rides, RideQueryService query, VehicleClient vehicles,
                             @LoadBalanced RestClient.Builder http) {
        this.rides = rides;
        this.query = query;
        this.vehicles = vehicles;
        this.review = new ServiceCaller(http, "review-service");
        this.user = new ServiceCaller(http, "user-service");
    }

    public SearchResult search(Long from, Long to, LocalDate date, BigDecimal maxPrice, int minSeats,
                               BigDecimal minReputation, String sort) {
        if (!Set.of("departure", "price", "reputation").contains(sort)) {
            throw new CrudException(HttpStatus.BAD_REQUEST, "sort doit valoir departure, price ou reputation.");
        }
        LocalDateTime start = date == null ? null : date.atStartOfDay();
        List<RideResponse> found = rides.search(LocalDateTime.now(), from, to, start, start == null ? null : start.plusDays(1),
                maxPrice, Math.max(1, minSeats), Limit.of(MAX_RESULTS)).stream().map(RideResponse::from).toList();
        if (found.isEmpty()) return new SearchResult(List.of(), List.of());

        List<String> unavailable = new ArrayList<>();
        String ids = found.stream().map(r -> r.driverId().toString()).distinct().collect(Collectors.joining(","));
        List<Reputation> loaded = section(unavailable, "review",
                () -> review.get(REPUTATIONS, "/internal/reviews/reputation?ids={ids}", ids));
        Map<Long, Reputation> byDriver = loaded == null ? Map.of()
                : loaded.stream().collect(Collectors.toMap(Reputation::userId, r -> r, (a, b) -> a));

        var items = found.stream().map(r -> new Item(r, byDriver.get(r.driverId())));
        if (minReputation != null && loaded != null) items = items.filter(i -> rating(i).compareTo(minReputation) >= 0);
        if (sort.equals("price")) items = items.sorted(Comparator.comparing(i -> i.ride().pricePerSeat()));
        if (sort.equals("reputation")) items = items.sorted(Comparator.comparing(RideSearchService::rating).reversed());
        return new SearchResult(items.toList(), unavailable);
    }

    public FullRide full(Long id) {
        RideResponse ride = query.getRide(id);
        List<String> unavailable = new ArrayList<>();
        Driver driver = section(unavailable, "user", () -> user.get(Driver.class, "/internal/users/{id}", ride.driverId()));
        Reputation reputation = section(unavailable, "review",
                () -> review.get(Reputation.class, "/internal/reviews/reputation/{id}", ride.driverId()));
        Vehicle vehicle = null;
        try {
            var v = vehicles.checkValidity(ride.vehicleId(), ride.driverId());
            vehicle = new Vehicle(v.brand(), v.model(), v.color(), v.seats());
        } catch (VehicleServiceException ex) {
            unavailable.add("vehicle");
        }
        return new FullRide(ride, driver, reputation, vehicle, unavailable);
    }

    private static BigDecimal rating(Item item) {
        return item.driverReputation() == null || item.driverReputation().averageRating() == null
                ? BigDecimal.ZERO : item.driverReputation().averageRating();
    }

    private static <T> T section(List<String> unavailable, String name, Supplier<T> call) {
        try {
            return call.get();
        } catch (RemoteException ex) {
            unavailable.add(name);
            return null;
        }
    }
}
