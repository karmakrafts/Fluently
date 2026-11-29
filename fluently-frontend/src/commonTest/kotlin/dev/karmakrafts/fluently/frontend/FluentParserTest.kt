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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class FluentParserTest {
    @Test
    fun parseExampleCode() {
        val entries = parseFluent(FLUENT_EXAMPLE).entry()
        assertEquals(9, entries.size)
        assertEquals(2, entries.count { it.COMMENT() != null })
        assertEquals(1, entries.count { it.term() != null })
        assertEquals(6, entries.count { it.message() != null })
    }

    @Test
    fun parseEmptyResourcesAndComments() {
        for (source in listOf("", "\n\n", "#\n##\n###", "# Comment\n## Group\n### Resource\n")) {
            val file = parseFluent(source)
            assertEquals(if ('#' in source) 3 else 0, file.entry().size, source)
        }
    }

    @Test
    fun preserveMessageTextAndEntryBoundaries() {
        val entries = parseFluent("hello = Hello, 世界!\nnext = Goodbye").entry()
        assertEquals(listOf("hello", "next"), entries.map { it.message()!!.IDENT().text })
        assertEquals("Hello, 世界!", entries[0].message()!!.pattern()!!.text)
        assertEquals("Goodbye", entries[1].message()!!.pattern()!!.text)
    }

    @Test
    fun parseTermsAndAttributes() {
        val entries = parseFluent("-brand = Brand\n    .gender = feminine\nbutton =\n    .label = Open").entry()
        val term = assertNotNull(entries[0].term())
        assertEquals("brand", term.IDENT().text)
        assertEquals("Brand", term.pattern()!!.text)
        assertEquals("gender", term.attribute().single().IDENT().text)
        assertEquals("feminine", term.attribute().single().pattern()!!.text)
        val message = assertNotNull(entries[1].message())
        assertNull(message.pattern())
        assertEquals("Open", message.attribute().single().pattern()!!.text)
    }

    @Test
    fun preserveValuelessEntryExtension() {
        val entries = parseFluent("message\n-term\nwith-attribute = Value\n    .empty").entry()
        assertNull(entries[0].message()!!.pattern())
        assertNull(entries[1].term()!!.pattern())
        assertNull(entries[2].message()!!.attribute().single().pattern())
    }

    @Test
    fun parseMultilinePatternsWithLfAndCrlf() {
        for (newline in listOf("\n", "\r\n")) {
            val source = "message = First\n    Second\n    Third\nnext = Last".replace("\n", newline)
            val entries = parseFluent(source).entry()
            assertEquals(2, entries.size, source)
            val elements = entries[0].message()!!.pattern()!!.patternElement()
            assertEquals("First", elements[0].inlineText()!!.text)
            assertEquals(listOf("Second", "Third"), elements.drop(1).map { it.blockText()!!.inlineText().text })
        }
    }

    @Test
    fun parseInlineExpressions() {
        val expressions = listOf(
            $$"$name",
            "message",
            "message.attribute",
            "-term",
            "-term.attribute",
            "-42",
            "3.14",
            "\"\"",
            "\"Hello {world}\"",
            $$"NUMBER($value)",
            "-term(case: \"accusative\")",
            "FUNC()",
            "FUNC(1, 2,)",
            $$"{ $nested }",
            $$"FUNC(option: $value)"
        )
        for (expression in expressions) {
            val pattern = parseFluent("message = { $expression }").entry().single().message()!!.pattern()!!
            val placeable = assertNotNull(pattern.patternElement().single().inlinePlaceable(), expression)
            assertNotNull(placeable.inlineExpression(), expression)
        }
    }

    @Test
    fun preservePositionalAndNamedArgumentStructure() {
        val source = $$"message = { FUNC($value, -2.5, option: \"long\", dynamic: $setting,) }"
        val expression = parseFluent(source).entry()
            .single()
            .message()!!
            .pattern()!!
            .patternElement()
            .single()
            .inlinePlaceable()!!
            .inlineExpression()!!
        val function = assertNotNull(expression.functionReference())
        assertEquals("FUNC", function.IDENT().text)
        val arguments = function.callArguments().argumentList()!!.argument()
        assertEquals(4, arguments.size)
        assertEquals("value", arguments[0].inlineExpression()!!.variableReference()!!.IDENT().text)
        val number = arguments[1].inlineExpression()!!.numberLiteral()!!
        assertNotNull(number.MINUS())
        assertEquals("2.5", number.NUMBER().text)
        val option = assertNotNull(arguments[2].namedArgument())
        assertEquals("option", option.IDENT().text)
        assertEquals("\"long\"", option.inlineExpression().stringLiteral()!!.text)
        val dynamic = assertNotNull(arguments[3].namedArgument())
        assertEquals("dynamic", dynamic.IDENT().text)
        assertEquals("setting", dynamic.inlineExpression().variableReference()!!.IDENT().text)
    }

    @Test
    fun parseBlockPlaceablesAndResumeTextAfterwards() {
        val source = $$"message =\n    { $name } suffix\nnext = Last"
        val entries = parseFluent(source).entry()
        assertEquals(2, entries.size)
        val elements = entries[0].message()!!.pattern()!!.patternElement()
        val placeable = assertNotNull(elements[0].blockPlaceable()).inlinePlaceable()
        assertEquals("name", placeable.inlineExpression()!!.variableReference()!!.IDENT().text)
        assertEquals(" suffix", elements[1].inlineText()!!.text)
    }

    @Test
    fun parseSelectVariantsAndDefaultInEitherPosition() {
        for (variants in listOf("    [one] One\n   *[other] Other", "   *[other] Other\n    [1] One")) {
            for (newline in listOf("\n", "\r\n")) {
                val source = $$"message = { $count ->\n$$variants\n}".replace("\n", newline)
                val message = parseFluent(source).entry().single().message()!!
                val select = message.pattern()!!.patternElement().single().inlinePlaceable()!!.selectExpression()!!
                assertEquals("count", select.inlineExpression().variableReference()!!.IDENT().text)
                assertEquals(1, select.variantList().variant().size)
                assertEquals("other", select.variantList().defaultVariant().variantKey().IDENT()!!.text)
            }
        }
    }

    @Test
    fun rejectMalformedExpressionsAndIncompleteResources() {
        val sources = listOf(
            "message = { }",
            "message = { $ }",
            $$"message = { $name",
            "message = stray }",
            "message = { 1. }",
            "message = { FUNC(,) }",
            "message = { FUNC(1,,2) }",
            "message = { \"unterminated }",
            "message = { \"line\nbreak\" }",
            "message = { \"bad\\q\" }",
            "message = { \"bad\\u123\" }",
            $$"message = { $n ->\n    [one] One\n}",
            $$"message = { $n ->\n   *[one] One\n   *[other] Other\n}",
            "message = Value\n@invalid"
        )
        for (source in sources) {
            assertFailsWith<AssertionError>(source) { parseFluent(source) }
        }
    }
}