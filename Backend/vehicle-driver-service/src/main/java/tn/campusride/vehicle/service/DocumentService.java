package tn.campusride.vehicle.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tn.campusride.common.security.CurrentUser;
import tn.campusride.vehicle.dto.DocumentResponse;
import tn.campusride.vehicle.entity.*;
import tn.campusride.vehicle.exception.ResourceNotFoundException;
import tn.campusride.vehicle.repository.DriverDocumentRepository;
import tn.campusride.vehicle.repository.VehicleRepository;

/** Justificatifs du conducteur. Le type est lu dans le contenu, et le nom d'origine n'est jamais utilise sur le disque. */
@Service
public class DocumentService {
    public record Content(byte[] bytes, String mediaType, String name) {}
    private final DriverDocumentRepository documents;
    private final VehicleRepository vehicles;
    private final TransactionTemplate tx;
    private final Path folder;

    public DocumentService(DriverDocumentRepository documents, VehicleRepository vehicles, TransactionTemplate tx,
                           @Value("${vehicle.upload-dir:uploads}") String folder) {
        this.documents = documents;
        this.vehicles = vehicles;
        this.tx = tx;
        this.folder = Path.of(folder).toAbsolutePath().normalize();
    }

    public DocumentResponse add(Long vehicleId, DriverDocumentType type, MultipartFile file) {
        Vehicle vehicle = vehicles.findById(vehicleId).orElseThrow(() -> new ResourceNotFoundException(vehicleId));
        if (vehicle.getDriverId() != CurrentUser.id()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Ce véhicule ne vous appartient pas");
        }
        try {
            byte[] bytes = file.getBytes();
            String name = UUID.randomUUID() + "." + extension(bytes);
            Files.createDirectories(folder);
            Files.write(folder.resolve(name), bytes);
            return tx.execute(status -> DocumentResponse.from(documents.save(
                    new DriverDocument(vehicles.getReferenceById(vehicleId), type, name))));
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Document non enregistré", ex);
        }
    }

    public List<DocumentResponse> list(Long vehicleId) {
        CurrentUser.requireSelfOrAdmin(vehicles.findById(vehicleId)
                .orElseThrow(() -> new ResourceNotFoundException(vehicleId)).getDriverId());
        return tx.execute(status -> documents.findByVehicle_IdOrderByUploadedAtDesc(vehicleId).stream()
                .map(DocumentResponse::from).toList());
    }

    public Content read(Long id) {
        record Found(String name, Long owner) {}
        Found found = tx.execute(status -> documents.findById(id)
                .map(d -> new Found(d.getFileName(), d.getVehicle().getDriverId()))
                .orElseThrow(() -> new ResourceNotFoundException("Document introuvable : " + id)));
        CurrentUser.requireSelfOrAdmin(found.owner());
        try {
            byte[] bytes = Files.readAllBytes(folder.resolve(found.name()));
            String type = switch (extension(bytes)) { case "pdf" -> "application/pdf"; case "png" -> "image/png"; default -> "image/jpeg"; };
            return new Content(bytes, type, found.name());
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Fichier du document introuvable : " + id);
        }
    }

    private static String extension(byte[] b) {
        if (starts(b, '%', 'P', 'D', 'F')) return "pdf";
        if (starts(b, 0x89, 'P', 'N', 'G')) return "png";
        if (starts(b, 0xFF, 0xD8, 0xFF)) return "jpg";
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Format refusé : PDF, PNG ou JPEG uniquement");
    }

    private static boolean starts(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if ((bytes[i] & 0xFF) != prefix[i]) return false;
        return true;
    }
}
