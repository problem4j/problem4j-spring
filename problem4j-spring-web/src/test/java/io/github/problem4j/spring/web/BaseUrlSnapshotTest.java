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

package io.github.problem4j.spring.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class BaseUrlSnapshotTest {

  @Test
  void givenNoForwardedHeaders_whenResolve_thenUsesRequestUri() {
    String result =
        request("http://localhost:8080/users?x=1", new HttpHeaders(), "").resolveBaseUrl();

    assertThat(result).isEqualTo("http://localhost:8080");
  }

  @Test
  void givenDefaultPort_whenResolve_thenPortIsOmitted() {
    String result =
        request("http://example.org:80/users", new HttpHeaders(), null).resolveBaseUrl();

    assertThat(result).isEqualTo("http://example.org");
  }

  @Test
  void givenXForwardedHeaders_whenResolve_thenUsesForwardedValues() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-Proto", "https");
    headers.set("X-Forwarded-Host", "myserver.org");
    headers.set("X-Forwarded-Port", "443");

    String result = request("http://localhost:8080/users", headers, "").resolveBaseUrl();

    assertThat(result).isEqualTo("https://myserver.org");
  }

  @Test
  void givenForwardedHeader_whenResolve_thenUsesForwardedValues() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("Forwarded", "proto=https;host=myserver.org:8443");

    String result = request("http://localhost:8080/users", headers, "").resolveBaseUrl();

    assertThat(result).isEqualTo("https://myserver.org:8443");
  }

  @Test
  void givenForwardedPrefixAndContextPath_whenResolve_thenBothAreAppended() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-Prefix", "/gateway/");

    String result = request("http://localhost:8080/app/users", headers, "/app").resolveBaseUrl();

    assertThat(result).isEqualTo("http://localhost:8080/gateway/app");
  }

  @Test
  void givenMultipleForwardedPrefixes_whenResolve_thenFirstIsUsed() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-Prefix", "/first, /second");

    String result = request("http://localhost:8080/users", headers, "").resolveBaseUrl();

    assertThat(result).isEqualTo("http://localhost:8080/first");
  }

  @Test
  void givenMalformedForwardedHeader_whenResolve_thenFallsBackToRequestUri() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-Port", "not-a-port");

    String result = request("http://localhost:8080/users", headers, "").resolveBaseUrl();

    assertThat(result).startsWith("http://localhost");
  }

  @Test
  void givenSameParameters_whenBuild_thenRequestsAreEqualWithSameHashCodeAndToString() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Forwarded-Host", "myserver.org");

    BaseUrlSnapshot first = request("http://localhost:8080/users", headers, "/app");
    BaseUrlSnapshot second = request("http://localhost:8080/users", headers, "/app");

    assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    assertThat(first.toString()).isEqualTo(second.toString()).contains("localhost:8080", "/app");
  }

  @Test
  void givenDifferentParameters_whenBuild_thenRequestsAreNotEqual() {
    assertThat(request("http://localhost:8080", new HttpHeaders(), ""))
        .isNotEqualTo(request("http://localhost:8081", new HttpHeaders(), ""))
        .isNotEqualTo(request("http://localhost:8080", new HttpHeaders(), "/app"));
  }

  @Test
  void givenHeaderNamesInDifferentCase_whenBuild_thenRequestsAreEqual() {
    HttpHeaders lower = new HttpHeaders();
    lower.set("x-forwarded-host", "myserver.org");
    HttpHeaders upper = new HttpHeaders();
    upper.set("X-Forwarded-Host", "myserver.org");

    assertThat(request("http://localhost", lower, ""))
        .isEqualTo(request("http://localhost", upper, ""));
  }

  @Test
  void givenNoRequestUri_whenBuild_thenThrowsNullPointerException() {
    assertThatThrownBy(() -> BaseUrlSnapshot.builder().build())
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void givenNullContextPath_whenResolve_thenTreatedAsEmpty() {
    BaseUrlSnapshot request =
        BaseUrlSnapshot.builder()
            .requestUri(URI.create("http://localhost"))
            .contextPath(null)
            .build();

    assertThat(request.resolveBaseUrl()).isEqualTo("http://localhost");
    assertThat(request).isEqualTo(request("http://localhost", new HttpHeaders(), ""));
  }

  private static BaseUrlSnapshot request(
      String uri, HttpHeaders headers, @Nullable String contextPath) {
    return BaseUrlSnapshot.builder()
        .requestUri(URI.create(uri))
        .headers(headers)
        .contextPath(contextPath)
        .build();
  }
}
