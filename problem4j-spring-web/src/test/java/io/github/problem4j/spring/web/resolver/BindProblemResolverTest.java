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

import static io.github.problem4j.spring.web.parameter.ViolationSupport.ERRORS_EXTENSION;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.problem4j.core.Problem;
import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.ProblemFormat;
import io.github.problem4j.spring.web.parameter.Violation;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

class BindProblemResolverTest {

  private final List<Violation> constructorViolations =
      List.of(new Violation("field", "constructor"));
  private final List<Violation> customViolations = List.of(new Violation("field", "custom"));

  @Test
  void givenDefaultConstructor_whenSetBindingResultSupport_thenUsesNewSupport() throws Exception {
    BindProblemResolver resolver = new BindProblemResolver();
    resolver.setBindingResultSupport(result -> customViolations);

    assertThat(resolve(resolver).getExtensions()).containsEntry(ERRORS_EXTENSION, customViolations);
  }

  @Test
  @SuppressWarnings("removal")
  void givenSupportPassedToConstructor_whenSetBindingResultSupport_thenKeepsConstructorSupport()
      throws Exception {
    BindProblemResolver resolver =
        new BindProblemResolver(ProblemFormat.identity(), result -> constructorViolations);
    resolver.setBindingResultSupport(result -> customViolations);

    assertThat(resolve(resolver).getExtensions())
        .containsEntry(ERRORS_EXTENSION, constructorViolations);
  }

  @Test
  @SuppressWarnings("removal")
  void givenOnlyProblemFormatPassedToConstructor_whenSetBindingResultSupport_thenUsesNewSupport()
      throws Exception {
    BindProblemResolver resolver = new BindProblemResolver(ProblemFormat.identity());
    resolver.setBindingResultSupport(result -> customViolations);

    assertThat(resolve(resolver).getExtensions()).containsEntry(ERRORS_EXTENSION, customViolations);
  }

  @Test
  void givenDefaultConstructor_whenResolve_thenReturnsBadRequest() throws Exception {
    assertThat(resolve(new BindProblemResolver()).getStatus()).isEqualTo(400);
  }

  @Test
  void givenValidationStatus_whenResolveValidationError_thenReturnsValidationStatus()
      throws Exception {
    BindProblemResolver resolver = new BindProblemResolver();
    resolver.setValidationStatus(HttpStatusCode.valueOf(422));

    BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "target");
    result.addError(new FieldError("target", "name", null, false, null, null, "must not be blank"));

    assertThat(resolve(resolver, result).getStatus()).isEqualTo(422);
  }

  @Test
  void givenValidationStatus_whenResolveGlobalError_thenReturnsValidationStatus() throws Exception {
    BindProblemResolver resolver = new BindProblemResolver();
    resolver.setValidationStatus(HttpStatusCode.valueOf(422));

    BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "target");
    result.addError(new ObjectError("target", "always invalid"));

    assertThat(resolve(resolver, result).getStatus()).isEqualTo(422);
  }

  @Test
  void givenValidationStatus_whenResolveBindingFailure_thenReturnsBadRequest() throws Exception {
    BindProblemResolver resolver = new BindProblemResolver();
    resolver.setValidationStatus(HttpStatusCode.valueOf(422));

    BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "target");
    result.addError(new FieldError("target", "number", "abc", true, null, null, "type mismatch"));

    assertThat(resolve(resolver, result).getStatus()).isEqualTo(400);
  }

  @Test
  void givenValidationStatus_whenResolveBindingFailureWithValidationError_thenReturnsBadRequest()
      throws Exception {
    BindProblemResolver resolver = new BindProblemResolver();
    resolver.setValidationStatus(HttpStatusCode.valueOf(422));

    BeanPropertyBindingResult result = new BeanPropertyBindingResult(new Object(), "target");
    result.addError(new FieldError("target", "name", null, false, null, null, "must not be blank"));
    result.addError(new FieldError("target", "number", "abc", true, null, null, "type mismatch"));

    assertThat(resolve(resolver, result).getStatus()).isEqualTo(400);
  }

  private Problem resolve(BindProblemResolver resolver) throws Exception {
    return resolve(resolver, new BeanPropertyBindingResult(new Object(), "target"));
  }

  private Problem resolve(BindProblemResolver resolver, BeanPropertyBindingResult result)
      throws Exception {
    return resolver.resolve(
        ProblemContext.create(),
        new BindException(result),
        new HttpHeaders(),
        HttpStatus.BAD_REQUEST);
  }
}
