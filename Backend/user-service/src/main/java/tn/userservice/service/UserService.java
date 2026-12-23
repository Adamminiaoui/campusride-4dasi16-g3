package tn.userservice.service;

import tn.userservice.dto.UserSummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.userservice.dto.ContactResponse;
import tn.userservice.dto.DriverRoleResponse;
import tn.userservice.dto.InternalUserResponse;
import tn.userservice.entity.Role;
import tn.userservice.entity.User;
import tn.userservice.exception.ApiException;
import tn.userservice.exception.UserNotFoundException;
import tn.userservice.repository.RoleRepository;
import tn.userservice.repository.UserRepository;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    public UserService(UserRepository userRepository, RoleRepository roleRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
    }

    @Transactional(readOnly = true)
    public InternalUserResponse getInternalUser(Long id) {
        return toInternal(findUser(id));
    }

    @Transactional(readOnly = true)
    public ContactResponse getContact(Long id) {
        User u = findUser(id);
        return new ContactResponse(u.getId(), u.getFirstName() + " " + u.getLastName(),
                u.getEmail(), u.getStatus().name());
    }

    @Transactional
    public DriverRoleResponse addDriverRole(Long id) {
        User user = findUser(id);
        if (user.getStatus() != User.Status.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "Compte désactivé");
        }
        Role driver = roleRepository.findByName(Role.Name.DRIVER)
                .orElseThrow(() -> new IllegalStateException("Rôle DRIVER absent de la base"));
        if (user.getRoles().add(driver)) user.setIdentityPending(true);   // rejouable ; Keycloak est mis a jour ensuite
        return new DriverRoleResponse(user.getId(), roleNames(user));
    }

    private User findUser(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    private InternalUserResponse toInternal(User user) {
        Long universityId = user.getUniversity() != null ? user.getUniversity().getId() : null;
        return new InternalUserResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getStatus().name(), roleNames(user), universityId);
    }

    private List<String> roleNames(User user) {
        return user.getRoles().stream().map(r -> r.getName().name()).sorted().toList();
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse getSummary(Long id) { return toSummary(findUser(id)); }

    @Transactional(readOnly = true)
    public List<UserSummaryResponse> findAll() { return userRepository.findAll().stream().map(this::toSummary).toList(); }

    @Transactional(readOnly = true)
    public List<InternalUserResponse> findByUniversity(Long universityId) {
        return userRepository.findByUniversityId(universityId).stream().map(this::toInternal).toList();
    }

    private UserSummaryResponse toSummary(User u) {
        return new UserSummaryResponse(u.getId(), u.getFirstName(), u.getLastName(), u.getEmail(), u.getStatus().name(),
                roleNames(u), u.getUniversity() == null ? null : u.getUniversity().getName());
    }
}
