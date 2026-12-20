package tn.campusride.review.reputation;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tn.campusride.review.client.BookingClient;
import tn.campusride.review.dto.*;
import tn.campusride.review.entity.ReportStatus;
import tn.campusride.review.service.*;
import tn.campusride.review.reputation.ReputationOutbox.ReputationUpdated;
import static tn.campusride.review.reputation.ReputationChange.Reason.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:c2;MODE=MySQL;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000",
        "review.c2.start-ms=3600000"})
@ActiveProfiles({"test","c2"})
@AutoConfigureMockMvc
@Sql("/db/migration/V002__review_reputation_outbox.sql")
class ReputationOutboxIntegrationTest {
    @Autowired JdbcTemplate db;
    @Autowired TransactionTemplate tx;
    @Autowired ReviewService reviews;
    @Autowired ReportService reports;
    @Autowired ReputationService reputation;
    @Autowired ObjectMapper json;
    @Autowired MockMvc mvc;
    @MockitoBean BookingClient booking;

    @BeforeEach void reset() {
        for (String table : List.of("reports","reviews","reputations","review_reputation_outbox","review_reputation_versions")) {
            db.update("DELETE FROM " + table);
        }
        when(booking.isEligible(anyLong(), anyLong(), anyLong())).thenReturn(true);
    }

    private Long create(long ride, int rating) {
        return reviews.createReview(2L, new CreateReviewRequest(ride, 5L, rating, "C2")).getId();
    }

    private List<ReputationUpdated> events() {
        return db.query("SELECT payload FROM review_reputation_outbox WHERE user_id=5 ORDER BY reputation_version",
                (rs, n) -> {
                    try { return json.readValue(rs.getString(1), ReputationUpdated.class); }
                    catch (java.io.IOException ex) { throw new AssertionError(ex); }
                });
    }

    @Test void allFiveTransitionsAndNoOpEdits() {
        Long id = create(10, 4);
        reviews.updateReview(id, 2L, new UpdateReviewRequest(4, "Commentaire"));
        reviews.updateReview(id, 2L, new UpdateReviewRequest(5, "Correction"));
        var report = reports.createReport(id, 7L, new CreateReportRequest("Motif"));
        reports.moderateReport(report.getId(), ReportStatus.ACCEPTED);
        reviews.updateReview(id, 2L, new UpdateReviewRequest(3, "Masqué"));
        assertThat(reputation.getReputation(5L).reviewCount()).isZero();
        reviews.restoreReview(id);
        reviews.restoreReview(id);
        reviews.deleteReview(id, 2L);
        var list = events();
        assertThat(list).extracting(ReputationUpdated::reason).containsExactly(
                REVIEW_CREATED, REVIEW_UPDATED, REVIEW_HIDDEN, REVIEW_RESTORED, REVIEW_DELETED);
        assertThat(list).extracting(ReputationUpdated::reviewCount).containsExactly(1,1,0,1,0);
        assertThat(list).extracting(ReputationUpdated::oldReviewCount).containsExactly(0,1,1,0,1);
        assertThat(list).extracting(ReputationUpdated::reputationVersion).containsExactly(1L,2L,3L,4L,5L);
        assertThat(list).extracting(ReputationUpdated::eventId).doesNotHaveDuplicates();
        assertThat(list).extracting(e -> e.newAverage().intValueExact()).containsExactly(4,5,0,3,0);
        assertThat(list).extracting(e -> e.oldAverage().intValueExact()).containsExactly(0,4,5,0,3);
        list.forEach(e -> assertThat(java.time.Instant.parse(e.occurredAt())).isNotNull());
    }

    @Test void sameMeanDifferentCountAndIndependentUsers() {
        create(10, 4);
        create(11, 4);
        reviews.createReview(2L, new CreateReviewRequest(12L, 6L, 3, null));
        assertThat(events()).extracting(ReputationUpdated::reviewCount).containsExactly(1,2);
        assertThat(db.queryForObject("SELECT reputation_version FROM review_reputation_versions WHERE user_id=6",
                Long.class)).isEqualTo(1L);
    }

    @Test void deletingHiddenReviewDoesNotChangeTheMean() {
        create(10, 3);
        Long id = create(11, 4);
        var report = reports.createReport(id, 8L, new CreateReportRequest("Test"));
        reports.moderateReport(report.getId(), ReportStatus.ACCEPTED);
        reviews.deleteReview(id, 2L);
        assertThat(events()).hasSize(3);
        assertThat(events().get(2).oldAverage()).isEqualByComparingTo("3.50");
        assertThat(events().get(2).newAverage()).isEqualByComparingTo("3.00");
    }

    @Test void rollbackAlsoRollsBackVersionAndOutbox() {
        create(10, 2);
        tx.executeWithoutResult(s -> {
            create(11, 5);
            assertThat(events()).hasSize(2);
            s.setRollbackOnly();
        });
        assertThat(events()).hasSize(1);
        assertThat(reputation.getReputation(5L).averageRating()).isEqualByComparingTo("2");
        create(11, 3);
        assertThat(events().get(1).reputationVersion()).isEqualTo(2L);
    }

    @Test void onlyAdminMayRestore() throws Exception {
        Long id = create(10, 4);
        reports.moderateReport(reports.createReport(id, 8L, new CreateReportRequest("Test")).getId(), ReportStatus.ACCEPTED);
        var path = "/api/admin/reviews/{id}/restore";
        mvc.perform(put(path, id)).andExpect(status().isUnauthorized());
        mvc.perform(put(path, id).with(jwt())).andExpect(status().isForbidden());
        assertThat(events()).hasSize(2);
        mvc.perform(put(path, id).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
        assertThat(events().get(2).reason()).isEqualTo(REVIEW_RESTORED);
    }

    @Test void concurrentUpdatesFormOneVersionChain() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var a = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return create(10, 3); });
            var b = pool.submit(() -> { start.await(5, TimeUnit.SECONDS); return create(11, 4); });
            a.get(10, TimeUnit.SECONDS);
            b.get(10, TimeUnit.SECONDS);
            var list = events();
            assertThat(list).extracting(ReputationUpdated::reputationVersion).containsExactly(1L, 2L);
            assertThat(list.get(1).oldAverage()).isEqualByComparingTo(list.get(0).newAverage());
            assertThat(list.get(1).newAverage()).isEqualByComparingTo("3.50");
        } finally { pool.shutdownNow(); }
    }
}
