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

package io.github.problem4j.spring.webflux;

import static io.github.problem4j.spring.web.AttributeSupport.PROBLEM_CONTEXT_ATTRIBUTE;
import static io.github.problem4j.spring.web.AttributeSupport.TRACE_ID_ATTRIBUTE;
import static io.github.problem4j.spring.web.BaseUrlSnapshot.BASE_URL_KEY;

import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.BaseUrlSnapshot;
import io.github.problem4j.spring.web.ProblemContextSettings;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * {@link WebFilter} that ensures each request processed by a WebFlux application has an associated
 * context and trace identifier.
 *
 * <p>The filter reads the trace ID from a configured HTTP header, generates one if missing, and
 * stores it in the {@link ServerWebExchange} attributes, response headers, and Reactor context for
 * downstream access.
 *
 * @since 3.1.0
 */
public class ProblemContextWebFilter implements WebFilter, Ordered {

  /**
   * Precedence of this filter, {@code Ordered.HIGHEST_PRECEDENCE + 10}, used unless changed with
   * {@link #setOrder(int)}. It runs before web filters of the application, including the ones
   * registered with default order, so that errors of them are rendered with the trace identifier.
   *
   * @since 3.1.0
   */
  public static final int PRECEDENCE = Ordered.HIGHEST_PRECEDENCE + 10;

  private final ProblemContextSettings settings;
  private final List<ProblemContextCustomizer> customizers;

  private int order = PRECEDENCE;

  /**
   * Constructs a new {@link ProblemContextWebFilter}.
   *
   * @param settings the context settings to use
   * @since 3.1.0
   */
  public ProblemContextWebFilter(ProblemContextSettings settings) {
    this(settings, Collections.emptyList());
  }

  /**
   * Constructs a new {@link ProblemContextWebFilter}.
   *
   * @param settings the context settings to use
   * @param customizers customizers invoked, in the given order, once the context has been built
   * @since 3.1.0
   */
  public ProblemContextWebFilter(
      ProblemContextSettings settings, List<? extends ProblemContextCustomizer> customizers) {
    this.settings = settings;
    this.customizers = List.copyOf(customizers);
  }

  /**
   * Applies the filter logic.
   *
   * <p>Ensures that a trace ID is available for the request, stores it in the exchange attributes,
   * adds it to the response headers (if configured), and propagates it through the Reactor context
   * for reactive downstream components.
   *
   * @param exchange the current server exchange
   * @param chain the web filter chain to continue processing
   * @return a {@link Mono} that completes when request processing is finished
   * @since 3.1.0
   */
  @Override
  public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
    boolean contextPresent =
        exchange.getAttribute(PROBLEM_CONTEXT_ATTRIBUTE) instanceof ProblemContext;
    ProblemContext context = buildProblemContext(exchange);
    Mono<Void> customized =
        contextPresent ? Mono.empty() : customizeProblemContext(exchange, context);

    return customized.then(
        Mono.defer(() -> {
          assignContextAttributes(exchange, context);
          modifyServerExchange(exchange, context);

          return chain.filter(exchange).contextWrite(ctx -> contextWrite(ctx, exchange, context));
        }));
  }

  /**
   * Invokes all {@link ProblemContextCustomizer}s on the built context, one after another.
   *
   * @param exchange the current server exchange
   * @param context the {@link ProblemContext} built for the exchange
   * @return a {@link Mono} that completes when all customizers have completed
   * @since 3.1.0
   */
  protected Mono<Void> customizeProblemContext(ServerWebExchange exchange, ProblemContext context) {
    return Flux.fromIterable(customizers)
        .concatMap(customizer -> customizer.customize(context, exchange))
        .then();
  }

  /**
   * Builds or retrieves an existing {@link ProblemContext} for the given request.
   *
   * <p>If the exchange already contains a {@link ProblemContext} attribute, that instance is
   * reused. Otherwise, a new one is created using {@link #findTraceId} and {@link #initTraceId}.
   *
   * @param exchange the current server exchange
   * @return an existing or newly created {@link ProblemContext}
   * @since 3.1.0
   */
  protected ProblemContext buildProblemContext(ServerWebExchange exchange) {
    return exchange.getAttribute(PROBLEM_CONTEXT_ATTRIBUTE) instanceof ProblemContext attribute
        ? attribute
        : ProblemContext.create()
            .put("traceId", findTraceId(exchange).orElseGet(() -> initTraceId(exchange)))
            .put(BASE_URL_KEY, resolveBaseUrl(exchange));
  }

  /**
   * Resolves the URL under which the client reached the application, honoring forwarded headers.
   * Stored in the context as {@code baseUrl}.
   *
   * @param exchange the current server exchange
   * @return base URL without trailing slash
   * @since 3.2.0
   */
  protected String resolveBaseUrl(ServerWebExchange exchange) {
    ServerHttpRequest request = exchange.getRequest();
    return BaseUrlSnapshot.builder()
        .requestUri(request.getURI())
        .headers(request.getHeaders())
        .contextPath(request.getPath().contextPath().value())
        .build()
        .resolveBaseUrl();
  }

  /**
   * Attempts to locate an existing trace ID in the exchange attributes.
   *
   * @param exchange the current server exchange
   * @return an {@link Optional} containing the trace ID if present
   * @since 3.1.0
   */
  protected Optional<String> findTraceId(ServerWebExchange exchange) {
    return Optional.ofNullable(exchange.getAttribute(TRACE_ID_ATTRIBUTE)).map(Object::toString);
  }

  /**
   * Initializes a new trace ID for the request if one cannot be found.
   *
   * <p>If a tracing header name is configured in {@link ProblemContextSettings}, the header value
   * is used if present. Otherwise, a new trace ID is generated using {@link #createNewTraceId}.
   *
   * @param exchange the current server exchange
   * @return the existing or newly generated trace ID
   * @since 3.1.0
   */
  protected String initTraceId(ServerWebExchange exchange) {
    if (!StringUtils.hasLength(settings.getTracingHeaderName())) {
      return createNewTraceId(exchange);
    }
    String traceId = exchange.getRequest().getHeaders().getFirst(settings.getTracingHeaderName());
    return StringUtils.hasLength(traceId) ? traceId : createNewTraceId(exchange);
  }

  /**
   * Generates a new trace identifier.
   *
   * <p>Subclasses may override this method to customize the trace ID generation logic. By default,
   * it generates a random UUID and removes dashes, producing a 32-character lowercase hex string.
   *
   * @param exchange the current server exchange
   * @return a newly generated trace ID
   * @since 3.1.0
   */
  protected String createNewTraceId(ServerWebExchange exchange) {
    return UUID.randomUUID().toString().replace("-", "");
  }

  /**
   * Assigns the context and trace ID attributes to the exchange.
   *
   * @param exchange the current server exchange
   * @param context the problem context to assign
   * @since 3.1.0
   */
  protected void assignContextAttributes(ServerWebExchange exchange, ProblemContext context) {
    exchange.getAttributes().put(PROBLEM_CONTEXT_ATTRIBUTE, context);
    String traceId = context.get("traceId");
    if (StringUtils.hasLength(traceId)) {
      exchange.getAttributes().put(TRACE_ID_ATTRIBUTE, traceId);
    }
  }

  /**
   * Adds the trace ID as an HTTP response header if tracing is enabled.
   *
   * @param exchange the current server exchange
   * @param context the current {@link ProblemContext}
   * @since 3.1.0
   */
  protected void modifyServerExchange(ServerWebExchange exchange, ProblemContext context) {
    assignTracingHeader(exchange, context);
  }

  /**
   * Adds the trace identifier as an HTTP response header if tracing is enabled.
   *
   * @param exchange the current server exchange
   * @param context the current {@link ProblemContext}
   * @since 3.1.0
   */
  protected void assignTracingHeader(ServerWebExchange exchange, ProblemContext context) {
    if (StringUtils.hasLength(settings.getTracingHeaderName())) {
      exchange
          .getResponse()
          .getHeaders()
          .set(settings.getTracingHeaderName(), context.get("traceId"));
    }
  }

  /**
   * Enriches the given Reactor {@link Context} with problem-handling metadata.
   *
   * @param ctx the current Reactor {@link Context}
   * @param exchange the active {@link ServerWebExchange} for the request
   * @param context the {@link ProblemContext} containing problem details and trace information
   * @return an updated {@link Context} containing the problem context and trace ID
   * @since 3.1.0
   */
  protected Context contextWrite(Context ctx, ServerWebExchange exchange, ProblemContext context) {
    ctx = ctx.put(PROBLEM_CONTEXT_ATTRIBUTE, context);
    String traceId = context.get("traceId");
    if (StringUtils.hasLength(traceId)) {
      ctx = ctx.put(TRACE_ID_ATTRIBUTE, traceId);
    }
    return ctx;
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
