package tn.campusride.review.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tn.campusride.review.dto.DriverReliability;
import tn.campusride.review.service.DriverReliabilityService;

@RestController
public class DriverReliabilityController {
    private final DriverReliabilityService service;

    public DriverReliabilityController(DriverReliabilityService service) {
        this.service = service;
    }

    @GetMapping("/api/admin/drivers/{driverId}/reliability")
    public ResponseEntity<DriverReliability> get(@PathVariable("driverId") long driverId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.evaluate(driverId));
    }
}
