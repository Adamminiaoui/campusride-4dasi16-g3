package tn.userservice.controller;

import java.util.List;
import jakarta.validation.Valid;
import tn.userservice.dto.*;
import tn.userservice.service.AccountService;
import org.springframework.web.bind.annotation.*;
import tn.userservice.dto.DriverRoleResponse;
import tn.userservice.dto.InternalUserResponse;
import tn.userservice.service.UserService;

@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final UserService userService;
    private final AccountService accounts;

    public InternalUserController(UserService userService, AccountService accounts) {
        this.accounts = accounts;
        this.userService = userService;
    }

    @GetMapping("/{id}")
    public InternalUserResponse getUser(@PathVariable Long id) {
        return userService.getInternalUser(id);
    }

    @PutMapping("/{id}/driver-role")
    public DriverRoleResponse addDriverRole(@PathVariable Long id) {
        return userService.addDriverRole(id);
    }

    @GetMapping("/{id}/contact")
    public ContactResponse contact(@PathVariable("id") Long id) { return userService.getContact(id); }

    @GetMapping(params = "universityId")
    public List<InternalUserResponse> byUniversity(@RequestParam("universityId") Long universityId) {
        return userService.findByUniversity(universityId);
    }

    /** Appele par Review quand un signalement est accepte ; rejouable avec le meme reportId. */
    @PostMapping("/{id}/warnings")
    public WarningResponse warn(@PathVariable("id") Long id, @Valid @RequestBody WarningRequest request) {
        return accounts.warn(id, request.reportId(), request.reason());
    }
}
