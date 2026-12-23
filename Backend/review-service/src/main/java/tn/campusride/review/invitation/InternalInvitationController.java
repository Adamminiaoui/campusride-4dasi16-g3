package tn.campusride.review.invitation;

import java.time.Clock;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Invitations encore ouvertes d'un auteur, pour le tableau de bord de User. En-tete X-Internal-Key obligatoire. */
@RestController
@Profile("c1 & !demo")
@RequestMapping("/internal/reviews/invitations")
public class InternalInvitationController {
    public record OpenInvitation(String invitationId) {}
    private final JdbcTemplate db;
    private final Clock clock;

    public InternalInvitationController(JdbcTemplate db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    @GetMapping
    public List<OpenInvitation> open(@RequestParam("authorId") long authorId) {
        return db.query("SELECT id FROM review_invitations WHERE author_id=? AND status='PENDING' AND expires_ms > ?",
                (rs, n) -> new OpenInvitation(rs.getString(1)), authorId, clock.millis());
    }
}
