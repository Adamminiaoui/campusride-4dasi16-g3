package tn.campusride.ride.entity;

import jakarta.persistence.*;

/** Table secondaire ride_preferences (rapport v4) : une ligne par trajet. */
@Entity
@Table(name = "ride_preferences",
        uniqueConstraints = @UniqueConstraint(name = "uk_ride_preferences_ride", columnNames = "ride_id"))
public class RidePreference {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ride_id", nullable = false, foreignKey = @ForeignKey(name = "fk_ride_preferences_ride"))
    private Ride ride;

    @Column(name = "luggage_allowed", nullable = false)
    private boolean luggageAllowed;

    @Column(name = "smoking_allowed", nullable = false)
    private boolean smokingAllowed;

    @Column(name = "pets_allowed", nullable = false)
    private boolean petsAllowed;

    @Column(name = "music_allowed", nullable = false)
    private boolean musicAllowed;

    @Column(length = 500)
    private String comment;

    public Long getId() { return id; }
    public Ride getRide() { return ride; }
    void setRide(Ride ride) { this.ride = ride; }
    public boolean isLuggageAllowed() { return luggageAllowed; }
    public void setLuggageAllowed(boolean luggageAllowed) { this.luggageAllowed = luggageAllowed; }
    public boolean isSmokingAllowed() { return smokingAllowed; }
    public void setSmokingAllowed(boolean smokingAllowed) { this.smokingAllowed = smokingAllowed; }
    public boolean isPetsAllowed() { return petsAllowed; }
    public void setPetsAllowed(boolean petsAllowed) { this.petsAllowed = petsAllowed; }
    public boolean isMusicAllowed() { return musicAllowed; }
    public void setMusicAllowed(boolean musicAllowed) { this.musicAllowed = musicAllowed; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
}
