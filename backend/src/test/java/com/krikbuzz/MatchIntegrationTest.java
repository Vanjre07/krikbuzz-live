package com.krikbuzz;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.krikbuzz.ai.AiBudget;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@AutoConfigureMockMvc
class MatchIntegrationTest {

  @Container
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
    "postgres:16-alpine"
  );

  @Container
  static GenericContainer<?> redis = new GenericContainer<>(
    DockerImageName.parse("redis:7-alpine")
  ).withExposedPorts(6379);

  @DynamicPropertySource
  static void config(DynamicPropertyRegistry r) {
    r.add("spring.datasource.url", postgres::getJdbcUrl);
    r.add("spring.datasource.username", postgres::getUsername);
    r.add("spring.datasource.password", postgres::getPassword);
    r.add("spring.data.redis.host", redis::getHost);
    r.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
    r.add("JWT_SECRET", () -> "test-only-secret-string-at-least-32-bytes");
    r.add("ADMIN_EMAIL", () -> "admin@example.test");
    r.add("ADMIN_PASSWORD", () -> "AdminTestPassword123!");
    r.add("SIMULATOR_ENABLED", () -> "false");
    r.add("SIMULATOR_WEIGHTS", () -> "0,1,0,0,0,0,0,0,0");
  }

  @Autowired
  MockMvc mvc;

  @Autowired
  ObjectMapper json;

  @Autowired
  JdbcTemplate db;

  @Autowired
  StringRedisTemplate redisTemplate;

  @Test
  void aiBudgetIsSharedAndReservesInteractiveRequests() {
    var first = new AiBudget(redisTemplate, 3, 10);
    var second = new AiBudget(redisTemplate, 3, 10);
    assertTrue(first.acquire(true));
    assertTrue(second.acquire(true));
    assertFalse(first.acquire(true));
    assertTrue(second.acquire(false));
    assertFalse(first.acquire(false));

    first.cooldown(Duration.ofMinutes(1));
    assertFalse(new AiBudget(redisTemplate, 100, 100).acquire(false));
  }

  @Test
  void assistantAnswersPersistedFixtureDetails() throws Exception {
    assertAnswer("Who won the toss?", "India won the simulated toss");
    assertAnswer("Who is India's captain and coach?", "Rohit Sharma");
    assertAnswer("Who is Australia's coach?", "Andrew McDonald");
    assertAnswer("What is the venue and format?", "M. Chinnaswamy Stadium");
    assertAnswer("Show Australia's playing XI", "Mitchell Starc");
    assertAnswer("Who is India's wicketkeeper?", "Rishabh Pant");
  }

  private void assertAnswer(String question, String expected) throws Exception {
    mvc
      .perform(
        post("/api/matches/demo/ask")
          .contentType(MediaType.APPLICATION_JSON)
          .content(
            json.writeValueAsString(java.util.Map.of("question", question))
          )
      )
      .andExpect(status().isOk())
      .andExpect(
        jsonPath("$.answer").value(
          org.hamcrest.Matchers.containsString(expected)
        )
      );
  }

  private String login(String email, String password) throws Exception {
    var result = mvc
      .perform(
        post("/api/auth/login")
          .contentType(MediaType.APPLICATION_JSON)
          .content(
            json.writeValueAsString(
              java.util.Map.of("email", email, "password", password)
            )
          )
      )
      .andExpect(status().isOk())
      .andReturn();
    return json
      .readTree(result.getResponse().getContentAsString())
      .get("token")
      .asText();
  }

  @Test
  void contractAndPersistence() throws Exception {
    mvc
      .perform(get("/api/health"))
      .andExpect(status().isOk())
      .andExpect(content().json("{\"status\":\"ok\"}", true));
    mvc
      .perform(
        post("/api/auth/signup")
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"email\":\"invalid\",\"password\":\"x\",\"name\":\"\"}")
      )
      .andExpect(status().isBadRequest());
    mvc
      .perform(
        post("/api/auth/signup")
          .contentType(MediaType.APPLICATION_JSON)
          .content(
            "{\"email\":\"FAN@example.test\",\"password\":\"FanPassword123!\",\"name\":\"Fan\",\"role\":\"ADMIN\"}"
          )
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.user.role").value("FAN"))
      .andExpect(jsonPath("$.user.email").value("fan@example.test"));
    String fan = login("fan@example.test", "FanPassword123!");
    String admin = login("admin@example.test", "AdminTestPassword123!");
    assertNotEquals(
      "FanPassword123!",
      db.queryForObject(
        "select password from users where email='fan@example.test'",
        String.class
      )
    );
    mvc
      .perform(get("/api/auth/me").header("Authorization", "Bearer " + fan))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.role").value("FAN"));
    mvc
      .perform(post("/api/matches/demo/simulate"))
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/matches/demo/simulate").header(
          "Authorization",
          "Bearer " + fan
        )
      )
      .andExpect(status().isForbidden());
    mvc
      .perform(get("/api/matches"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].id").value("demo"));
    // Initialize the cycle with a delivery, then predict over 2.
    mvc
      .perform(
        post("/api/matches/demo/simulate").header(
          "Authorization",
          "Bearer " + admin
        )
      )
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.seq").value(1));
    String prediction = "{\"innings\":1,\"over\":2,\"bucket\":\"6-10\"}";
    mvc
      .perform(
        post("/api/matches/demo/predictions")
          .header("Authorization", "Bearer " + fan)
          .contentType(MediaType.APPLICATION_JSON)
          .content(prediction)
      )
      .andExpect(status().isOk());
    mvc
      .perform(
        post("/api/matches/demo/predictions")
          .header("Authorization", "Bearer " + fan)
          .contentType(MediaType.APPLICATION_JSON)
          .content(prediction)
      )
      .andExpect(status().isConflict());
    for (int i = 2; i <= 12; i++) mvc
      .perform(
        post("/api/matches/demo/simulate").header(
          "Authorization",
          "Bearer " + admin
        )
      )
      .andExpect(status().isOk());
    mvc
      .perform(get("/api/matches/demo/balls?since=10"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.balls.length()").value(2))
      .andExpect(jsonPath("$.balls[0].seq").value(11));
    mvc
      .perform(get("/api/matches/demo/leaderboard"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$[0].points").value(10));
    mvc
      .perform(
        post("/api/matches/demo/predictions")
          .header("Authorization", "Bearer " + fan)
          .contentType(MediaType.APPLICATION_JSON)
          .content(prediction)
      )
      .andExpect(status().isConflict());
    for (int i = 0; i < 5; i++) mvc
      .perform(
        post("/api/matches/demo/chat")
          .header("Authorization", "Bearer " + fan)
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"text\":\"Great match!\"}")
      )
      .andExpect(status().isOk());
    mvc
      .perform(
        post("/api/matches/demo/chat")
          .header("Authorization", "Bearer " + fan)
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"text\":\"Great match!\"}")
      )
      .andExpect(status().isTooManyRequests());
    mvc
      .perform(
        post("/api/matches/demo/ask")
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"question\":\"What is the current score?\"}")
      )
      .andExpect(status().isOk())
      .andExpect(
        jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("12/0"))
      );
    mvc
      .perform(get("/api/matches/demo/scorecard"))
      .andExpect(status().isOk())
      .andExpect(jsonPath("$.innings[0].runs").value(12))
      .andExpect(jsonPath("$.bowling[0].maidens").value(0));
    mvc
      .perform(get("/api/auth/me").header("Authorization", "Bearer invalid"))
      .andExpect(status().isUnauthorized());
    mvc
      .perform(
        post("/api/matches/demo/ask")
          .contentType(MediaType.APPLICATION_JSON)
          .content("{\"question\":\"What will happen tomorrow?\"}")
      )
      .andExpect(status().isOk())
      .andExpect(
        jsonPath("$.answer").value(
          org.hamcrest.Matchers.containsString("only answer")
        )
      );
    assertEquals(
      12,
      db.queryForObject("select count(*) from balls", Integer.class)
    );
  }
}
