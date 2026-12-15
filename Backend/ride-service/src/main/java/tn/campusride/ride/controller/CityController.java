package tn.campusride.ride.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.campusride.ride.dto.CityResponse;
import tn.campusride.ride.service.CityCrudService;

/**
 * Lecture publique des villes (via la Gateway, /api/cities/**), sans jeton : le frontend en a besoin
 * pour remplir les listes depart / destination. La gestion (ajout, modification) reste sur /dev/cities, en local.
 */
@Profile("crud")
@RestController
@RequestMapping("/api/cities")
@Tag(name = "Villes", description = "Liste des villes de reference (lecture seule, via la Gateway)")
public class CityController {
    private final CityCrudService service;

    public CityController(CityCrudService service) { this.service = service; }

    @Operation(summary = "Lister les villes (triees par nom)")
    @ApiResponse(responseCode = "200", description = "Liste des villes")
    @GetMapping
    public List<CityResponse> list() { return service.listCities(); }

    @Operation(summary = "Recuperer une ville par son id")
    @ApiResponse(responseCode = "200", description = "Ville trouvee")
    @ApiResponse(responseCode = "404", description = "Ville introuvable")
    @GetMapping("/{id}")
    public CityResponse get(@PathVariable("id") Long id) { return service.getCity(id); }
}
