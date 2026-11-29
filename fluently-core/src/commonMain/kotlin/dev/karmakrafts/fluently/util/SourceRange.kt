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

package dev.karmakrafts.fluently.util

import org.antlr.v4.kotlinruntime.ParserRuleContext
import org.antlr.v4.kotlinruntime.Token
import org.antlr.v4.kotlinruntime.tree.TerminalNode

/**
 * Source positions delimiting an element.
 *
 * Factories based on tokens use the starting positions of the first and last tokens;
 * [end] is not the character position after the last token's text.
 *
 * @property start Starting source position.
 * @property end Ending source position.
 */
public data class SourceRange( // @formatter:off
    public val start: SourceLocation,
    public val end: SourceLocation
) { // @formatter:on
    public companion object {
        /** A range with two unknown endpoints. */
        public val undefined: SourceRange = SourceRange(SourceLocation.undefined, SourceLocation.undefined)

        /** A range for an element created without source text. */
        public val synthetic: SourceRange = SourceRange(SourceLocation.synthetic, SourceLocation.synthetic)

        /** Returns a range with both endpoints at the start of [token]. */
        public fun fromToken(token: Token): SourceRange = SourceRange(
            SourceLocation.fromToken(token), SourceLocation.fromToken(token)
        )

        /** Returns the range of [node]'s token, as defined by [fromToken]. */
        public fun fromTerminalNode(node: TerminalNode): SourceRange = fromToken(node.symbol)

        /**
         * Returns a range from the starting positions of [context]'s start and stop tokens.
         * @throws IllegalArgumentException if either token is unavailable.
         */
        public fun fromContext(context: ParserRuleContext): SourceRange = SourceRange(
            SourceLocation.fromToken(requireNotNull(context.start)),
            SourceLocation.fromToken(requireNotNull(context.stop))
        )

        /** Returns a range with both endpoints at [location]. */
        public fun fromLocation(location: SourceLocation): SourceRange = SourceRange(location, location)
    }

    /** Whether either endpoint has an undefined coordinate. */
    inline val isUndefined: Boolean
        get() = start.isUndefined || end.isUndefined

    /** Whether either endpoint has a synthetic coordinate. */
    inline val isSynthetic: Boolean
        get() = start.isSynthetic || end.isSynthetic
}