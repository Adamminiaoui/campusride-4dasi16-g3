package tn.campusride.vehicle.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tn.campusride.common.security.CurrentUser;
import tn.campusride.vehicle.dto.*;
import tn.campusride.vehicle.entity.*;
import tn.campusride.vehicle.exception.*;
import tn.campusride.vehicle.repository.*;
import tn.campusride.vehicle.service.*;

/** Le conducteur est toujours l'utilisateur du jeton ; un vehicule n'est visible que par lui et par un ADMIN. */
@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {
    private final VehicleRepository vehicles;
    private final VerificationRequestRepository requests;
    private final VehicleRegistrationService registration;
    private final VehicleDeletionService deletion;
    private final DocumentService documents;
    private final DriverFileService files;
    @Value("${server.port}") private String port;
    @Value("${HOSTNAME:local}") private String host;

    public VehicleController(VehicleRepository vehicles, VerificationRequestRepository requests, VehicleRegistrationService registration,
                             VehicleDeletionService deletion, DocumentService documents, DriverFileService files) {
        this.vehicles = vehicles;
        this.requests = requests;
        this.registration = registration;
        this.deletion = deletion;
        this.documents = documents;
        this.files = files;
    }

    @GetMapping("/hello")
    public String hello() { return "Vehicle & Driver Service OK - " + host + ":" + port; }

    /** V-S1 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VehicleResponse create(@Valid @RequestBody VehicleRequest r) {
        return VehicleResponse.from(registration.register(
                new Vehicle(CurrentUser.id(), r.brand(), r.model(), r.plate(), r.seats(), r.color())));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<VehicleResponse> all() { return vehicles.findAll().stream().map(VehicleResponse::from).toList(); }

    @GetMapping("/me")
    public List<VehicleResponse> mine() {
        return vehicles.findByDriverId(CurrentUser.id()).stream().map(VehicleResponse::from).toList();
    }

    /** V-B2 */
    @GetMapping("/me/overview")
    public DriverFileService.Overview overview() { return files.overview(CurrentUser.id()); }

    @GetMapping("/{id}")
    public VehicleResponse one(@PathVariable("id") Long id) { return VehicleResponse.from(owned(id)); }

    /** Changer la plaque ou le nombre de places remet le vehicule en attente de verification. */
    @PutMapping("/{id}")
    @Transactional
    public VehicleResponse update(@PathVariable("id") Long id, @Valid @RequestBody VehicleRequest r) {
        Vehicle v = owned(id);
        if (vehicles.existsByPlateIgnoreCaseAndIdNot(r.plate(), id)) throw new DuplicatePlateException(r.plate());
        boolean recheck = !v.getPlate().equalsIgnoreCase(r.plate()) || v.getSeats() != r.seats();
        v.setBrand(r.brand());
        v.setModel(r.model());
        v.setPlate(r.plate());
        v.setSeats(r.seats());
        v.setColor(r.color());
        if (recheck && v.getStatus() != VehicleStatus.PENDING) {
            v.setStatus(VehicleStatus.PENDING);
            requests.save(new VerificationRequest(v));
        }
        return VehicleResponse.from(vehicles.save(v));
    }

    /** V-S2 */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) { deletion.delete(id); }

    /** Le conducteur confirme l'entretien : le compteur repart pour un nouveau cycle. */
    @PostMapping("/{id}/maintenance-done")
    @Transactional
    public VehicleResponse maintained(@PathVariable("id") Long id) {
        Vehicle v = owned(id);
        v.setMaintenanceDue(false);
        return VehicleResponse.from(vehicles.save(v));
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@PathVariable("id") Long id, @RequestParam("type") DriverDocumentType type,
                                   @RequestPart("file") MultipartFile file) {
        return documents.add(id, type, file);
    }

    @GetMapping("/{id}/documents")
    public List<DocumentResponse> documents(@PathVariable("id") Long id) { return documents.list(id); }

    @GetMapping("/documents/{documentId}/file")
    public ResponseEntity<byte[]> download(@PathVariable("documentId") Long documentId) {
        var file = documents.read(documentId);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.mediaType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.name() + "\"")
                .header("X-Content-Type-Options", "nosniff").body(file.bytes());
    }

    private Vehicle owned(Long id) {
        Vehicle v = vehicles.findById(id).orElseThrow(() -> new ResourceNotFoundException(id));
        CurrentUser.requireSelfOrAdmin(v.getDriverId());
        return v;
    }
}
