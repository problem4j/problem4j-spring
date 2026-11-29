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

package io.github.problem4j.spring.web.resolver;

import static io.github.problem4j.spring.web.parameter.ViolationSupport.VALIDATION_FAILED_DETAIL;

import io.github.problem4j.core.Problem;
import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.ProblemFormat;
import io.github.problem4j.spring.web.aware.BindingResultSupportAware;
import io.github.problem4j.spring.web.aware.ValidationStatusAware;
import io.github.problem4j.spring.web.config.ProblemBeanPostProcessor;
import io.github.problem4j.spring.web.parameter.BindingResultSupport;
import io.github.problem4j.spring.web.parameter.DefaultBindingResultSupport;
import io.github.problem4j.spring.web.parameter.ViolationSupport;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.bind.support.WebExchangeBindException;

/**
 * Handles {@link WebExchangeBindException} thrown when binding and validation of request data in a
 * WebFlux application fails.
 *
 * <p>This typically occurs when request parameters, path variables, or body content cannot be bound
 * to a target object or violate validation constraints.
 *
 * <p>The handler is responsible for returning an appropriate HTTP 400 (Bad Request) response, often
 * including details about which fields failed binding or validation.
 *
 * <p>When used as a Spring bean, in addition to the {@link ProblemFormat} injected via {@link
 * AbstractProblemResolver}, the {@link BindingResultSupport} is assigned after construction by
 * {@link ProblemBeanPostProcessor} through {@link #setBindingResultSupport(BindingResultSupport)},
 * unless it was passed to the constructor.
 *
 * @since 1.2.0
 */
public class WebExchangeBindProblemResolver extends AbstractProblemResolver
    implements BindingResultSupportAware, ValidationStatusAware {

  private BindingResultSupport bindingResultSupport;

  private HttpStatusCode validationStatus = ValidationStatusHelper.DEFAULT_STATUS;

  /**
   * Whether {@link #setBindingResultSupport(BindingResultSupport)} may replace the {@link
   * BindingResultSupport}. It is {@code false} when the {@link BindingResultSupport} was passed
   * explicitly to a (deprecated) constructor, so it is kept as in 3.0.0, where constructor
   * arguments were never replaced afterward.
   */
  private final boolean bindingResultSupportAssignable;

  /**
   * Creates a new {@link WebExchangeBindProblemResolver} with default problem format.
   *
   * @since 1.2.0
   */
  public WebExchangeBindProblemResolver() {
    super(WebExchangeBindException.class);
    this.bindingResultSupport = new DefaultBindingResultSupport();
    this.bindingResultSupportAssignable = true;
  }

  /**
   * Creates a new {@link WebExchangeBindProblemResolver} with the specified problem format.
   *
   * @param problemFormat the problem format to use
   * @since 1.2.0
   * @deprecated since 3.1.0 as {@link ProblemBeanPostProcessor} now assigns collaborators after
   *     construction; use {@link #WebExchangeBindProblemResolver()}
   */
  @SuppressWarnings("removal")
  @Deprecated(since = "3.1.0", forRemoval = true)
  public WebExchangeBindProblemResolver(ProblemFormat problemFormat) {
    super(WebExchangeBindException.class, problemFormat);
    this.bindingResultSupport = new DefaultBindingResultSupport();
    this.bindingResultSupportAssignable = true;
  }

  /**
   * Creates a new {@link WebExchangeBindProblemResolver} with the specified problem format and
   * binding result support.
   *
   * @param problemFormat the problem format to use
   * @param bindingResultSupport the support for extracting bind results
   * @since 1.2.0
   * @deprecated since 3.1.0 as {@link ProblemBeanPostProcessor} now assigns collaborators after
   *     construction; use {@link #WebExchangeBindProblemResolver()}
   */
  @SuppressWarnings("removal")
  @Deprecated(since = "3.1.0", forRemoval = true)
  public WebExchangeBindProblemResolver(
      ProblemFormat problemFormat, BindingResultSupport bindingResultSupport) {
    super(WebExchangeBindException.class, problemFormat);
    this.bindingResultSupport = bindingResultSupport;
    this.bindingResultSupportAssignable = false;
  }

  /**
   * Replaces the {@link BindingResultSupport} used by this resolver, unless one was passed to the
   * constructor, in which case this method has no effect.
   *
   * @param bindingResultSupport the binding result support to use
   * @since 3.1.0
   */
  @Override
  public void setBindingResultSupport(BindingResultSupport bindingResultSupport) {
    if (bindingResultSupportAssignable) {
      this.bindingResultSupport = bindingResultSupport;
    }
  }

  /**
   * Replaces the HTTP status used for validation failures. Binding failures (e.g. a type mismatch)
   * are always resolved to {@link HttpStatus#BAD_REQUEST}.
   *
   * @param validationStatus the HTTP status code of validation failures
   * @since 3.2.0
   */
  @Override
  public void setValidationStatus(HttpStatusCode validationStatus) {
    this.validationStatus = validationStatus;
  }

  /**
   * Converts the {@link WebExchangeBindException} into a {@link Problem} with an {@code errors}
   * extension listing field/global validation violations extracted from its {@code BindingResult}.
   * The status is the configured validation status ({@link HttpStatus#BAD_REQUEST} by default),
   * unless any of the errors is a binding failure, which is always {@link HttpStatus#BAD_REQUEST}.
   *
   * @param context problem context (unused)
   * @param ex the triggering {@link WebExchangeBindException}
   * @param headers HTTP headers (unused)
   * @param status suggested status (ignored)
   * @return problem with validation detail and violations
   * @see org.springframework.validation.BindingResult
   * @since 3.0.0
   */
  @Override
  public Problem resolve(
      ProblemContext context, Exception ex, HttpHeaders headers, HttpStatusCode status) {
    WebExchangeBindException e = (WebExchangeBindException) ex;
    return Problem.builder()
        .status(ValidationStatusHelper.select(validationStatus, e.getBindingResult()).value())
        .detail(formatDetail(VALIDATION_FAILED_DETAIL))
        .extension(
            ViolationSupport.ERRORS_EXTENSION,
            bindingResultSupport.fetchViolations(e.getBindingResult()))
        .build();
  }
}
