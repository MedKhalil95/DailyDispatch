package com.dailydispatch.dispatch;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.dailydispatch.dispatch.auth.AppUser;
import com.dailydispatch.dispatch.auth.AuthServiceClient;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Boots the whole application on an in-memory H2 database: this also proves the Flyway
 * migrations match the JPA entities (hibernate ddl-auto=validate) and that the JSP views resolve.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityRulesTest {

    @Autowired MockMvc mvc;

    @MockBean AuthServiceClient authServiceClient; // keep the test off the network

    private static RequestPostProcessor signedInAs(String username, String role) {
        AppUser user = new AppUser(username, role, username);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase()))));
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/healthz")).andExpect(status().isOk());
    }

    @Test
    void loginPageIsPublicAndRendersItsJsp() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(forwardedUrl("/WEB-INF/jsp/login.jsp"));
    }

    @Test
    void pagesRedirectAnonymousVisitorsToLogin() throws Exception {
        mvc.perform(get("/manager")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void apiAnswers401InsteadOfRedirectingForAnonymousCallers() throws Exception {
        mvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
    }

    @Test
    void anEmployeeCannotCreateTasks() throws Exception {
        mvc.perform(post("/api/tasks").with(signedInAs("hossam", AppUser.EMPLOYEE)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aManagerPostWithoutTheCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/api/tasks").with(signedInAs("manager", AppUser.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void managersGetTheirPageAndEmployeesAreKeptOut() throws Exception {
        mvc.perform(get("/manager").with(signedInAs("manager", AppUser.MANAGER)))
                .andExpect(status().isOk()).andExpect(forwardedUrl("/WEB-INF/jsp/manager.jsp"));
        mvc.perform(get("/manager").with(signedInAs("hossam", AppUser.EMPLOYEE)))
                .andExpect(status().isForbidden());
    }
}
