package com.example.sampleapplication.filter;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for CorrelationIdFilter to verify correlation ID handling.
 */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class CorrelationIdFilterTest {

    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void whenCorrelationIdProvided_itIsEchoedInResponse() throws Exception {
        String providedId = "test-correlation-id-12345";

        mockMvc.perform(get("/actuator/health")
                        .header(CORRELATION_ID_HEADER, providedId))
                .andExpect(status().isOk())
                .andExpect(header().string(CORRELATION_ID_HEADER, providedId));
    }

    @Test
    void whenCorrelationIdMissing_uuidIsGeneratedInResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists(CORRELATION_ID_HEADER))
                .andReturn();

        String correlationId = result.getResponse().getHeader(CORRELATION_ID_HEADER);
        assertThat(correlationId).isNotNull();
        // Verify it's a valid UUID format
        assertThat(correlationId).matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void whenCorrelationIdIsBlank_uuidIsGeneratedInResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health")
                        .header(CORRELATION_ID_HEADER, "   "))
                .andExpect(status().isOk())
                .andExpect(header().exists(CORRELATION_ID_HEADER))
                .andReturn();

        String correlationId = result.getResponse().getHeader(CORRELATION_ID_HEADER);
        assertThat(correlationId).isNotNull();
        assertThat(correlationId).doesNotContain("   ");
        // Verify it's a valid UUID format
        assertThat(correlationId).matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void whenCorrelationIdIsEmpty_uuidIsGeneratedInResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/actuator/health")
                        .header(CORRELATION_ID_HEADER, ""))
                .andExpect(status().isOk())
                .andExpect(header().exists(CORRELATION_ID_HEADER))
                .andReturn();

        String correlationId = result.getResponse().getHeader(CORRELATION_ID_HEADER);
        assertThat(correlationId).isNotNull();
        assertThat(correlationId).isNotEmpty();
        // Verify it's a valid UUID format
        assertThat(correlationId).matches(
                "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }
}
