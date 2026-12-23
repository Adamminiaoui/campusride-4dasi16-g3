package tn.userservice.dto;

import java.math.BigDecimal;
import java.util.List;

public record TrustProfileResponse(Long userId, String firstName, String status, BigDecimal averageRating,
        int reviewCount, String trustLevel, List<String> unavailableSections) {
}
