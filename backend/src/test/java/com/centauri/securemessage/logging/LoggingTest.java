package com.centauri.securemessage.logging;

import com.centauri.securemessage.entity.MessageEntity;
import com.centauri.securemessage.repository.MessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Turns every logger up as far as it goes and uses a real server, so that a developer enabling debug logging
 * still cannot put message content, passwords or tokens in the log.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.root=TRACE",
        "logging.level.web=TRACE",
        "logging.level.sql=TRACE",
        // The test framework prints these properties itself, secret included.
        "logging.level.org.springframework.test=INFO",
        "app.auth.secret=Secret-signing-key-0123456789-abcdefgh",
        "spring.datasource.url=jdbc:h2:mem:logging;DB_CLOSE_DELAY=-1"})
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext
@Import(LoggingTest.FailingEndpoint.class)
class LoggingTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper mapper;
    private final HttpClient http = HttpClient.newHttpClient();

    @AfterAll
    static void quietAgain() {
        LoggingSystem.get(LoggingTest.class.getClassLoader()).setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.INFO);
    }

    @Test
    void noContentPasswordOrTokenReachesTheLogAtAnyLevel(CapturedOutput output) throws Exception {
        String token = mapper.readTree(post("/auth/login", null,
                json("address", "bob@riverside.direct.example", "password", "Passw0rd!1")).body())
                .get("token").asText();
        post("/auth/login", null, json("address", "bob@riverside.direct.example", "password", "Secret-wrong"));
        post("/auth/login", null, "{\"password\":Secret-unquoted}");

        var sent = post("/messages", token, json("to", "erin@lakeside.direct.example",
                "subject", "Zebra-subject", "body", "Zebra-body"));
        assertThat(sent.statusCode()).isEqualTo(201);
        post("/messages", token, json("to", "nobody@x.example", "subject", "Zebra-rejected", "body", "Zebra-rejected"));
        post("/messages", token, "{\"body\":Zebra-broken");
        get("/messages?box=sent", token);
        get("/messages/" + mapper.readTree(sent.body()).get("id").asText(), token);

        // A database error, whose message quotes the values being written.
        var failed = get("/test/fail", token);
        assertThat(failed.statusCode()).isEqualTo(500);
        assertThat(failed.body()).doesNotContain("Zebra");

        assertThat(output).contains("seed record=m-001", "unhandled error", "DataIntegrityViolationException");
        assertThat(output).doesNotContain(
                "Zebra", "Passw0rd", "Secret-", token,
                // from the seed data
                "Referral for follow-up", "referral summary", "123-45-6789", "Updated medication list");
    }

    @TestConfiguration
    static class FailingEndpoint {
        @Bean
        Failing failing(MessageRepository messages) {
            return new Failing(messages);
        }
    }

    @RestController
    static class Failing {
        private final MessageRepository messages;

        Failing(MessageRepository messages) {
            this.messages = messages;
        }

        @GetMapping("/test/fail")
        void fail() {
            var message = new MessageEntity();
            message.setSubject("Zebra-database-".repeat(50));
            messages.saveAndFlush(message);
        }
    }

    private String json(String... pairs) throws Exception {
        Map<String, String> map = new java.util.LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put(pairs[i], pairs[i + 1]);
        return mapper.writeValueAsString(map);
    }

    private HttpResponse<String> post(String path, String token, String body) throws Exception {
        return send(request(path, token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return send(request(path, token).GET());
    }

    private HttpRequest.Builder request(String path, String token) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        return token == null ? builder : builder.header("Authorization", "Bearer " + token);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
