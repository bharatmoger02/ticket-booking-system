package com.bharat.ticketbook.auth;

import com.bharat.ticketbook.IntegrationTest;
import com.bharat.ticketbook.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class RegistrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;

    private ResultActions register(String json) throws Exception {
        return mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void registersCustomerAndNeverReturnsPassword() throws Exception {
        register("""
                {"name": "Test User", "email": "  Test@Example.com ", "password": "secret123"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.email").value("Test@Example.com"))   // trimmed
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String storedHash = userRepository.findByEmail("test@example.com").orElseThrow().getPasswordHash();
        assertThat(storedHash).startsWith("{bcrypt}").doesNotContain("secret123");
    }

    @Test
    void duplicateEmailInAnyCaseIs409() throws Exception {
        register("""
                {"name": "First", "email": "Test@Example.com", "password": "secret123"}
                """).andExpect(status().isCreated());

        register("""
                {"name": "Second", "email": "test@example.com", "password": "secret123"}
                """)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Email is already registered"));
    }

    @Test
    void invalidInputIs400WithFieldErrors() throws Exception {
        register("""
                {"name": "", "email": "not-an-email", "password": "short", "phone": "12345"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.phone").exists());
    }

    @Test
    void blankPhoneIsStoredAsNull() throws Exception {
        register("""
                {"name": "Test User", "email": "a@example.com", "password": "secret123", "phone": "   "}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(nullValue()));
    }

    @Test
    void clientCannotChooseTheirRole() throws Exception {
        register("""
                {"name": "Sneaky", "email": "b@example.com", "password": "secret123", "role": "ADMIN"}
                """)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }
}