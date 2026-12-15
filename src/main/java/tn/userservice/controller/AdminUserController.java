package tn.userservice.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.userservice.dto.DriverFileResponse;
import tn.userservice.dto.PaymentProfileResponse;
import tn.userservice.service.DriverFileService;
import tn.userservice.service.PaymentProfileService;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final DriverFileService driverFileService;
    private final PaymentProfileService paymentProfileService;

    public AdminUserController(DriverFileService driverFileService,
                               PaymentProfileService paymentProfileService) {
        this.driverFileService = driverFileService;
        this.paymentProfileService = paymentProfileService;
    }

    @GetMapping("/{id}/driver-file")
    public DriverFileResponse driverFile(@PathVariable Long id) {
        return driverFileService.getDriverFile(id);
    }

    @GetMapping("/{id}/payment-profile")
    public PaymentProfileResponse paymentProfile(@PathVariable Long id) {
        return paymentProfileService.getPaymentProfile(id);
    }
}