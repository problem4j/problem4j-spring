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

package io.github.problem4j.spring.webflux.integration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.problem4j.core.Problem;
import io.github.problem4j.spring.webflux.app.WebFluxTestApp;
import io.github.problem4j.spring.webflux.app.model.TestRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(
    classes = {WebFluxTestApp.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"problem4j.detail-format=lowercase", "problem4j.validation-status=422"})
@AutoConfigureWebTestClient
class ValidationStatusWebFluxTest {

  @Autowired private WebTestClient webTestClient;

  @Test
  void givenInvalidRequestBody_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    webTestClient
        .post()
        .uri("/validate-request-body")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue(new TestRequest("", null))
        .exchange()
        .expectStatus()
        .isEqualTo(422)
        .expectHeader()
        .contentType(Problem.CONTENT_TYPE_JSON)
        .expectBody(Problem.class)
        .value(v -> assertThat(v).isNotNull())
        .isEqualTo(
            Problem.builder()
                .status(422)
                .detail("validation failed")
                .extension("errors", List.of(Map.of("field", "name", "error", "must not be blank")))
                .build());
  }

  @Test
  void givenGlobalValidationViolation_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    webTestClient
        .post()
        .uri("/validate-global-object")
        .contentType(MediaType.APPLICATION_JSON)
        .bodyValue("{\"field\":\"value\"}")
        .exchange()
        .expectStatus()
        .isEqualTo(422);
  }

  @Test
  void
      givenMissingModelAttributeValue_whenValidationStatusConfigured_thenReturnsConfiguredStatus() {
    webTestClient
        .get()
        .uri("/web-exchange-bind")
        .exchange()
        .expectStatus()
        .isEqualTo(422)
        .expectBody(Problem.class)
        .value(v -> assertThat(v).isNotNull())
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
    webTestClient
        .get()
        .uri(
            uriBuilder -> uriBuilder.path("/web-exchange-bind").queryParam("number", "abc").build())
        .exchange()
        .expectStatus()
        .isEqualTo(HttpStatus.BAD_REQUEST)
        .expectBody(Problem.class)
        .value(v -> assertThat(v).isNotNull())
        .isEqualTo(
            Problem.builder()
                .status(HttpStatus.BAD_REQUEST.value())
                .detail("validation failed")
                .extension("errors", List.of(Map.of("field", "number", "error", "is not valid")))
                .build());
  }
}
