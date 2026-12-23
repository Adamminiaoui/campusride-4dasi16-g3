package tn.campusride.vehicle.exception;

public class UniversityRequiredException extends RuntimeException {
    public UniversityRequiredException() {
        super("L'utilisateur doit avoir une université renseignée");
    }
}
