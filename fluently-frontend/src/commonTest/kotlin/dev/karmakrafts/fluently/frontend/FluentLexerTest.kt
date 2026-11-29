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

package dev.karmakrafts.fluently.frontend

import org.antlr.v4.kotlinruntime.Token
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FluentLexerTest {
    @Test
    fun `Hide expression whitespace but preserve pattern whitespace`() {
        val tokens = tokenizeFluent("message = A { \$name } B").tokens
        val spaces = tokens.filter { it.type == FluentLexer.Tokens.WS }
        assertEquals(3, spaces.size)
        assertEquals(List(3) { Token.HIDDEN_CHANNEL }, spaces.map { it.channel })
        assertEquals(listOf(" ", " ", " "), tokens.filter {
            it.type == FluentLexer.Tokens.BLANK_INLINE
        }.map { it.text })
        assertEquals(listOf("A", "B"), tokens.filter { it.type == FluentLexer.Tokens.TEXT_CHAR }.map { it.text })
        assertEquals(Token.EOF, tokens.last().type)
    }

    @Test
    fun `Tokenize comments with and without content`() {
        val source = "#\n##\n###\n# Comment\n## Group\n### Resource"
        assertEquals(source.lines(), tokenizeFluent(source).tokens.filter {
            it.type == FluentLexer.Tokens.COMMENT
        }.map { it.text })
    }

    @Test
    fun `Restore value mode after nested placeables`() {
        val tokens = tokenizeFluent("message = { { \$name } } tail").tokens
        assertEquals(2, tokens.count { it.type == FluentLexer.Tokens.L_BRACE })
        assertEquals(2, tokens.count { it.type == FluentLexer.Tokens.R_BRACE })
        assertEquals("tail", tokens.filter { it.type == FluentLexer.Tokens.TEXT_CHAR }.joinToString("") { it.text!! })
    }

    @Test
    fun `Tokenize string escapes without interpreting their text`() {
        val source = "message = { \"\\u0041\\U01F600\\n\\r\\t\\\"\\\\\" }"
        val tokens = tokenizeFluent(source).tokens
        assertEquals(listOf("\\u0041", "\\U01F600"), tokens.filter {
            it.type == FluentLexer.Tokens.UNICODE_CHAR
        }.map { it.text })
        assertEquals(listOf("\\n", "\\r", "\\t", "\\\"", "\\\\"), tokens.filter {
            it.type == FluentLexer.Tokens.ESCAPED_CHAR
        }.map { it.text })
        parseFluent(source)
    }

    @Test
    fun `Reject line breaks and malformed escapes in strings`() {
        for (text in listOf("line\nbreak", "line\r\nbreak", "\\q", "\\u123", "\\U12345")) {
            assertFailsWith<AssertionError>(text) { tokenizeFluent("message = { \"$text\" }") }
        }
    }

    @Test
    fun `Do not treat closing braces as pattern text`() {
        val tokens = tokenizeFluent("message = stray }").tokens
        assertEquals(0, tokens.count { it.type == FluentLexer.Tokens.TEXT_CHAR && it.text == "}" })
        assertEquals(1, tokens.count { it.type == FluentLexer.Tokens.ERROR && it.text == "}" })
    }
}