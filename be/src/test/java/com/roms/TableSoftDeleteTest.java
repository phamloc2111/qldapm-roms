package com.roms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.roms.table.RestaurantTable;
import com.roms.table.TableRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class TableSoftDeleteTest extends AuthTestBase {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TableRepository repository;

    @Test
    void canRepeatedlyReuseDeletedNameWhileKeepingOldTables() throws Exception {
        UUID first = create("Reuse table");
        remove(first);
        UUID second = create("Reuse table");
        remove(second);
        UUID third = create("Reuse table");

        assertThat(third).isNotEqualTo(first).isNotEqualTo(second);
        assertThat(repository.findById(first).orElseThrow().isActive()).isFalse();
        assertThat(repository.findById(second).orElseThrow().isActive()).isFalse();
        assertThat(repository.findById(third).orElseThrow().isActive()).isTrue();
    }

    @Test
    void duplicateActiveNameReturnsConflict() throws Exception {
        create("Active table");
        mockMvc.perform(post("/api/v1/tables")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":" Active table ","capacity":4}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void updateAllowsOwnNameAndDeletedNameButRejectsOtherActiveName() throws Exception {
        UUID first = create("Update table");
        UUID second = create("Other table");
        rename(first, " Update table ", 200);
        rename(first, "Other table", 409);
        remove(second);
        rename(first, "Other table", 200);
    }

    @Test
    void databaseStillRejectsDuplicateActiveNamesWithoutServiceChecks() {
        repository.saveAndFlush(new RestaurantTable("DB unique table", 4));
        assertThatThrownBy(() -> repository.saveAndFlush(new RestaurantTable("DB unique table", 6)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID create(String name) throws Exception {
        String response = mockMvc.perform(post("/api/v1/tables")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","capacity":4}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }

    private void remove(UUID id) throws Exception {
        mockMvc.perform(delete("/api/v1/tables/{id}", id)).andExpect(status().isNoContent());
        repository.flush();
    }

    private void rename(UUID id, String name, int expectedStatus) throws Exception {
        mockMvc.perform(patch("/api/v1/tables/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","capacity":6}
                                """.formatted(name)))
                .andExpect(status().is(expectedStatus));
    }
}
