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
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(
    classes = {WebFluxTestApp.class},
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.webflux.base-path=/app",
      "problem4j.extension-overrides.baseUrl={context.baseUrl}"
    })
@AutoConfigureWebTestClient
class BaseUrlTemplateWebFluxTest {

  private static final String PATH = "/problem-override/extension-override";

  @Autowired private WebTestClient webTestClient;
  @LocalServerPort private int port;

  @Test
  void givenContextPath_whenProblemThrown_thenBaseUrlTemplateIncludesContextPath() {
    Problem problem = post(headers -> {});

    assertThat(problem.getExtensions())
        .containsEntry("baseUrl", "http://localhost:" + port + "/app");
  }

  @Test
  void givenForwardedHeaders_whenProblemThrown_thenBaseUrlTemplateHonorsThem() {
    Problem problem =
        post(headers -> {
          headers.set("X-Forwarded-Proto", "https");
          headers.set("X-Forwarded-Host", "myserver.org");
          headers.set("X-Forwarded-Port", "443");
          headers.set("X-Forwarded-Prefix", "/gateway");
        });

    assertThat(problem.getExtensions())
        .containsEntry("baseUrl", "https://myserver.org/gateway/app");
  }

  private Problem post(Consumer<HttpHeaders> headers) {
    Problem problem =
        webTestClient
            .post()
            .uri(PATH)
            .headers(headers)
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{}")
            .exchange()
            .expectStatus()
            .isEqualTo(HttpStatus.BAD_REQUEST)
            .expectBody(Problem.class)
            .returnResult()
            .getResponseBody();
    assertThat(problem).isNotNull();
    return problem;
  }
}
