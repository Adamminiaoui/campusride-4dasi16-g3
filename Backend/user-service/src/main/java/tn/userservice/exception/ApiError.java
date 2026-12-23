package tn.userservice.exception;

public record ApiError(int status, String error, String message, String timestamp) {
}