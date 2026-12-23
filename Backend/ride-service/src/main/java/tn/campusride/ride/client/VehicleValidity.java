package tn.campusride.ride.client;

/**
 * Reponse de Vehicle & Driver a GET /internal/vehicles/{id}/validity?driverId= (fiche du Membre 2) :
 * valid = le vehicule existe, est VERIFIED et appartient au conducteur ; seats = ses places.
 * A CONFIRMER : seats compte-t-il la place du conducteur ? Ici, on le lit comme le nombre de places passagers.
 */
public record VehicleValidity(boolean valid, int seats, String brand, String model, String color) {}
