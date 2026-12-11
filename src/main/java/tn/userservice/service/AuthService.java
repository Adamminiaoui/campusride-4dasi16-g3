package tn.userservice.service;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.userservice.dto.*;
import tn.userservice.entity.Role;
import tn.userservice.entity.University;
import tn.userservice.entity.User;
import tn.userservice.exception.ApiException;
import tn.userservice.repository.RoleRepository;
import tn.userservice.repository.UniversityRepository;
import tn.userservice.repository.UserRepository;
import tn.userservice.security.JwtService;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UniversityRepository universityRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       UniversityRepository universityRepository,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.universityRepository = universityRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Cet email est déjà utilisé");
        }
        University university = universityRepository.findById(request.universityId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST,
                        "Université inexistante : " + request.universityId()));
        Role passenger = roleRepository.findByName(Role.Name.PASSENGER)
                .orElseThrow(() -> new IllegalStateException("Rôle PASSENGER absent de la base"));

        User user = new User();
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setEmail(email);
        user.setPhone(request.phone());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setStatus(User.Status.ACTIVE);
        user.setUniversity(university);
        user.setRoles(new HashSet<>(Set.of(passenger)));
        user = userRepository.save(user);

        return new RegisterResponse(user.getId(), user.getFirstName(), user.getLastName(),
                user.getEmail(), roleNames(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.email().trim().toLowerCase())
                .orElseThrow(this::badCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw badCredentials();
        }
        if (user.getStatus() != User.Status.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Compte désactivé");
        }
        List<String> roles = roleNames(user);
        return new AuthResponse(jwtService.generateToken(user, roles), user.getId(), roles);
    }

    private ApiException badCredentials() {
        // même message pour "email inconnu" et "mauvais mot de passe" : on ne révèle rien
        return new ApiException(HttpStatus.UNAUTHORIZED, "Email ou mot de passe incorrect");
    }

    private List<String> roleNames(User user) {
        return user.getRoles().stream().map(r -> r.getName().name()).sorted().toList();
    }
}