package com.example.ratelimiter.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Starts the whole app with the real application.yml, where /login allows 5 requests a minute. */
@SpringBootTest
@AutoConfigureMockMvc
class RateLimitApiTests {

    @Autowired
    private MockMvc mvc;

    private ResultActions check(String tenant, String user, String path) throws Exception {
        return mvc.perform(post("/api/v1/rate-limit/check").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tenantId":"%s","userId":"%s","path":"%s"}""".formatted(tenant, user, path)));
    }

    @Test
    void returns200UntilTheLimitThen429WithRetryAfter() throws Exception {
        for (int i = 0; i < 5; i++) {
            check("acme", "ana", "/login").andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(true));
        }
        check("acme", "ana", "/login")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void rejectsABlankUser() throws Exception {
        check("acme", "", "/login").andExpect(status().isBadRequest());
    }
}
