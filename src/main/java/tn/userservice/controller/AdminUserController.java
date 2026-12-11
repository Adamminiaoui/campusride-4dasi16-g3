package tn.userservice.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.userservice.dto.DriverFileResponse;
import tn.userservice.service.DriverFileService;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final DriverFileService driverFileService;

    public AdminUserController(DriverFileService driverFileService) {
        this.driverFileService = driverFileService;
    }

    @GetMapping("/{id}/driver-file")
    public DriverFileResponse driverFile(@PathVariable Long id) {
        return driverFileService.getDriverFile(id);
    }
}