package com.keshav.ratelimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class WebControllerTest {
    @Autowired MockMvc mvc;

    @Test void homeRendersDashboard() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
           .andExpect(content().string(containsString("Rate Limiter")))
           .andExpect(content().string(containsString("Consume one token")));
    }
    @Test void formCheckStatusAndApiStillWork() throws Exception {
        mvc.perform(post("/check").param("key", "web-ui-key").param("limit", "3").param("windowSeconds", "60"))
           .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/"));
        mvc.perform(get("/").param("statusKey", "web-ui-key")).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-ui-key")));
        mvc.perform(get("/api/rate-limit/status/web-ui-key")).andExpect(status().isOk())
           .andExpect(content().string(containsString("web-ui-key")));
        mvc.perform(get("/healthz")).andExpect(status().isOk());
    }
}
