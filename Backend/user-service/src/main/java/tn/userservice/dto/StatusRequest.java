package tn.userservice.dto;

import jakarta.validation.constraints.NotNull;
import tn.userservice.entity.User;

public record StatusRequest(@NotNull User.Status status) {
}
