package tn.userservice.controller;

import org.springframework.web.bind.annotation.*;
import tn.userservice.dto.DriverRoleResponse;
import tn.userservice.dto.InternalUserResponse;
import tn.userservice.service.UserService;

@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final UserService userService;

    public InternalUserController(UserService userService) {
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
}