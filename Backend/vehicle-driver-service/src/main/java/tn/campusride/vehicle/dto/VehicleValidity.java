package tn.campusride.vehicle.dto;

/** valid et seats sont le contrat lu par Ride ; les autres champs servent a la fiche complete d'un trajet (R-B1). */
public record VehicleValidity(boolean valid, int seats, String brand, String model, String color) {
}
