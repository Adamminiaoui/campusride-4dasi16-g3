package tn.campusride.review;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tn.campusride.review.service.ReportPriority;
import static org.assertj.core.api.Assertions.assertThat;

class ReportPriorityTest {
    @ParameterizedTest
    @CsvSource({"Autre,0,LOW", "Autre,1,MEDIUM", "Autre,2,HIGH", "Insultes,0,MEDIUM",
            "Spam,1,HIGH", "HARCÈLEMENT,0,HIGH", "Menace grave,0,HIGH", "injustice,0,LOW"})
    void classifies(String reason, long confirmed, ReportPriority expected) {
        assertThat(ReportPriority.calculate(reason, confirmed)).isEqualTo(expected);
    }
}
