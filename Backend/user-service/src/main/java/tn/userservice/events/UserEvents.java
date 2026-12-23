package tn.userservice.events;

import java.util.Map;
import org.springframework.stereotype.Component;
import tn.campusride.common.events.EventPublisher;
import tn.userservice.entity.User;

/** Evenements publies par User. Aucun nom ni email : seulement les identifiants necessaires. */
@Component
public class UserEvents {
    private final EventPublisher publisher;
    public UserEvents(EventPublisher publisher) { this.publisher = publisher; }

    /** U-A1 */
    public void registered(User user) {
        publisher.publish("UserRegistered", "user.registered.v1", Map.of("userId", user.getId(),
                "universityId", user.getUniversity().getId(), "status", user.getStatus().name()));
    }

    /** U-A2 */
    public void statusChanged(User user) {
        boolean disabled = user.getStatus() == User.Status.DISABLED;
        publisher.publish(disabled ? "UserDisabled" : "UserReactivated",
                disabled ? "user.disabled.v1" : "user.reactivated.v1",
                Map.of("userId", user.getId(), "accountVersion", user.getAccountVersion(), "status", user.getStatus().name()));
    }
}
