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

package dev.karmakrafts.fluently

import dev.karmakrafts.fluently.eval.FluentlyEvaluationException
import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.expr.ExprType
import dev.karmakrafts.fluently.expr.number
import dev.karmakrafts.fluently.expr.string
import dev.karmakrafts.fluently.parser.FluentlyParserException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TermTest {
    @Test
    fun `Preserve term element order with and without expansion`() {
        for (expand in listOf(true, false)) {
            val file =
                LocalizationFile.parse("-greeting = Hello { \$name }!\nmessage = { -greeting(name: \"Ada\") }", expand)
            assertEquals("Hello Ada!", file.format("message"), "expandTerms=$expand")
            assertEquals(if (expand) 0 else 1, file.terms().count())
        }
    }

    @Test
    fun `Resolve nested terms repeated references and forwarded arguments`() {
        val source =
            "-inner = Hi { \$name }!\n-outer = A { -inner(name: \$person) } B { -inner(name: \"Bob\") } C\nmessage = { -outer(person: \"Ada\") }"
        for (expand in listOf(true, false)) {
            assertEquals(
                "A Hi Ada! B Hi Bob! C",
                LocalizationFile.parse(source, expand).format("message"),
                "expandTerms=$expand"
            )
        }
    }

    @Test
    fun `Expand terms inside selectors functions and continuation blocks`() {
        val source =
            "-word = Word\n-term = { \$key ->\n    [one] { ECHO(\$name) } { -word }\n   *[other] Other\n}\n    { -word }\nmessage = { -term(key: \"one\", name: \"Ada\") }"
        for (expand in listOf(true, false)) {
            val file = LocalizationFile.parse(source, expand)
            assertEquals("Ada Word\nWord", file.format("message") {
                function("ECHO") {
                    parameter("value", ExprType.STRING)
                    action { _, args -> args.getValue("value") }
                }
            }, "expandTerms=$expand")
        }
    }

    @Test
    fun `Resolve term arguments in the caller context`() {
        for (expand in listOf(true, false)) {
            val file =
                LocalizationFile.parse("-term = { NUMBER(\$value) }\nmessage = { -term(value: \$value) }", expand)
            assertEquals("42", file.format("message") {
                variable("value", number(42))
                function("NUMBER") {
                    parameter("value", ExprType.NUMBER)
                    action { _, args -> args.getValue("value") }
                }
            }, "expandTerms=$expand")
        }
    }

    @Test
    fun `Resolve term attributes without leaking arguments`() {
        val source =
            "-brand = Brand\n    .label = Label { \$name }\nmessage = { -brand.label(name: \"Local\") } { \$name }"
        for (expand in listOf(true, false)) {
            val file = LocalizationFile.parse(source, expand)
            assertEquals("Label Local Global", file.format("message") { variable("name", string("Global")) })
        }
    }

    @Test
    fun `Reject positional term arguments`() {
        for (expand in listOf(true, false)) {
            assertFailsWith<FluentlyParserException> {
                LocalizationFile.parse("-term = Value\nmessage = { -term(1) }", expand)
            }
        }
    }

    @Test
    fun `Reject missing terms and attributes at the appropriate stage`() {
        for (reference in listOf("-missing", "-term.missing")) {
            val source = "-term = Value\nmessage = { $reference }"
            assertFailsWith<FluentlyParserException> { LocalizationFile.parse(source) }
            val file = LocalizationFile.parse(source, expandTerms = false)
            assertFailsWith<FluentlyEvaluationException> { file.format("message") }
        }
    }

    @Test
    fun `Detect term cycles during expansion and evaluation`() {
        val source = "-first = { -second }\n-second = { -first }\nmessage = { -first }"
        assertFailsWith<FluentlyParserException> { LocalizationFile.parse(source) }
        val file = LocalizationFile.parse(source, expandTerms = false)
        val context = evaluationContext(file) {}
        assertFailsWith<FluentlyEvaluationException> { file["message"]!!.evaluate(context) }
        assertTrue(context.parentStack.isEmpty())
    }
}