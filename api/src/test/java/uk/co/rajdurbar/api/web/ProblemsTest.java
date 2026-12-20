package uk.co.rajdurbar.api.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ProblemsTest {

    @Test
    void filtersWriteTheSameShapeAsControllers() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/bookings");
        MockHttpServletResponse response = new MockHttpServletResponse();

        Problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "too-many-requests", "Too many requests",
                "Say \"hi\"\\n\u0001");

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        JsonNode body = JsonMapper.builder().build().readTree(response.getContentAsString());
        assertThat(body.get("type").asString()).isEqualTo("https://rajdurbar.co.uk/problems/too-many-requests");
        assertThat(body.get("title").asString()).isEqualTo("Too many requests");
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("detail").asString()).isEqualTo("Say \"hi\"\\n\u0001");
        assertThat(body.get("instance").asString()).isEqualTo("/api/bookings");
        assertThat(body.get("message").asString()).isEqualTo(body.get("detail").asString());
    }
}
