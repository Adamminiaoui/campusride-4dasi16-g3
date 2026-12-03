package tn.campusride.ride.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.campusride.ride.dto.CityRequest;
import tn.campusride.ride.dto.CityResponse;
import tn.campusride.ride.service.CityCrudService;

@Profile("crud")
@RestController
@RequestMapping("/dev/cities")
@Tag(name = "Villes (CRUD local)", description = "Gestion de la table de reference cities")
public class CityCrudController {
    private final CityCrudService service;
    public CityCrudController(CityCrudService service) { this.service = service; }

    @Operation(summary = "Lister toutes les villes (triees par nom)")
    @ApiResponse(responseCode = "200", description = "Liste des villes")
    @GetMapping
    public List<CityResponse> list() { return service.listCities(); }

    @Operation(summary = "Recuperer une ville par son id")
    @ApiResponse(responseCode = "200", description = "Ville trouvee")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @GetMapping("/{id}")
    public CityResponse get(@PathVariable("id") Long id) { return service.getCity(id); }

    @Operation(summary = "Ajouter une ville")
    @ApiResponse(responseCode = "201", description = "Ville creee")
    @ApiResponse(responseCode = "400", description = "Champ vide ou trop long")
    @ApiResponse(responseCode = "409", description = "Une ville avec ce nom existe deja")
    @PostMapping
    public ResponseEntity<CityResponse> create(@Valid @RequestBody CityRequest request) {
        CityResponse city = service.createCity(request);
        return ResponseEntity.created(URI.create("/dev/cities/" + city.id())).body(city);
    }

    @Operation(summary = "Modifier une ville")
    @ApiResponse(responseCode = "200", description = "Ville modifiee")
    @ApiResponse(responseCode = "400", description = "Champ vide ou trop long")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @ApiResponse(responseCode = "409", description = "Une autre ville porte deja ce nom")
    @PutMapping("/{id}")
    public CityResponse update(@PathVariable("id") Long id, @Valid @RequestBody CityRequest request) {
        return service.updateCity(id, request);
    }

    @Operation(summary = "Supprimer une ville")
    @ApiResponse(responseCode = "204", description = "Ville supprimee")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") Long id) {
        service.deleteCity(id);
        return ResponseEntity.noContent().build();
    }
}