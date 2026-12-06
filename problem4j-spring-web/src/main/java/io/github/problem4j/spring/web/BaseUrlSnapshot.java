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

import static java.util.Objects.requireNonNull;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.util.LinkedCaseInsensitiveMap;
import org.springframework.util.StringUtils;
import org.springframework.web.util.ForwardedHeaderUtils;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Parameters describing a request, from which the base URL under which the client reached the
 * application is computed with {@link #resolveBaseUrl()}. Instances are immutable and created with
 * {@link #builder()}.
 *
 * <p>The base URL honors {@code Forwarded}, {@code X-Forwarded-Proto}, {@code X-Forwarded-Host},
 * {@code X-Forwarded-Port} and {@code X-Forwarded-Prefix} headers set by reverse proxies and
 * gateways. It has no trailing slash, e.g. {@code http://localhost:8080} or {@code
 * https://myserver.org/api}.
 *
 * <p>Forwarded headers are applied unconditionally, as they would be by Spring's {@code
 * ForwardedHeaderFilter}. When the container or Spring has already applied them (and removed or
 * consumed the headers), the result is the same.
 *
 * @since 3.2.0
 */
public final class BaseUrlSnapshot {

  /**
   * Key under which the base URL is stored in {@code ProblemContext}, available in templates as
   * {@code {context.baseUrl}}.
   *
   * @since 3.2.0
   */
  public static final String BASE_URL_KEY = "baseUrl";

  private static final String FORWARDED_PREFIX_HEADER = "X-Forwarded-Prefix";

  private final URI requestUri;
  private final LinkedCaseInsensitiveMap<List<String>> headers;
  private final String contextPath;

  private BaseUrlSnapshot(Builder builder) {
    this.requestUri = requireNonNull(builder.requestUri, "requestUri must not be null");
    this.headers = new LinkedCaseInsensitiveMap<>();
    builder.headers.forEach((name, values) -> this.headers.put(name, List.copyOf(values)));
    this.contextPath = builder.contextPath;
  }

  /**
   * Creates a new {@link Builder}.
   *
   * @return a new builder
   * @since 3.2.0
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Resolves the base URL under which the client reached the application.
   *
   * @return base URL without trailing slash
   * @since 3.2.0
   */
  public String resolveBaseUrl() {
    HttpHeaders httpHeaders = new HttpHeaders();
    headers.forEach(httpHeaders::addAll);
    UriComponentsBuilder builder;
    try {
      builder = ForwardedHeaderUtils.adaptFromForwardedHeaders(requestUri, httpHeaders);
    } catch (RuntimeException e) {
      builder = UriComponentsBuilder.fromUri(requestUri);
    }
    String path = normalize(forwardedPrefix(httpHeaders)) + normalize(contextPath);
    return builder
        .replacePath(path)
        .replaceQuery(null)
        .fragment(null)
        .userInfo(null)
        .build()
        .toUriString();
  }

  private static @Nullable String forwardedPrefix(HttpHeaders headers) {
    String value = headers.getFirst(FORWARDED_PREFIX_HEADER);
    if (!StringUtils.hasText(value)) {
      return null;
    }
    int comma = value.indexOf(',');
    return (comma >= 0 ? value.substring(0, comma) : value).trim();
  }

  private static String normalize(@Nullable String path) {
    if (!StringUtils.hasText(path)) {
      return "";
    }
    String result = path.trim();
    while (result.endsWith("/")) {
      result = result.substring(0, result.length() - 1);
    }
    return result.isEmpty() || result.startsWith("/") ? result : "/" + result;
  }

  /**
   * Compares this request to another object for equality. Two requests are equal if their URIs,
   * headers (names compared case-insensitively) and context paths are equal.
   *
   * @param obj the object to compare with
   * @return {@code true} if both requests are equal, {@code false} otherwise
   * @since 3.2.0
   */
  @Override
  public boolean equals(@Nullable Object obj) {
    if (this == obj) {
      return true;
    }
    if (!(obj instanceof BaseUrlSnapshot that)) {
      return false;
    }
    return requestUri.equals(that.requestUri)
        && headers.equals(that.headers)
        && contextPath.equals(that.contextPath);
  }

  /**
   * Returns a hash code consistent with {@link #equals(Object)}.
   *
   * @return the hash code
   * @since 3.2.0
   */
  @Override
  public int hashCode() {
    return Objects.hash(requestUri, headers, contextPath);
  }

  /**
   * Returns a string representation of this request.
   *
   * @return the string representation
   * @since 3.2.0
   */
  @Override
  public String toString() {
    return "BaseUrlSnapshot[requestUri="
        + requestUri
        + ", headers="
        + headers
        + ", contextPath="
        + contextPath
        + "]";
  }

  /**
   * Builder of {@link BaseUrlSnapshot}.
   *
   * @since 3.2.0
   */
  public static final class Builder {

    private @Nullable URI requestUri;
    private final LinkedCaseInsensitiveMap<List<String>> headers = new LinkedCaseInsensitiveMap<>();
    private String contextPath = "";

    private Builder() {}

    /**
     * Sets the URI of the request as seen by the server. Required.
     *
     * @param requestUri the request URI
     * @return this builder
     * @throws NullPointerException if {@code requestUri} is {@code null}
     * @since 3.2.0
     */
    public Builder requestUri(URI requestUri) {
      this.requestUri = requireNonNull(requestUri, "requestUri must not be null");
      return this;
    }

    /**
     * Sets the request headers, replacing any set earlier. Values are copied.
     *
     * @param headers the request headers
     * @return this builder
     * @throws NullPointerException if {@code headers} is {@code null}
     * @since 3.2.0
     */
    public Builder headers(HttpHeaders headers) {
      requireNonNull(headers, "headers must not be null");
      this.headers.clear();
      headers.forEach(this.headers::put);
      return this;
    }

    /**
     * Sets the context path of the application. {@code null} is treated as empty.
     *
     * @param contextPath the context path
     * @return this builder
     * @since 3.2.0
     */
    public Builder contextPath(@Nullable String contextPath) {
      this.contextPath = contextPath != null ? contextPath : "";
      return this;
    }

    /**
     * Builds an immutable {@link BaseUrlSnapshot}.
     *
     * @return a new request
     * @throws NullPointerException if the request URI has not been set
     * @since 3.2.0
     */
    public BaseUrlSnapshot build() {
      return new BaseUrlSnapshot(this);
    }
  }
}
