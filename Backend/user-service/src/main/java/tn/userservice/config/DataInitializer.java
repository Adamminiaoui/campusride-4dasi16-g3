package tn.userservice.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.userservice.entity.Role;
import tn.userservice.entity.University;
import tn.userservice.entity.User;
import tn.userservice.repository.RoleRepository;
import tn.userservice.repository.UniversityRepository;
import tn.userservice.repository.UserRepository;

import java.util.Arrays;
import java.util.HashSet;

@Component
public class DataInitializer implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final UniversityRepository universityRepository;
    private final UserRepository userRepository;

    public DataInitializer(RoleRepository roleRepository,
                           UniversityRepository universityRepository,
                           UserRepository userRepository) {
        this.roleRepository = roleRepository;
        this.universityRepository = universityRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        // 1) Les trois rôles
        for (Role.Name name : Role.Name.values()) {
            if (roleRepository.findByName(name).isEmpty()) {
                Role role = new Role();
                role.setName(name);
                roleRepository.save(role);
            }
        }

        // 2) Quelques universités (seulement si la table est vide)
        if (universityRepository.count() == 0) {
            universityRepository.save(university("ESPRIT", "Ariana"));
            universityRepository.save(university("INSAT", "Tunis"));
            universityRepository.save(university("ENIT", "Tunis"));
        }

        // 3) Comptes de test. Leurs ids (1 a 5) sont aussi dans infra/keycloak/realm-campusride.json (attribut uid) ;
        //    les mots de passe sont uniquement dans Keycloak.
        if (userRepository.count() == 0) {
            University univ = universityRepository.findAll().get(0);
            Role passenger = roleRepository.findByName(Role.Name.PASSENGER).orElseThrow();
            Role driver = roleRepository.findByName(Role.Name.DRIVER).orElseThrow();
            Role admin = roleRepository.findByName(Role.Name.ADMIN).orElseThrow();

            userRepository.save(user("Amine", "Ben Ali", "amine@test.tn", univ, passenger));
            userRepository.save(user("Sarra", "Trabelsi", "sarra@test.tn", univ, passenger, driver));
            userRepository.save(user("Admin", "CampusRide", "admin@campusride.tn", null, admin));
            userRepository.save(user("Yassine", "Gharbi", "yassine@test.tn", univ, passenger, driver));
            userRepository.save(user("Ines", "Mejri", "ines@test.tn", univ, passenger));
        }
    }

    private University university(String name, String city) {
        University u = new University();
        u.setName(name);
        u.setCity(city);
        return u;
    }

    private User user(String firstName, String lastName, String email,
                      University university, Role... roles) {
        User u = new User();
        u.setFirstName(firstName);
        u.setLastName(lastName);
        u.setEmail(email);
        u.setStatus(User.Status.ACTIVE);
        u.setUniversity(university);
        u.setRoles(new HashSet<>(Arrays.asList(roles)));
        return u;
    }
}