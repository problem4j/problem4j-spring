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

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

/** Selects the HTTP status of validation failures. */
final class ValidationStatusHelper {

  static final HttpStatusCode DEFAULT_STATUS = HttpStatus.BAD_REQUEST;

  private ValidationStatusHelper() {}

  /**
   * Binding failures (e.g. a type mismatch) mean that the request is malformed, which is always
   * {@code 400 Bad Request}, regardless of the configured status of validation failures.
   */
  static HttpStatusCode select(HttpStatusCode validationStatus, BindingResult result) {
    if (result.getFieldErrors().stream().anyMatch(FieldError::isBindingFailure)) {
      return DEFAULT_STATUS;
    }
    return validationStatus;
  }
}
