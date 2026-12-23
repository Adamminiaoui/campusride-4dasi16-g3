package tn.campusride.vehicle.dto;

import java.time.LocalDateTime;
import tn.campusride.vehicle.entity.DriverDocument;
import tn.campusride.vehicle.entity.DriverDocumentType;

public record DocumentResponse(Long id, DriverDocumentType type, LocalDateTime uploadedAt) {
    public static DocumentResponse from(DriverDocument d) { return new DocumentResponse(d.getId(), d.getType(), d.getUploadedAt()); }
}
