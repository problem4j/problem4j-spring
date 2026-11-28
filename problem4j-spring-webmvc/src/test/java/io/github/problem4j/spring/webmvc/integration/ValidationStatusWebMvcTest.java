/*
 * Copyright 2025-present the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.problem4j.spring.webmvc.integration;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

import io.github.problem4j.core.Problem;
import io.github.problem4j.spring.webmvc.app.WebMvcTestApp;
import io.github.problem4j.spring.webmvc.app.model.AlwaysInvalidRequest;
import io.github.problem4j.spring.webmvc.app.model.TestRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    classes = {WebMvcTestApp.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"problem4j.detail-format=lowercase", "problem4j.validation-status=422"})
@AutoConfigureTestRestTemplate
class ValidationStatusWebMvcTest {

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private JsonMapper jsonMapper;

  @Test
  void givenInvalidRequestBody_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    ResponseEntity<String> response =
        restTemplate.postForEntity(
            "/validate-request-body", new TestRequest("", null), String.class);

    assertThat(response.getStatusCode().value()).isEqualTo(422);
    assertThat(response.getHeaders().getContentType()).hasToString(Problem.CONTENT_TYPE_JSON);

    Problem problem = jsonMapper.readValue(response.getBody(), Problem.class);

    assertThat(problem)
        .isEqualTo(
            Problem.builder()
                .status(422)
                .detail("validation failed")
                .extension("errors", List.of(Map.of("field", "name", "error", "must not be blank")))
                .build());
  }

  @Test
  void givenGlobalValidationViolation_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    ResponseEntity<String> response =
        restTemplate.postForEntity(
            "/validate-global-object", new AlwaysInvalidRequest("value"), String.class);

    assertThat(response.getStatusCode().value()).isEqualTo(422);

    Problem problem = jsonMapper.readValue(response.getBody(), Problem.class);

    Map<String, String> error = new HashMap<>();
    error.put("error", "always invalid");
    assertThat(problem)
        .isEqualTo(
            Problem.builder()
                .status(422)
                .detail("validation failed")
                .extension("errors", List.of(error))
                .build());
  }

  @Test
  void
      givenMissingModelAttributeValue_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    ResponseEntity<String> response =
        restTemplate.getForEntity("/method-argument-not-valid", String.class);

    assertThat(response.getStatusCode().value()).isEqualTo(422);

    Problem problem = jsonMapper.readValue(response.getBody(), Problem.class);

    assertThat(problem)
        .isEqualTo(
            Problem.builder()
                .status(422)
                .detail("validation failed")
                .extension(
                    "errors", List.of(Map.of("field", "number", "error", "must not be null")))
                .build());
  }

  @Test
  void givenModelAttributeTypeMismatch_whenValidationStatusConfigured_thenReturnsBadRequest() {
    ResponseEntity<String> response =
        restTemplate.getForEntity("/method-argument-not-valid?number=abc", String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

    Problem problem = jsonMapper.readValue(response.getBody(), Problem.class);

    assertThat(problem)
        .isEqualTo(
            Problem.builder()
                .status(HttpStatus.BAD_REQUEST.value())
                .detail("validation failed")
                .extension("errors", List.of(Map.of("field", "number", "error", "is not valid")))
                .build());
  }
}
