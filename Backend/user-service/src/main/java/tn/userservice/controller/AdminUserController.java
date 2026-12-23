package tn.userservice.controller;

import jakarta.validation.Valid;
import tn.userservice.dto.*;
import org.springframework.web.bind.annotation.*;
import tn.userservice.service.AccountService;
import tn.userservice.service.UserService;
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
    private final UserService users;
    private final AccountService accounts;
    private final PaymentProfileService paymentProfileService;

    public AdminUserController(DriverFileService driverFileService,
                               PaymentProfileService paymentProfileService, UserService users, AccountService accounts) {
        this.users = users;
        this.accounts = accounts;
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

    @GetMapping
    public java.util.List<UserSummaryResponse> all() { return users.findAll(); }

    /** U-A2 : desactive ou reactive un compte et publie l'evenement. */
    @PutMapping("/{id}/status")
    public UserSummaryResponse status(@PathVariable("id") Long id, @Valid @RequestBody StatusRequest request) {
        accounts.setStatus(id, request.status());
        return users.getSummary(id);
    }
}
