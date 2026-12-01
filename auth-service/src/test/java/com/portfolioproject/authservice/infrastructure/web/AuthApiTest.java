package com.portfolioproject.authservice.infrastructure.web;

import com.jayway.jsonpath.JsonPath;
import com.portfolioproject.authservice.TestcontainersConfig;
import com.portfolioproject.authservice.domain.aggregates.UserAggregate;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Password;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.RoleType;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Username;
import com.portfolioproject.authservice.infrastructure.seeder.AdminSeeder;
import com.portfolioproject.authservice.infrastructure.config.RsaKeyConfig;
import com.portfolioproject.authservice.infrastructure.repositories.SpringDataSecurityUserRepository;
import com.portfolioproject.authservice.infrastructure.services.JwtTokenIssuer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Whole app + real Postgres (Testcontainers), requests go through the real security filter chain.
//
// Contract (what you implement):
//   POST /api/v1/auth/login   public            {"username","password"}          -> 200 {"accessToken","expInSec"}
//   POST /api/v1/auth/users   admin:manage-users {"username","password","role"}  -> 201 {"id","username",...}
//   GET  /.well-known/jwks.json public           -> {"keys":[ one RSA public key, no private "d" ]}
//   Errors are ProblemDetail (application/problem+json) with an extra "code" property:
//     Auth.Credentials.BadCredentials -> 401, Auth.Username.Exists -> 409, Auth.Username.Invalid / Auth.Password.Invalid / Auth.Role.Required -> 400
//   Resource server reads authorities from the "permissions" claim with NO prefix (hasAuthority("admin:manage-users")).
//   infrastructure.seeder.AdminSeeder implements ApplicationRunner: creates the admin from admin.username / admin.password
//   only if no ADMIN exists (application.yml: admin.username: ${ADMIN_USERNAME}, admin.password: ${ADMIN_PASSWORD}).
//
// The context (and its database) is shared by all tests here, so each test uses its own usernames.
@SpringBootTest(properties = {"admin.username=admin01", "admin.password=admin-pass-123"})
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class AuthApiTest {

    private static final String ADMIN = "admin01";
    private static final String ADMIN_PASS = "admin-pass-123";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AdminSeeder seeder;

    @Autowired
    private SpringDataSecurityUserRepository users;

    // ---------- helpers ----------

    private ResultActions login(String username, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s"}""".formatted(username, password)));
    }

    private String tokenOf(String username, String password) throws Exception {
        String body = login(username, password).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private ResultActions createUser(String bearer, String username, String password, String role) throws Exception {
        var request = post("/api/v1/auth/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"username":"%s","password":"%s","role":"%s"}""".formatted(username, password, role));
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        return mvc.perform(request);
    }

    private long adminCount() {
        return users.findAll().stream().filter(u -> u.getRoles().contains(RoleType.ADMIN)).count();
    }

    // ---------- login ----------

    @Test
    void seededAdmin_canLogin_gets900sToken() throws Exception {
        login(ADMIN, ADMIN_PASS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expInSec").value(900));
    }

    @Test
    void wrongPassword_401_problemDetailsWithCode() throws Exception {
        login(ADMIN, "wrong-pass-1")
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("Auth.Credentials.BadCredentials"));
    }

    @Test
    void unknownUser_401_sameBodyAsWrongPassword() throws Exception {
        String wrongPass = login(ADMIN, "wrong-pass-1").andReturn().getResponse().getContentAsString();
        String unknown = login("nobody01", "wrong-pass-1").andReturn().getResponse().getContentAsString();

        assertThat(unknown).isEqualTo(wrongPass);
    }

    // ---------- admin seed ----------

    @Test
    void seeder_runTwice_keepsOneAdmin() throws Exception {
        seeder.run(new DefaultApplicationArguments());

        assertThat(adminCount()).isEqualTo(1);
    }

    // ---------- create staff ----------

    @Test
    void admin_createsWaiter_201_thenWaiterLogsIn_200() throws Exception {
        String admin = tokenOf(ADMIN, ADMIN_PASS);

        createUser(admin, "waiter01", "secret123", "WAITER")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.username").value("waiter01"));

        login("WAITER01", "secret123").andExpect(status().isOk());
    }

    @Test
    void duplicateUsername_409_withCode() throws Exception {
        String admin = tokenOf(ADMIN, ADMIN_PASS);
        createUser(admin, "dupe0001", "secret123", "WAITER").andExpect(status().isCreated());

        createUser(admin, "DUPE0001", "secret123", "WAITER")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Auth.Username.Exists"));
    }

    @Test
    void invalidUsername_400_withCode() throws Exception {
        String admin = tokenOf(ADMIN, ADMIN_PASS);

        createUser(admin, "ab", "secret123", "WAITER")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("Auth.Username.Invalid"));
    }

    // ---------- authorization ----------

    @Test
    void noToken_onUsers_401() throws Exception {
        createUser(null, "nobody02", "secret123", "WAITER").andExpect(status().isUnauthorized());
    }

    @Test
    void waiterToken_onUsers_403() throws Exception {
        String admin = tokenOf(ADMIN, ADMIN_PASS);
        createUser(admin, "waiter02", "secret123", "WAITER").andExpect(status().isCreated());
        String waiter = tokenOf("waiter02", "secret123");

        createUser(waiter, "waiter03", "secret123", "WAITER").andExpect(status().isForbidden());
    }

    @Test
    void tokenFromOtherKey_onUsers_401() throws Exception {
        // a perfectly shaped admin token, but signed by a key this service never saw
        UserAggregate fakeAdmin = UserAggregate.create(
                Username.create(ADMIN).getValue(), Password.fromHash("x"), RoleType.ADMIN);
        String forged = new JwtTokenIssuer(new RsaKeyConfig().keyPair()).issue(fakeAdmin).accessToken();

        createUser(forged, "forged01", "secret123", "WAITER").andExpect(status().isUnauthorized());
    }

    // ---------- JWKS ----------

    @Test
    void jwks_returnsOneRsaPublicKey_withoutPrivatePart() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys.length()").value(1))
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].n").isNotEmpty())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    // ---------- review fixes ----------

    @Test
    void errorPage_isNotBehindAuth() throws Exception {
        // A real server forwards bad JSON (400) to /error; MockMvc does not, so we call /error directly.
        // If /error needs a token, an anonymous client sees 401 instead of the real 400.
        mvc.perform(get("/error"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isNotEqualTo(401));
    }

    @Test
    void staleBearerHeader_onLogin_stillLogsIn() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .header("Authorization", "Bearer token-from-before-a-restart")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}""".formatted(ADMIN, ADMIN_PASS)))
                .andExpect(status().isOk());
    }
}
