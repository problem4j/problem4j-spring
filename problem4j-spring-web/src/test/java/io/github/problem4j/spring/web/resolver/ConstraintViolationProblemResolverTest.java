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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.problem4j.core.Problem;
import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.parameter.Violation;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

class ConstraintViolationProblemResolverTest {

  private ConstraintViolationProblemResolver resolver;

  @BeforeEach
  void beforeEach() {
    resolver = new ConstraintViolationProblemResolver();
  }

  @Test
  void givenDefaultConstructor_whenGetExceptionClass_thenReturnsConstraintViolationException() {
    assertThat(resolver.getExceptionClass()).isEqualTo(ConstraintViolationException.class);
  }

  @Test
  void givenExceptionWithNoViolations_whenResolve_thenReturnsBadRequestWithEmptyErrors() {
    ConstraintViolationException ex = new ConstraintViolationException(Set.of());

    Problem problem =
        resolver.resolve(ProblemContext.create(), ex, new HttpHeaders(), HttpStatus.BAD_REQUEST);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getDetail()).isEqualTo("Validation failed");
    assertThat(problem.getExtensions()).containsEntry("errors", List.of());
  }

  @Test
  void givenValidationStatus_whenResolve_thenReturnsValidationStatus() {
    resolver.setValidationStatus(HttpStatusCode.valueOf(422));

    Problem problem =
        resolver.resolve(
            ProblemContext.create(),
            new ConstraintViolationException(Set.of()),
            new HttpHeaders(),
            HttpStatus.BAD_REQUEST);

    assertThat(problem.getStatus()).isEqualTo(422);
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenExceptionWithViolation_whenResolve_thenIncludesViolationInErrors() {
    Path.Node node = mock(Path.Node.class);
    when(node.getName()).thenReturn("email");
    Path path = mock(Path.class);
    when(path.iterator()).thenReturn(List.of(node).iterator());
    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    when(violation.getPropertyPath()).thenReturn(path);
    when(violation.getMessage()).thenReturn("must not be blank");

    ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));

    Problem problem =
        resolver.resolve(ProblemContext.create(), ex, new HttpHeaders(), HttpStatus.BAD_REQUEST);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getDetail()).isEqualTo("Validation failed");
    assertThat((List<Violation>) problem.getExtensions().get("errors"))
        .containsExactly(new Violation("email", "must not be blank"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void givenUnorderedViolations_whenResolve_thenSortsErrorsByFieldThenMessage() {
    ConstraintViolationException ex =
        new ConstraintViolationException(
            Set.of(violation("zip", "b"), violation("age", "z"), violation("age", "a")));

    Problem problem =
        resolver.resolve(ProblemContext.create(), ex, new HttpHeaders(), HttpStatus.BAD_REQUEST);

    assertThat((List<Violation>) problem.getExtensions().get("errors"))
        .containsExactly(
            new Violation("age", "a"), new Violation("age", "z"), new Violation("zip", "b"));
  }

  private static ConstraintViolation<?> violation(String property, String message) {
    Path.Node node = mock(Path.Node.class);
    when(node.getName()).thenReturn(property);
    Path path = mock(Path.class);
    when(path.iterator()).thenAnswer(invocation -> List.of(node).iterator());
    ConstraintViolation<?> violation = mock(ConstraintViolation.class);
    when(violation.getPropertyPath()).thenReturn(path);
    when(violation.getMessage()).thenReturn(message);
    return violation;
  }
}
