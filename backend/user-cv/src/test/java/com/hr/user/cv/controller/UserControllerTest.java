package com.hr.user.cv.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.hr.user.cv.dto.request.RegisterUserRequest;
import com.hr.user.cv.dto.response.UserResponse;
import com.hr.user.cv.enums.UserRole;
import com.hr.user.cv.service.UserService;

class UserControllerTest {

    private static final String VALID = """
            {"userName":"bob","email":"bob@example.com","password":"Passw0rd!","role":"HR",
             "companyId":"00000000-0000-0000-0000-000000000001"}""";

    private final UserService userService = mock(UserService.class);
    private final MockMvc mockMvc;

    UserControllerTest() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new UserController(userService)).setValidator(validator).build();
    }

    @Test
    void getAllReturnsUsers() throws Exception {
        UserResponse user = new UserResponse();
        user.setId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        user.setUserName("alice");
        user.setRole(UserRole.HR);
        user.setHrVerified(false);
        when(userService.getAll()).thenReturn(List.of(user));

        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userName").value("alice"))
                .andExpect(jsonPath("$[0].role").value("HR"))
                .andExpect(jsonPath("$[0].hrVerified").value(false));
    }

    @Test
    void createReturns201() throws Exception {
        UserResponse response = new UserResponse();
        response.setId(UUID.fromString("00000000-0000-0000-0000-000000000007"));
        response.setUserName("bob");
        when(userService.save(any(RegisterUserRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/users").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userName").value("bob"));
    }

    @Test
    void registerRejectsBadEmailWeakPasswordAndLongUsername() throws Exception {
        String[] bodies = {
                VALID.replace("bob@example.com", "khong-phai-email"),
                VALID.replace("Passw0rd!", "1"),
                VALID.replace("Passw0rd!", "abcdefghij"),
                VALID.replace("\"bob\"", "\"" + "a".repeat(300) + "\""),
                VALID.replace("\"bob\"", "\"co khoang trang\"")};
        for (String body : bodies) {
            mockMvc.perform(post("/api/v1/users/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verify(userService, never()).register(any());
    }
}
