package org.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class InventoryControllerTests {

    static {
        BackendApplication.loadDotenv();
    }

    @Autowired
    private WebApplicationContext context;

    @Test
    void testInventoryEndpoints() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

        // 1. Get all inventory items
        mockMvc.perform(get("/api/inventory/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].itemName").isNotEmpty())
                .andExpect(jsonPath("$[0].stockQuantity").isNumber())
                .andExpect(jsonPath("$[0].reorderLevel").isNumber());

        // 2. Restock item #1 (Beef sirloin) with +1.5kg
        mockMvc.perform(post("/api/inventory/items/1/restock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": 1.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
