package tn.campusride.review.warning;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Signalement accepte : l'auteur de l'avis recoit un avertissement dans User (3 = compte desactive).
 * Reprend tout signalement accepte pas encore transmis, donc rien n'est perdu si User est arrete.
 * User ignore un reportId deja recu : deux instances peuvent envoyer le meme sans effet double.
 */
@Component
@EnableScheduling
@ConditionalOnProperty("review.warnings.enabled")
public class WarningJob {
    private static final Logger log = LoggerFactory.getLogger(WarningJob.class);
    private record Pending(long reportId, long userId, String reason) {}
    private final JdbcTemplate db;
    private final RestClient http;
    private final String userUrl;

    public WarningJob(JdbcTemplate db, RestClient.Builder http, @Value("${USER_URL:}") String userUrl) {
        this.db = db;
        this.http = http.build();
        this.userUrl = userUrl;
    }

    @Scheduled(fixedDelayString = "${review.warnings.poll-ms:5000}", initialDelayString = "${review.warnings.start-ms:10000}")
    public void send() {
        var rows = db.query("""
                SELECT r.id, v.author_id, r.reason FROM reports r JOIN reviews v ON v.id = r.review_id
                WHERE r.status = 'ACCEPTED' AND NOT EXISTS (SELECT 1 FROM review_warnings w WHERE w.report_id = r.id)
                ORDER BY r.id LIMIT 25
                """, (rs, n) -> new Pending(rs.getLong(1), rs.getLong(2), rs.getString(3)));
        for (Pending row : rows) {
            try {
                http.post().uri(userUrl + "/internal/users/{id}/warnings", row.userId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("reportId", row.reportId(), "reason", row.reason())).retrieve().toBodilessEntity();
            } catch (HttpClientErrorException.NotFound ex) {
                log.warn("Signalement {} : utilisateur {} inconnu, avertissement abandonne", row.reportId(), row.userId());
            } catch (RestClientException ex) {
                log.warn("Avertissement du signalement {} remis a plus tard ({})", row.reportId(), ex.getClass().getSimpleName());
                return;
            }
            db.update("INSERT INTO review_warnings(report_id, user_id) VALUES (?,?) ON DUPLICATE KEY UPDATE user_id=user_id",
                    row.reportId(), row.userId());
        }
    }
}
