package tn.userservice.identity;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tn.userservice.entity.User;
import tn.userservice.repository.UserRepository;

/** Reporte dans Keycloak les statuts et roles changes en base ; reessaie tant que Keycloak est indisponible. */
@Component
public class IdentitySync {
    private static final Logger log = LoggerFactory.getLogger(IdentitySync.class);
    private record Pending(Long id, String email, boolean active, List<String> roles, long version) {}
    private final UserRepository users;
    private final KeycloakClient keycloak;
    private final TransactionTemplate tx;

    public IdentitySync(UserRepository users, KeycloakClient keycloak, TransactionTemplate tx) {
        this.users = users;
        this.keycloak = keycloak;
        this.tx = tx;
    }

    @Scheduled(fixedDelayString = "${keycloak.sync-ms:2000}", initialDelayString = "${keycloak.sync-start-ms:5000}")
    public void run() {
        List<Pending> pending = tx.execute(s -> users.findByIdentityPendingTrue().stream().map(IdentitySync::snapshot).toList());
        pending.forEach(this::apply);
    }

    /** Avant une connexion : un role tout juste accorde doit deja etre dans le jeton, sans attendre le passage suivant. */
    public void syncBeforeLogin(String email) {
        List<Pending> pending = tx.execute(s -> users.findByEmailAndIdentityPendingTrue(email).stream().map(IdentitySync::snapshot).toList());
        pending.forEach(this::apply);
    }

    private void apply(Pending user) {
        try {
            keycloak.sync(user.email(), user.active(), user.roles());   // hors transaction
            tx.executeWithoutResult(s -> users.findForUpdate(user.id()).ifPresent(current -> {
                // Change entre-temps : on garde le drapeau pour un nouveau passage.
                if (snapshot(current).equals(user)) current.setIdentityPending(false);
            }));
        } catch (RuntimeException ex) {
            log.warn("Compte {} pas encore synchronise avec Keycloak : {}", user.id(), ex.getMessage());
        }
    }

    private static Pending snapshot(User user) {
        return new Pending(user.getId(), user.getEmail(), user.getStatus() == User.Status.ACTIVE,
                user.getRoles().stream().map(r -> r.getName().name()).sorted().toList(), user.getAccountVersion());
    }
}
