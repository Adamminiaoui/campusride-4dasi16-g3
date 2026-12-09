package tn.campusride.ride.entity;

/** Etats d'un trajet (rapport v4, figure 13). COMPLETED et CANCELLED sont definitifs. */
public enum RideStatus {
    PUBLISHED,
    FULL,
    CANCELLED,
    COMPLETED
}
