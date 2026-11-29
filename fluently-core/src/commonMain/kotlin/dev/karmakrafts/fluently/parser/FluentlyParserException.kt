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

package dev.karmakrafts.fluently.parser

import dev.karmakrafts.fluently.FluentlyException
import dev.karmakrafts.fluently.util.TokenRange
import dev.karmakrafts.fluently.util.TokenRangeProvider

/**
 * Indicates invalid Fluent syntax or an error constructing the parsed element tree.
 *
 * @param message A description of the parsing failure.
 * @param cause The underlying failure, if any.
 * @property tokenRange Tokens associated with the failure, or [TokenRange.undefined] when unavailable.
 */
public class FluentlyParserException( // @formatter:off
    message: String?,
    cause: Throwable? = null,
    override val tokenRange: TokenRange = TokenRange.undefined
) : FluentlyException(message, cause), TokenRangeProvider // @formatter:on