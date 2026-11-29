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

package io.github.problem4j.spring.web.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.DetailFormat;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.DuplicateResolverPolicy;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.ErrorRecording;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.ExceptionHandling;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.ExceptionHandlingMode;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.ResolverCaching;
import io.github.problem4j.spring.web.autoconfigure.ProblemProperties.TracingSource;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

// These tests exist only to play with getters/setters and the deprecated constructors so they are
// not reported as uncovered while playing with test coverage.
@SuppressWarnings("removal")
class ProblemPropertiesTest {

  @Test
  void givenDeprecatedDefaultEnabledValues_whenRead_thenMatchDefaultEnabled() {
    assertThat(ResolverCaching.DEFAULT_ENABLED_VALUE)
        .isEqualTo(String.valueOf(ResolverCaching.DEFAULT_ENABLED));
  }

  @Test
  void givenNoArgConstructor_whenCreated_thenDefaultsApplied() {
    ProblemProperties properties = new ProblemProperties();

    assertThat(properties.isEnabled()).isTrue();
    assertThat(properties.getDetailFormat()).isEqualTo(DetailFormat.CAPITALIZED);
    assertThat(properties.getTracingHeaderName()).isNull();
    assertThat(properties.getTypeOverride()).isNull();
    assertThat(properties.getTitleOverride()).isNull();
    assertThat(properties.getInstanceOverride()).isNull();
    assertThat(properties.getExtensionOverrides()).isEmpty();
    assertThat(properties.getResolverCaching()).isNotNull();
    assertThat(properties.getDuplicateResolverPolicy()).isEqualTo(DuplicateResolverPolicy.FAIL);
    assertThat(properties.getResolverCaching().isEnabled())
        .isEqualTo(ResolverCaching.DEFAULT_ENABLED);
    assertThat(properties.getTracingSource()).isEqualTo(TracingSource.AUTO);
  }

  @Test
  void givenSetters_whenInvoked_thenValuesRoundTrip() {
    ProblemProperties properties = new ProblemProperties();
    ResolverCaching caching = new ResolverCaching();
    caching.setEnabled(true);

    properties.setEnabled(false);
    properties.setDetailFormat(DetailFormat.UPPERCASE);
    properties.setTracingHeaderName("X-Trace-Id");
    properties.setTypeOverride("type");
    properties.setTitleOverride("title");
    properties.setInstanceOverride("instance");
    Map<String, String> extensionOverrides = Map.of("traceId", "{context.traceId}");
    properties.setExtensionOverrides(extensionOverrides);
    properties.setDuplicateResolverPolicy(DuplicateResolverPolicy.FIRST);
    properties.setResolverCaching(caching);
    properties.setTracingSource(TracingSource.MICROMETER);

    assertThat(properties.isEnabled()).isFalse();
    assertThat(properties.getDetailFormat()).isEqualTo(DetailFormat.UPPERCASE);
    assertThat(properties.getTracingHeaderName()).isEqualTo("X-Trace-Id");
    assertThat(properties.getTypeOverride()).isEqualTo("type");
    assertThat(properties.getTitleOverride()).isEqualTo("title");
    assertThat(properties.getInstanceOverride()).isEqualTo("instance");
    assertThat(properties.getExtensionOverrides()).isSameAs(extensionOverrides);
    assertThat(properties.getResolverCaching()).isSameAs(caching);
    assertThat(properties.getDuplicateResolverPolicy()).isEqualTo(DuplicateResolverPolicy.FIRST);
    assertThat(properties.getResolverCaching().isEnabled()).isTrue();
    assertThat(properties.getTracingSource()).isEqualTo(TracingSource.MICROMETER);
  }

  @Test
  void givenNoArgConstructor_whenCreated_thenValidationStatusIsBadRequest() {
    assertThat(new ProblemProperties().getValidationStatus()).isEqualTo(400);
  }

  @ParameterizedTest
  @ValueSource(ints = {400, 422, 499})
  void givenClientErrorStatus_whenSetValidationStatus_thenValueRoundTrips(int status) {
    ProblemProperties properties = new ProblemProperties();

    properties.setValidationStatus(status);

    assertThat(properties.getValidationStatus()).isEqualTo(status);
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 399, 500, 0, -1})
  void givenNonClientErrorStatus_whenSetValidationStatus_thenThrows(int status) {
    ProblemProperties properties = new ProblemProperties();

    assertThatThrownBy(() -> properties.setValidationStatus(status))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("problem4j.validation-status");
    assertThat(properties.getValidationStatus()).isEqualTo(400);
  }

  @Test
  void givenValidationStatusProperty_whenBound_thenValidationStatusIsSet() {
    ProblemProperties properties =
        new Binder(new MapConfigurationPropertySource(Map.of("problem4j.validation-status", "422")))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getValidationStatus()).isEqualTo(422);
  }

  @ParameterizedTest
  @CsvSource({"auto, AUTO", "simple, SIMPLE", "micrometer, MICROMETER", "MICROMETER, MICROMETER"})
  void givenTracingSourceProperty_whenBound_thenTracingSourceIsSet(
      String value, TracingSource expected) {
    ProblemProperties properties =
        new Binder(new MapConfigurationPropertySource(Map.of("problem4j.tracing-source", value)))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getTracingSource()).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"fail, FAIL", "first, FIRST", "last, LAST", "LAST, LAST"})
  void givenDuplicateResolverPolicyProperty_whenBound_thenPolicyIsSet(
      String value, DuplicateResolverPolicy expected) {
    ProblemProperties properties =
        new Binder(
                new MapConfigurationPropertySource(
                    Map.of("problem4j.duplicate-resolver-policy", value)))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getDuplicateResolverPolicy()).isEqualTo(expected);
  }

  @Test
  void
      givenNoExceptionHandlingProperties_whenCreated_thenAdviceModeAndUnknownExceptionsByDefault() {
    ProblemProperties properties = new ProblemProperties();

    assertThat(properties.getExceptionHandling().getMode()).isEqualTo(ExceptionHandlingMode.ADVICE);
    assertThat(properties.getExceptionHandling().isUnknownExceptions()).isTrue();
  }

  @ParameterizedTest
  @CsvSource({"advice, ADVICE, true", "fallback, FALLBACK, false", "FALLBACK, FALLBACK, true"})
  void givenExceptionHandlingProperties_whenBound_thenModeAndUnknownExceptionsAreSet(
      String mode, ExceptionHandlingMode expected, boolean unknownExceptions) {
    ProblemProperties properties =
        new Binder(
                new MapConfigurationPropertySource(
                    Map.of(
                        "problem4j.exception-handling.mode",
                        mode,
                        "problem4j.exception-handling.unknown-exceptions",
                        String.valueOf(unknownExceptions))))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getExceptionHandling().getMode()).isEqualTo(expected);
    assertThat(properties.getExceptionHandling().isUnknownExceptions())
        .isEqualTo(unknownExceptions);
  }

  @Test
  void givenExceptionHandling_whenSetterInvoked_thenValueRoundTrips() {
    ProblemProperties properties = new ProblemProperties();
    ExceptionHandling exceptionHandling = new ExceptionHandling();
    exceptionHandling.setMode(ExceptionHandlingMode.FALLBACK);
    exceptionHandling.setUnknownExceptions(false);

    properties.setExceptionHandling(exceptionHandling);

    assertThat(properties.getExceptionHandling()).isSameAs(exceptionHandling);
    assertThat(properties.getExceptionHandling().getMode())
        .isEqualTo(ExceptionHandlingMode.FALLBACK);
    assertThat(properties.getExceptionHandling().isUnknownExceptions()).isFalse();
  }

  @Test
  void givenExtensionOverridesProperties_whenBound_thenNamesAndOrderArePreserved() {
    Map<String, String> source = new LinkedHashMap<>();
    source.put("problem4j.extension-overrides.traceId", "{context.traceId}");
    source.put("problem4j.extension-overrides[app.version]", "1.0");
    source.put("problem4j.extension-overrides.code", "{problem.status}");

    ProblemProperties properties =
        new Binder(new MapConfigurationPropertySource(source))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getExtensionOverrides())
        .containsExactly(
            entry("traceId", "{context.traceId}"),
            entry("app.version", "1.0"),
            entry("code", "{problem.status}"));
  }

  @Test
  void givenNoArgConstructor_whenCreated_thenObservationErrorsDefaultApplied() {
    ProblemProperties properties = new ProblemProperties();

    assertThat(properties.getObservationErrors()).isEqualTo(ErrorRecording.SERVER);
  }

  @Test
  void givenObservationErrorsSetter_whenInvoked_thenValueRoundTrips() {
    ProblemProperties properties = new ProblemProperties();

    properties.setObservationErrors(ErrorRecording.ALL);

    assertThat(properties.getObservationErrors()).isEqualTo(ErrorRecording.ALL);
  }

  @ParameterizedTest
  @CsvSource({"none, NONE", "server, SERVER", "all, ALL", "ALL, ALL"})
  void givenObservationErrorsProperty_whenBound_thenErrorRecordingIsSet(
      String value, ErrorRecording expected) {
    ProblemProperties properties =
        new Binder(
                new MapConfigurationPropertySource(Map.of("problem4j.observation-errors", value)))
            .bind("problem4j", ProblemProperties.class)
            .get();

    assertThat(properties.getObservationErrors()).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({
    "NONE, 400, false",
    "NONE, 500, false",
    "SERVER, 400, false",
    "SERVER, 422, false",
    "SERVER, 500, true",
    "SERVER, 503, true",
    "SERVER, 599, true",
    "SERVER, 600, false",
    "ALL, 200, true",
    "ALL, 400, true",
    "ALL, 500, true"
  })
  void givenErrorRecording_whenMatchingStatus_thenRecordsExpectedStatuses(
      ErrorRecording recordErrors, int status, boolean expected) {
    assertThat(recordErrors.matches(status)).isEqualTo(expected);
  }

  @Test
  void givenDeprecatedConstructor_whenAllArgsProvided_thenValuesApplied() {
    ResolverCaching caching = new ResolverCaching(true);

    ProblemProperties properties =
        new ProblemProperties(
            false, DetailFormat.LOWERCASE, "X-Trace-Id", "t", "ti", "in", caching);

    assertThat(properties.isEnabled()).isFalse();
    assertThat(properties.getDetailFormat()).isEqualTo(DetailFormat.LOWERCASE);
    assertThat(properties.getTracingHeaderName()).isEqualTo("X-Trace-Id");
    assertThat(properties.getTypeOverride()).isEqualTo("t");
    assertThat(properties.getTitleOverride()).isEqualTo("ti");
    assertThat(properties.getInstanceOverride()).isEqualTo("in");
    assertThat(properties.getExtensionOverrides()).isEmpty();
    assertThat(properties.getResolverCaching()).isSameAs(caching);
    assertThat(properties.getResolverCaching().isEnabled()).isTrue();
  }

  @Test
  void givenDeprecatedConstructor_whenResolverCachingNull_thenDefaultRetained() {
    ProblemProperties properties =
        new ProblemProperties(true, DetailFormat.CAPITALIZED, null, null, null, null, null);

    assertThat(properties.getResolverCaching()).isNotNull();
    assertThat(properties.getResolverCaching().isEnabled())
        .isEqualTo(ResolverCaching.DEFAULT_ENABLED);
  }

  @Test
  void givenResolverCachingNoArgConstructor_whenCreated_thenDefaultEnabled() {
    ResolverCaching caching = new ResolverCaching();

    assertThat(caching.isEnabled()).isEqualTo(ResolverCaching.DEFAULT_ENABLED);
  }

  @Test
  void givenResolverCachingSetter_whenInvoked_thenValueRoundTrips() {
    ResolverCaching caching = new ResolverCaching();

    caching.setEnabled(true);

    assertThat(caching.isEnabled()).isTrue();
  }

  @Test
  void givenResolverCachingDeprecatedConstructor_whenCreated_thenValueApplied() {
    ResolverCaching caching = new ResolverCaching(true);

    assertThat(caching.isEnabled()).isTrue();
  }

  @Test
  void givenDetailFormatConstants_whenRead_thenExpectedTokens() {
    assertThat(DetailFormat.LOWERCASE).isEqualTo("lowercase");
    assertThat(DetailFormat.CAPITALIZED).isEqualTo("capitalized");
    assertThat(DetailFormat.UPPERCASE).isEqualTo("uppercase");
  }
}
