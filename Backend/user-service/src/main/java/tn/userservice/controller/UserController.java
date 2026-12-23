package tn.userservice.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import tn.campusride.common.security.CurrentUser;
import tn.userservice.dto.*;
import tn.userservice.service.*;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService users;
    private final AccountService accounts;
    private final ProfileService profiles;

    public UserController(UserService users, AccountService accounts, ProfileService profiles) {
        this.users = users;
        this.accounts = accounts;
        this.profiles = profiles;
    }

    @GetMapping("/me")
    public UserSummaryResponse me() { return users.getSummary(CurrentUser.id()); }

    /** U-B2 */
    @GetMapping("/me/dashboard")
    public DashboardResponse dashboard() { return profiles.dashboard(CurrentUser.id()); }

    /** U-B1 */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close() { accounts.close(CurrentUser.id()); }

    /** U-S1 */
    @GetMapping("/{id}/trust-profile")
    public TrustProfileResponse trust(@PathVariable("id") Long id) { return profiles.trust(id); }
}
