/*
 * Copyright 2026 Karma Krafts & associates
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.karmakrafts.fluently.bundle

import dev.karmakrafts.fluently.FluentlyException

/**
 * Indicates an unsupported bundle version or a locale that cannot be resolved.
 *
 * @param message A description of the bundle failure.
 * @param cause The underlying failure, if any.
 */
public class FluentlyBundleException(message: String?, cause: Throwable? = null) : FluentlyException(message, cause)