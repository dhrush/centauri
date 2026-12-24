package com.centauri.securemessage.auth;

import com.centauri.securemessage.MessageRepository;
import com.centauri.securemessage.SeedLoader;
import com.centauri.securemessage.UserRepository;
import com.centauri.securemessage.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import(AuthTest.TestBeans.class)
class AuthTest {
    private static final String BOB = "bob@riverside.direct.example";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired MessageRepository messages;
    @Autowired SeedLoader loader;
    @Autowired MutableClock clock;

    @BeforeEach
    void reseed() throws Exception {
        messages.deleteAll();
        users.deleteAll();
        loader.run();
        clock.now = Instant.parse("2026-12-24T12:00:00Z");
    }

    @Test
    void issuesATokenThatIdentifiesTheUser() throws Exception {
        String token = token("  BOB@Riverside.direct.example ", "Passw0rd!1");

        whoAmI(token).andExpect(status().isOk()).andExpect(content().string("u-1"));
    }

    @Test
    void everyRejectedLoginLooksTheSame() throws Exception {
        String wrongPassword = rejected(BOB, "wrong");
        String unknownAddress = rejected("nobody@riverside.direct.example", "Passw0rd!1");
        String deactivated = rejected("carol@riverside.direct.example", "Passw0rd!2");

        assertThat(unknownAddress).isEqualTo(wrongPassword);
        assertThat(deactivated).isEqualTo(wrongPassword);
    }

    @Test
    void aTokenStopsWorkingWhenItsUserIsDeactivated() throws Exception {
        String token = token(BOB, "Passw0rd!1");
        whoAmI(token).andExpect(status().isOk());

        var bob = users.findByAddress(BOB).orElseThrow();
        bob.setStatus(UserStatus.INACTIVE);
        users.save(bob);

        whoAmI(token).andExpect(status().isUnauthorized());
    }

    @Test
    void tokensExpireAfterAnHour() throws Exception {
        String token = token(BOB, "Passw0rd!1");

        clock.now = clock.now.plus(Duration.ofHours(1)).minusSeconds(1);
        whoAmI(token).andExpect(status().isOk());

        clock.now = clock.now.plusSeconds(2);
        whoAmI(token).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsMissingAndTamperedTokens() throws Exception {
        String token = token(BOB, "Passw0rd!1");
        String[] parts = token.split("\\.");
        String otherPayload = token(("erin@lakeside.direct.example"), "Passw0rd!3").split("\\.")[1];

        mvc.perform(get("/test/whoami")).andExpect(status().isUnauthorized());
        whoAmI(parts[0] + "." + otherPayload + "." + parts[2]).andExpect(status().isUnauthorized());
    }

    @Test
    void reportsInvalidInputByFieldWithoutEchoingOrLoggingIt(CapturedOutput output) throws Exception {
        String longPassword = "Secret-value-".repeat(10);
        login(json("", longPassword))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.address").exists())
                .andExpect(jsonPath("$.fields.password").exists());
        login("{\"address\":\"a\",\"password\":Secret-unquoted}")
                .andExpect(status().isBadRequest());
        String token = token(BOB, "Passw0rd!1");

        assertThat(output).doesNotContain("Secret-", "Passw0rd", token, "Using generated security password");
    }

    @Test
    void allowsOnlyTheFrontendOrigin() throws Exception {
        preflight("http://localhost:5173")
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
        preflight("http://evil.example")
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    private ResultActions preflight(String origin) throws Exception {
        return mvc.perform(options("/auth/login")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"));
    }

    private String json(String address, String password) throws Exception {
        return mapper.writeValueAsString(Map.of("address", address, "password", password));
    }

    private ResultActions login(String body) throws Exception {
        return mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String token(String address, String password) throws Exception {
        String body = login(json(address, password)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("token").asText();
    }

    private String rejected(String address, String password) throws Exception {
        return login(json(address, password)).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions whoAmI(String token) throws Exception {
        return mvc.perform(get("/test/whoami").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }

        @Bean
        WhoAmI whoAmIController() {
            return new WhoAmI();
        }
    }

    /** Stands in for a protected endpoint until the message endpoints exist. */
    @RestController
    static class WhoAmI {
        @GetMapping("/test/whoami")
        String whoAmI(Principal principal) {
            return principal.getName();
        }
    }

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-24T12:00:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
