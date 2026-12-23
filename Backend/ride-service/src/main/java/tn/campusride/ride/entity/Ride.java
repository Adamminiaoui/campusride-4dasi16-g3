package tn.campusride.ride.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Table principale rides (rapport v4, figure 12).
 * driverId et vehicleId sont de simples identifiants : pas de cle etrangere vers une autre base.
 */
@Entity
@Table(name = "rides", indexes = {
        @Index(name = "idx_rides_search", columnList = "departure_city_id, destination_city_id, departure_time"),
        @Index(name = "idx_rides_driver", columnList = "driver_id"),
        @Index(name = "idx_rides_status", columnList = "status")
})
public class Ride {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "driver_id", nullable = false)
    private Long driverId;

    @Column(name = "vehicle_id", nullable = false)
    private Long vehicleId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "departure_city_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_rides_departure_city"))
    private City departureCity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_city_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_rides_destination_city"))
    private City destinationCity;

    @Column(name = "meeting_point", nullable = false, length = 255)
    private String meetingPoint;

    @Column(name = "departure_time", nullable = false)
    private LocalDateTime departureTime;

    @Column(name = "price_per_seat", nullable = false, precision = 10, scale = 3)
    private BigDecimal pricePerSeat;

    @Column(name = "total_seats", nullable = false)
    private int totalSeats;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RideStatus status = RideStatus.PUBLISHED;

    /** Composition 1-1 : les preferences sont enregistrees et supprimees avec le trajet. */
    @OneToOne(mappedBy = "ride", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private RidePreference preference;

    /** Vrai quand RideDepartingSoon a ete publie : l'evenement part une seule fois. */
    @Column(name = "departure_announced", nullable = false)
    private boolean departureAnnounced;

    // ---- Comportement metier (figure 12) ----

    /** Decremente les places ; la version concurrente sure est RideRepository.reserveSeats. */
    public void reserveSeats(int n) {
        if (n <= 0) throw new IllegalArgumentException("n doit etre positif");
        if (status != RideStatus.PUBLISHED || availableSeats < n) throw new IllegalStateException("RIDE_FULL");
        availableSeats -= n;
        if (availableSeats == 0) status = RideStatus.FULL;
    }

    public void releaseSeats(int n) {
        if (n <= 0) throw new IllegalArgumentException("n doit etre positif");
        if (status == RideStatus.CANCELLED || status == RideStatus.COMPLETED) return;
        availableSeats = Math.min(totalSeats, availableSeats + n);
        if (availableSeats > 0) status = RideStatus.PUBLISHED;
    }

    public void cancel() {
        if (status == RideStatus.COMPLETED) throw new IllegalStateException("Trajet deja termine");
        status = RideStatus.CANCELLED;
    }

    public void complete() {
        if (status == RideStatus.CANCELLED) throw new IllegalStateException("Trajet annule");
        status = RideStatus.COMPLETED;
    }

    public void setPreference(RidePreference preference) {
        if (this.preference != null) this.preference.setRide(null);
        this.preference = preference;
        if (preference != null) preference.setRide(this);
    }

    // ---- Accesseurs ----

    public Long getId() { return id; }
    public Long getDriverId() { return driverId; }
    public void setDriverId(Long driverId) { this.driverId = driverId; }
    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }
    public City getDepartureCity() { return departureCity; }
    public void setDepartureCity(City departureCity) { this.departureCity = departureCity; }
    public City getDestinationCity() { return destinationCity; }
    public void setDestinationCity(City destinationCity) { this.destinationCity = destinationCity; }
    public String getMeetingPoint() { return meetingPoint; }
    public void setMeetingPoint(String meetingPoint) { this.meetingPoint = meetingPoint; }
    public LocalDateTime getDepartureTime() { return departureTime; }
    public void setDepartureTime(LocalDateTime departureTime) { this.departureTime = departureTime; }
    public BigDecimal getPricePerSeat() { return pricePerSeat; }
    public void setPricePerSeat(BigDecimal pricePerSeat) { this.pricePerSeat = pricePerSeat; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
    public int getAvailableSeats() { return availableSeats; }
    public void setAvailableSeats(int availableSeats) { this.availableSeats = availableSeats; }
    public RideStatus getStatus() { return status; }
    public void setStatus(RideStatus status) { this.status = status; }
    public RidePreference getPreference() { return preference; }
}
