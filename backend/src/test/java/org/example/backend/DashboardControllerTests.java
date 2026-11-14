package org.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class DashboardControllerTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private WebApplicationContext context;

    @Test
    void testDashboardEndpoints() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

        // 1. Revenue
        mockMvc.perform(get("/api/dashboard/revenue?days=7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // 2. Bestsellers
        mockMvc.perform(get("/api/dashboard/bestsellers?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].name").isNotEmpty())
                .andExpect(jsonPath("$[0].unitsSold").isNumber());

        // 3. Ratings
        mockMvc.perform(get("/api/dashboard/ratings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].dishName").isNotEmpty())
                .andExpect(jsonPath("$[0].avgRating").isNumber());
    }
}
