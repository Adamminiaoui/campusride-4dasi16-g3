package tn.campusride.vehicle.exception;

public class UserAccountRejectedException extends RuntimeException {
    public UserAccountRejectedException(String message) {
        super(message);
    }
}
