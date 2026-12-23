package tn.campusride.vehicle.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "vehicles", uniqueConstraints = @UniqueConstraint(name = "uk_vehicle_plate", columnNames = "plate"))
public class Vehicle {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @Positive
    @Column(nullable = false)
    private Long driverId;

    @NotBlank
    @Size(max = 80)
    @Column(nullable = false, length = 80)
    private String brand;

    @NotBlank
    @Size(max = 80)
    @Column(nullable = false, length = 80)
    private String model;

    @NotBlank
    @Size(max = 20)
    @Column(nullable = false, length = 20, unique = true)
    private String plate;

    @Min(1)
    @Column(nullable = false)
    private int seats;

    @NotBlank
    @Size(max = 40)
    @Column(nullable = false, length = 40)
    private String color;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleStatus status = VehicleStatus.PENDING;

    protected Vehicle() {}

    public Long getId() { return id; }
    public Long getDriverId() { return driverId; }
    public void setDriverId(Long driverId) { this.driverId = driverId; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getPlate() { return plate; }
    public void setPlate(String plate) { this.plate = plate; }
    public int getSeats() { return seats; }
    public void setSeats(int seats) { this.seats = seats; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public VehicleStatus getStatus() { return status; }
    public void setStatus(VehicleStatus status) { this.status = status; }

    /** Compte du conducteur desactive (V-A2). Distinct du statut de verification, qui est conserve. */
    @Column(nullable = false)
    private boolean suspended;
    /** Trajets termines avec ce vehicule (V-A3). */
    @Column(nullable = false)
    private int completedRides;
    @Column(nullable = false)
    private boolean maintenanceDue;

    public Vehicle(Long driverId, String brand, String model, String plate, int seats, String color) {
        this.driverId = driverId;
        this.brand = brand;
        this.model = model;
        this.plate = plate;
        this.seats = seats;
        this.color = color;
    }
    public boolean isSuspended() { return suspended; }
    public void setSuspended(boolean suspended) { this.suspended = suspended; }
    public int getCompletedRides() { return completedRides; }
    public void setCompletedRides(int completedRides) { this.completedRides = completedRides; }
    public boolean isMaintenanceDue() { return maintenanceDue; }
    public void setMaintenanceDue(boolean maintenanceDue) { this.maintenanceDue = maintenanceDue; }
}
