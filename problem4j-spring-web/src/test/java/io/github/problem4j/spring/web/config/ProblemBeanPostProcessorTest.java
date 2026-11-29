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

package io.github.problem4j.spring.web.config;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.problem4j.core.Problem;
import io.github.problem4j.core.ProblemContext;
import io.github.problem4j.spring.web.ProblemFormat;
import io.github.problem4j.spring.web.TypeNameMapper;
import io.github.problem4j.spring.web.aware.BindingResultSupportAware;
import io.github.problem4j.spring.web.aware.MethodParameterSupportAware;
import io.github.problem4j.spring.web.aware.MethodValidationResultSupportAware;
import io.github.problem4j.spring.web.aware.ProblemFormatAware;
import io.github.problem4j.spring.web.aware.TypeNameMapperAware;
import io.github.problem4j.spring.web.aware.ValidationStatusAware;
import io.github.problem4j.spring.web.parameter.BindingResultSupport;
import io.github.problem4j.spring.web.parameter.DefaultBindingResultSupport;
import io.github.problem4j.spring.web.parameter.MethodParameterSupport;
import io.github.problem4j.spring.web.parameter.MethodValidationResultSupport;
import io.github.problem4j.spring.web.parameter.Violation;
import io.github.problem4j.spring.web.resolver.TypeMismatchProblemResolver;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.validation.BindingResult;
import org.springframework.validation.method.MethodValidationResult;

class ProblemBeanPostProcessorTest {

  private final ProblemFormat problemFormat =
      detail -> detail == null ? null : detail.toUpperCase();
  private final TypeNameMapper typeNameMapper = type -> Optional.of("mapped");
  private final BindingResultSupport bindingResultSupport = new DefaultBindingResultSupport();
  private final MethodValidationResultSupport methodValidationResultSupport = result -> List.of();
  private final MethodParameterSupport methodParameterSupport = parameter -> Optional.empty();

  private final ProblemBeanPostProcessor processor =
      ProblemBeanPostProcessor.builder()
          .problemFormat(supplier(problemFormat))
          .typeNameMapper(supplier(typeNameMapper))
          .bindingResultSupport(supplier(bindingResultSupport))
          .methodValidationResultSupport(supplier(methodValidationResultSupport))
          .methodParameterSupport(supplier(methodParameterSupport))
          .build();

  @Test
  void givenBeanImplementingEveryAwareInterface_whenPostProcess_thenInjectsEveryCollaborator() {
    StubAware bean = new StubAware();

    Object result = processor.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
    assertThat(bean.problemFormat).isSameAs(problemFormat);
    assertThat(bean.typeNameMapper).isSameAs(typeNameMapper);
    assertThat(bean.bindingResultSupport).isSameAs(bindingResultSupport);
    assertThat(bean.methodValidationResultSupport).isSameAs(methodValidationResultSupport);
    assertThat(bean.methodParameterSupport).isSameAs(methodParameterSupport);
  }

  @Test
  void givenValidationStatusSupplier_whenPostProcess_thenInjectsValidationStatus() {
    ProblemBeanPostProcessor validationStatusProcessor =
        ProblemBeanPostProcessor.builder()
            .validationStatus(() -> HttpStatusCode.valueOf(422))
            .build();
    StubValidationStatusAware bean = new StubValidationStatusAware();

    validationStatusProcessor.postProcessBeforeInitialization(bean, "bean");

    assertThat(bean.validationStatus).isEqualTo(HttpStatusCode.valueOf(422));
  }

  @Test
  void givenNoValidationStatusSupplier_whenPostProcess_thenValidationStatusNotInjected() {
    StubValidationStatusAware bean = new StubValidationStatusAware();

    ProblemBeanPostProcessor.builder().build().postProcessBeforeInitialization(bean, "bean");

    assertThat(bean.validationStatus).isNull();
  }

  @Test
  void
      givenBeanImplementingOnlyOneAwareInterface_whenPostProcess_thenInjectsOnlyThatCollaborator() {
    StubProblemFormatAware bean = new StubProblemFormatAware();

    Object result = processor.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
    assertThat(bean.problemFormat).isSameAs(problemFormat);
  }

  @Test
  void givenResolverWithDefaultConstructor_whenPostProcess_thenUsesInjectedCollaborators() {
    TypeMismatchProblemResolver resolver = new TypeMismatchProblemResolver();

    processor.postProcessBeforeInitialization(resolver, "resolver");

    Problem problem = resolveTypeMismatch(resolver);
    assertThat(problem.getDetail()).isEqualTo("TYPE MISMATCH");
    assertThat(problem.getExtensions()).containsEntry("kind", "mapped");
  }

  @Test
  @SuppressWarnings("removal")
  void givenResolverWithCollaboratorsPassedToConstructor_whenPostProcess_thenKeepsThem() {
    TypeMismatchProblemResolver resolver =
        new TypeMismatchProblemResolver(
            ProblemFormat.identity(), type -> Optional.of("constructor"));

    processor.postProcessBeforeInitialization(resolver, "resolver");

    Problem problem = resolveTypeMismatch(resolver);
    assertThat(problem.getDetail()).isEqualTo("Type mismatch");
    assertThat(problem.getExtensions()).containsEntry("kind", "constructor");
  }

  @Test
  void givenNonAwareBean_whenPostProcess_thenReturnsBeanUnchanged() {
    Object bean = new Object();

    Object result = processor.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
  }

  @Test
  void givenNonAwareBean_whenPostProcess_thenNoCollaboratorSupplierQueried() {
    ProblemBeanPostProcessor failing =
        ProblemBeanPostProcessor.builder()
            .problemFormat(failingSupplier())
            .typeNameMapper(failingSupplier())
            .bindingResultSupport(failingSupplier())
            .methodValidationResultSupport(failingSupplier())
            .methodParameterSupport(failingSupplier())
            .build();
    Object bean = new Object();

    Object result = failing.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
  }

  @Test
  void givenAwareBeanForAbsentCollaborator_whenPostProcess_thenOtherSuppliersNotQueried() {
    ProblemBeanPostProcessor partial =
        ProblemBeanPostProcessor.builder()
            .problemFormat(supplier(problemFormat))
            .typeNameMapper(failingSupplier())
            .bindingResultSupport(failingSupplier())
            .methodValidationResultSupport(failingSupplier())
            .methodParameterSupport(failingSupplier())
            .build();
    StubProblemFormatAware bean = new StubProblemFormatAware();

    partial.postProcessBeforeInitialization(bean, "bean");

    assertThat(bean.problemFormat).isSameAs(problemFormat);
  }

  @Test
  void givenAllCollaboratorSuppliersEmpty_whenPostProcess_thenNoCollaboratorInjected() {
    ProblemBeanPostProcessor empty =
        ProblemBeanPostProcessor.builder()
            .problemFormat(emptySupplier())
            .typeNameMapper(emptySupplier())
            .bindingResultSupport(emptySupplier())
            .methodValidationResultSupport(emptySupplier())
            .methodParameterSupport(emptySupplier())
            .build();
    StubAware bean = new StubAware();

    Object result = empty.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
    assertThat(bean.problemFormat).isNull();
    assertThat(bean.typeNameMapper).isNull();
    assertThat(bean.bindingResultSupport).isNull();
    assertThat(bean.methodValidationResultSupport).isNull();
    assertThat(bean.methodParameterSupport).isNull();
  }

  @Test
  void givenBuilderWithoutSuppliers_whenPostProcess_thenNoCollaboratorInjected() {
    ProblemBeanPostProcessor defaults = ProblemBeanPostProcessor.builder().build();
    StubAware bean = new StubAware();

    Object result = defaults.postProcessBeforeInitialization(bean, "bean");

    assertThat(result).isSameAs(bean);
    assertThat(bean.problemFormat).isNull();
    assertThat(bean.typeNameMapper).isNull();
    assertThat(bean.bindingResultSupport).isNull();
    assertThat(bean.methodValidationResultSupport).isNull();
    assertThat(bean.methodParameterSupport).isNull();
  }

  @Test
  void givenBuilderWithOnlyOneSupplier_whenPostProcess_thenInjectsOnlyThatCollaborator() {
    ProblemBeanPostProcessor partial =
        ProblemBeanPostProcessor.builder().typeNameMapper(supplier(typeNameMapper)).build();
    StubAware bean = new StubAware();

    partial.postProcessBeforeInitialization(bean, "bean");

    assertThat(bean.typeNameMapper).isSameAs(typeNameMapper);
    assertThat(bean.problemFormat).isNull();
    assertThat(bean.bindingResultSupport).isNull();
    assertThat(bean.methodValidationResultSupport).isNull();
    assertThat(bean.methodParameterSupport).isNull();
  }

  @Nested
  class DebugLogging {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ProblemBeanPostProcessor.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private final ProblemBeanPostProcessor debugProcessor =
        ProblemBeanPostProcessor.builder()
            .problemFormat(supplier(new NamedProblemFormat()))
            .typeNameMapper(supplier(new NamedTypeNameMapper()))
            .bindingResultSupport(supplier(new NamedBindingResultSupport()))
            .methodValidationResultSupport(supplier(new NamedMethodValidationResultSupport()))
            .methodParameterSupport(supplier(new NamedMethodParameterSupport()))
            .build();

    @BeforeEach
    void attachAppender() {
      appender.start();
      logger.addAppender(appender);
      logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void detachAppender() {
      logger.setLevel(null);
      logger.detachAppender(appender);
      appender.stop();
    }

    @Test
    void givenSingleCollaborator_whenPostProcess_thenLogsSingleName() {
      debugProcessor.postProcessBeforeInitialization(new StubProblemFormatAware(), "bean");

      assertThat(appender.list)
          .singleElement()
          .extracting(ILoggingEvent::getFormattedMessage)
          .isEqualTo(
              "Enhanced 'bean' ["
                  + StubProblemFormatAware.class.getName()
                  + "] bean with NamedProblemFormat");
    }

    @Test
    void givenTwoCollaborators_whenPostProcess_thenJoinsNamesWithAnd() {
      debugProcessor.postProcessBeforeInitialization(
          new StubProblemFormatAndTypeNameAware(), "bean");

      assertThat(appender.list)
          .singleElement()
          .extracting(ILoggingEvent::getFormattedMessage)
          .isEqualTo(
              "Enhanced 'bean' ["
                  + StubProblemFormatAndTypeNameAware.class.getName()
                  + "] bean with NamedProblemFormat and NamedTypeNameMapper");
    }

    @Test
    void givenThreeOrMoreCollaborators_whenPostProcess_thenJoinsNamesWithCommasAndTrailingAnd() {
      debugProcessor.postProcessBeforeInitialization(new StubAware(), "bean");

      assertThat(appender.list)
          .singleElement()
          .extracting(ILoggingEvent::getFormattedMessage)
          .isEqualTo(
              "Enhanced 'bean' ["
                  + StubAware.class.getName()
                  + "] bean with NamedProblemFormat, NamedTypeNameMapper,"
                  + " NamedBindingResultSupport, NamedMethodValidationResultSupport and"
                  + " NamedMethodParameterSupport");
    }

    @Test
    void givenNonAwareBean_whenPostProcess_thenLogsNothing() {
      debugProcessor.postProcessBeforeInitialization(new Object(), "bean");

      assertThat(appender.list).isEmpty();
    }
  }

  private static <T> Supplier<@Nullable T> supplier(T value) {
    return () -> value;
  }

  private static <T> Supplier<@Nullable T> failingSupplier() {
    return () -> {
      throw new AssertionError("collaborator should not be queried");
    };
  }

  private static <T> Supplier<@Nullable T> emptySupplier() {
    return () -> null;
  }

  private Problem resolveTypeMismatch(TypeMismatchProblemResolver resolver) {
    return resolver.resolve(
        ProblemContext.create(),
        new TypeMismatchException("42", Integer.class),
        new HttpHeaders(),
        HttpStatusCode.valueOf(400));
  }

  @NullMarked
  private static final class NamedProblemFormat implements ProblemFormat {
    @Override
    public @Nullable String formatDetail(@Nullable String detail) {
      return detail;
    }
  }

  @NullMarked
  private static final class NamedTypeNameMapper implements TypeNameMapper {
    @Override
    public Optional<String> map(@Nullable Class<?> type) {
      return Optional.empty();
    }
  }

  @NullMarked
  private static final class NamedBindingResultSupport implements BindingResultSupport {
    @Override
    public List<Violation> fetchViolations(BindingResult result) {
      return List.of();
    }
  }

  @NullMarked
  private static final class NamedMethodValidationResultSupport
      implements MethodValidationResultSupport {
    @Override
    public List<Violation> fetchViolations(MethodValidationResult result) {
      return List.of();
    }
  }

  @NullMarked
  private static final class NamedMethodParameterSupport implements MethodParameterSupport {
    @Override
    public Optional<String> findParameterName(@Nullable MethodParameter parameter) {
      return Optional.empty();
    }
  }

  @NullMarked
  private static final class StubProblemFormatAndTypeNameAware
      implements ProblemFormatAware, TypeNameMapperAware {

    private @Nullable ProblemFormat problemFormat;
    private @Nullable TypeNameMapper typeNameMapper;

    @Override
    public void setProblemFormat(ProblemFormat problemFormat) {
      this.problemFormat = problemFormat;
    }

    @Override
    public void setTypeNameMapper(TypeNameMapper typeNameMapper) {
      this.typeNameMapper = typeNameMapper;
    }
  }

  @NullMarked
  private static final class StubValidationStatusAware implements ValidationStatusAware {

    private @Nullable HttpStatusCode validationStatus;

    @Override
    public void setValidationStatus(HttpStatusCode validationStatus) {
      this.validationStatus = validationStatus;
    }
  }

  @NullMarked
  private static final class StubProblemFormatAware implements ProblemFormatAware {

    private @Nullable ProblemFormat problemFormat;

    @Override
    public void setProblemFormat(ProblemFormat problemFormat) {
      this.problemFormat = problemFormat;
    }
  }

  @NullMarked
  private static final class StubAware
      implements ProblemFormatAware,
          TypeNameMapperAware,
          BindingResultSupportAware,
          MethodValidationResultSupportAware,
          MethodParameterSupportAware {

    private @Nullable ProblemFormat problemFormat;
    private @Nullable TypeNameMapper typeNameMapper;
    private @Nullable BindingResultSupport bindingResultSupport;
    private @Nullable MethodValidationResultSupport methodValidationResultSupport;
    private @Nullable MethodParameterSupport methodParameterSupport;

    @Override
    public void setProblemFormat(ProblemFormat problemFormat) {
      this.problemFormat = problemFormat;
    }

    @Override
    public void setTypeNameMapper(TypeNameMapper typeNameMapper) {
      this.typeNameMapper = typeNameMapper;
    }

    @Override
    public void setBindingResultSupport(BindingResultSupport bindingResultSupport) {
      this.bindingResultSupport = bindingResultSupport;
    }

    @Override
    public void setMethodValidationResultSupport(
        MethodValidationResultSupport methodValidationResultSupport) {
      this.methodValidationResultSupport = methodValidationResultSupport;
    }

    @Override
    public void setMethodParameterSupport(MethodParameterSupport methodParameterSupport) {
      this.methodParameterSupport = methodParameterSupport;
    }
  }
}
