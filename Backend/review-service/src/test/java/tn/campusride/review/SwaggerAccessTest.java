package tn.campusride.review;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SwaggerAccessTest {
    abstract static class AccessChecks {
        @Autowired MockMvc mvc;

        @Test void documentationIsAccessibleWithoutToken() throws Exception {
            mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.openapi").exists())
                    .andExpect(jsonPath("$.paths['/api/reviews']").exists());
            mvc.perform(get("/v3/api-docs/swagger-config")).andExpect(status().isOk());
            mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
            mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
            mvc.perform(get("/swagger-ui/swagger-ui.css")).andExpect(status().isOk());
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    class Normal extends AccessChecks {
        @Test void administrationStillRequiresAuthentication() throws Exception {
            mvc.perform(get("/api/admin/reports")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @ActiveProfiles({"demo", "test"})
    class Demo extends AccessChecks {
        @Test void administrationRemainsClosed() throws Exception {
            mvc.perform(get("/api/admin/reports")).andExpect(status().isForbidden());
        }
    }
}
