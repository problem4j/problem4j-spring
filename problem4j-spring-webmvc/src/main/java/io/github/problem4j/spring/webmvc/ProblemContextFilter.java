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

package io.github.problem4j.spring.webmvc;

import static io.github.problem4j.spring.web.AttributeSupport.PROBLEM_CONTEXT_ATTRIBUTE;
import static io.github.problem4j.spring.web.AttributeSupport.TRACE_ID_ATTRIBUTE;
import static io.github.problem4j.spring.web.BaseUrlSnapshot.BASE_URL_KEY;

import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.BaseUrlSnapshot;
import io.github.problem4j.spring.web.ProblemContextSettings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * {@link OncePerRequestFilter} that ensures each request processed by a Web MVC application has an
 * associated context and trace identifier.
 *
 * <p>The filter reads the trace identifier from a configured HTTP header, generates one if missing,
 * and stores it in the {@link HttpServletRequest} attributes, response headers for downstream
 * access.
 *
 * @since 3.1.0
 */
public class ProblemContextFilter extends OncePerRequestFilter implements Ordered {

  /**
   * Precedence of this filter, {@code Ordered.HIGHEST_PRECEDENCE + 10}, used unless changed with
   * {@link #setOrder(int)}. It runs before filters of the application, including the ones
   * registered with default order, so that exceptions thrown by them are rendered with the trace
   * identifier, and after Spring Boot's {@code ServerHttpObservationFilter} ({@code
   * HIGHEST_PRECEDENCE + 1}), so that the current span is available.
   *
   * @since 3.1.0
   */
  public static final int PRECEDENCE = Ordered.HIGHEST_PRECEDENCE + 10;

  private final ProblemContextSettings settings;
  private final List<ProblemContextCustomizer> customizers;

  private int order = PRECEDENCE;

  /**
   * Creates a new {@code ProblemContextFilter}.
   *
   * @param settings the context settings to use
   * @since 3.1.0
   */
  public ProblemContextFilter(ProblemContextSettings settings) {
    this(settings, Collections.emptyList());
  }

  /**
   * Creates a new {@code ProblemContextFilter}.
   *
   * @param settings the context settings to use
   * @param customizers customizers invoked, in the given order, once the context has been built
   * @since 3.1.0
   */
  public ProblemContextFilter(
      ProblemContextSettings settings, List<? extends ProblemContextCustomizer> customizers) {
    this.settings = settings;
    this.customizers = List.copyOf(customizers);
  }

  /**
   * Applies the filter logic.
   *
   * <p>Ensures that a trace identifier is available for the request, stores it in the exchange
   * attributes, adds it to the response headers (if configured), and propagates it through.
   *
   * @param request the current server request
   * @param response the current server response
   * @param filterChain the filter chain to continue processing
   * @throws ServletException if the rest of the filter chain fails to process the request
   * @throws IOException if an I/O error occurs while processing the rest of the filter chain
   * @since 3.1.0
   */
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    boolean contextPresent =
        request.getAttribute(PROBLEM_CONTEXT_ATTRIBUTE) instanceof ProblemContext;
    ProblemContext context = buildProblemContext(request, response);
    if (!contextPresent) {
      customizeProblemContext(request, response, context);
    }

    assignContextAttributes(request, response, context);
    modifyServletExchange(request, response, context);

    filterChain.doFilter(request, response);
  }

  /**
   * Invokes all {@link ProblemContextCustomizer}s on the built context.
   *
   * @param request the current server request
   * @param response the current server response
   * @param context the {@link ProblemContext} built for the request
   * @since 3.1.0
   */
  protected void customizeProblemContext(
      HttpServletRequest request, HttpServletResponse response, ProblemContext context) {
    for (ProblemContextCustomizer customizer : customizers) {
      customizer.customize(context, request, response);
    }
  }

  /**
   * Builds or retrieves an existing {@link ProblemContext} for the given request.
   *
   * <p>If the exchange already contains a {@link ProblemContext} attribute, that instance is
   * reused. Otherwise, a new one is created using {@link #findTraceId} and {@link #initTraceId}.
   *
   * @param request the current server request
   * @param response the current server response
   * @return an existing or newly created {@link ProblemContext}
   * @since 3.1.0
   */
  protected ProblemContext buildProblemContext(
      HttpServletRequest request, HttpServletResponse response) {
    return request.getAttribute(PROBLEM_CONTEXT_ATTRIBUTE) instanceof ProblemContext attribute
        ? attribute
        : ProblemContext.create()
            .put(
                "traceId",
                findTraceId(request, response).orElseGet(() -> initTraceId(request, response)))
            .put(BASE_URL_KEY, resolveBaseUrl(request));
  }

  /**
   * Resolves the URL under which the client reached the application, honoring forwarded headers.
   * Stored in the context as {@code baseUrl}.
   *
   * @param request the current request
   * @return base URL without trailing slash
   * @since 3.2.0
   */
  protected String resolveBaseUrl(HttpServletRequest request) {
    ServletServerHttpRequest httpRequest = new ServletServerHttpRequest(request);
    return BaseUrlSnapshot.builder()
        .requestUri(httpRequest.getURI())
        .headers(httpRequest.getHeaders())
        .contextPath(request.getContextPath())
        .build()
        .resolveBaseUrl();
  }

  /**
   * Attempts to locate an existing trace identifier in the exchange attributes.
   *
   * @param request the current server request
   * @param response the current server response
   * @return an {@link Optional} containing the trace identifier if present
   * @since 3.1.0
   */
  protected Optional<String> findTraceId(HttpServletRequest request, HttpServletResponse response) {
    return Optional.ofNullable(request.getAttribute(TRACE_ID_ATTRIBUTE)).map(Object::toString);
  }

  /**
   * Initializes a new trace identifier for the request if one cannot be found.
   *
   * <p>If a tracing header name is configured in {@link ProblemContextSettings}, the header value
   * is used if present. Otherwise, a new one is generated using {@link #createNewTraceId}.
   *
   * @param request the current server request
   * @param response the current server response
   * @return existing or newly generated trace identifier
   * @since 3.1.0
   */
  protected String initTraceId(HttpServletRequest request, HttpServletResponse response) {
    if (!StringUtils.hasLength(settings.getTracingHeaderName())) {
      return createNewTraceId(request, response);
    }
    String traceId = request.getHeader(settings.getTracingHeaderName());
    return StringUtils.hasLength(traceId) ? traceId : createNewTraceId(request, response);
  }

  /**
   * Generates a new trace identifier.
   *
   * <p>Subclasses may override this method to customize the trace ID generation logic. By default,
   * it generates a random UUID and removes dashes, producing a 32-character lowercase hex string.
   *
   * @param request the current server request
   * @param response the current server response
   * @return a newly generated trace identifier
   * @since 3.1.0
   */
  protected String createNewTraceId(HttpServletRequest request, HttpServletResponse response) {
    return UUID.randomUUID().toString().replace("-", "");
  }

  /**
   * Assigns {@code PROBLEM_CONTEXT} and {@code TRACE_ID} attributes to request attributes.
   *
   * @param request the current server request
   * @param response the current server response
   * @param context the current {@link ProblemContext}
   * @since 3.1.0
   */
  protected void assignContextAttributes(
      HttpServletRequest request, HttpServletResponse response, ProblemContext context) {
    request.setAttribute(PROBLEM_CONTEXT_ATTRIBUTE, context);
    String traceId = context.get("traceId");
    if (StringUtils.hasLength(traceId)) {
      request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
    }
  }

  /**
   * Modifies request and response before passing it through the filter chain.
   *
   * @param request the current server request
   * @param response the current server response
   * @param context the current {@link ProblemContext}
   * @since 3.1.0
   */
  protected void modifyServletExchange(
      HttpServletRequest request, HttpServletResponse response, ProblemContext context) {
    assignTracingHeader(request, response, context);
  }

  /**
   * Adds the trace identifier as an HTTP response header if tracing is enabled.
   *
   * @param request the current server request
   * @param response the current server response
   * @param context the current {@link ProblemContext}
   * @since 3.1.0
   */
  protected void assignTracingHeader(
      HttpServletRequest request, HttpServletResponse response, ProblemContext context) {
    if (StringUtils.hasLength(settings.getTracingHeaderName())) {
      response.setHeader(settings.getTracingHeaderName(), context.get("traceId"));
    }
  }

  /**
   * Returns the active {@link ProblemContextSettings}.
   *
   * @return the current settings
   * @since 3.1.0
   */
  protected final ProblemContextSettings getSettings() {
    return settings;
  }

  /**
   * Returns the order of this filter, {@link #PRECEDENCE} by default.
   *
   * @return the order of this filter
   * @since 3.1.0
   */
  @Override
  public int getOrder() {
    return order;
  }

  /**
   * Sets the order of this filter.
   *
   * @param order the order of this filter
   * @since 3.1.0
   */
  public void setOrder(int order) {
    this.order = order;
  }
}
