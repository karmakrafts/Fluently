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

import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.expr.ExprType
import dev.karmakrafts.fluently.expr.string
import dev.karmakrafts.fluently.parser.FluentlyParserException
import kotlinx.io.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalizationFileTest {
    @Test
    fun `Look up messages and attributes without exposing terms`() {
        val file =
            LocalizationFile.parse("-brand = Brand\nmessage = Value\n    .label = Label\nempty", expandTerms = false)
        assertEquals(listOf("message", "empty"), file.messages().map { it.name }.toList())
        assertEquals(setOf("message", "empty"), file.messageMap().keys)
        assertEquals(setOf("brand"), file.termMap().keys)
        assertTrue(file.hasMessage("message"))
        assertFalse(file.hasMessage("brand"))
        assertTrue(file.hasAttribute("message", "label"))
        assertFalse(file.hasAttribute("missing", "label"))
        assertNotNull(file["message", "label"])
        assertNull(file["missing"])
        assertEquals("", file.formatOrNull("empty"))
    }

    @Test
    fun `Return null or placeholders only for missing entries`() {
        val file = LocalizationFile.parse("message = Value\n    .label = Label")
        val context = evaluationContext(file) {}
        assertNull(file.formatOrNull("missing"))
        assertNull(file.formatOrNull("missing", context))
        assertNull(file.formatOrNull("message", "missing"))
        assertNull(file.formatOrNull("message", "missing", context))
        assertEquals("<missing>", file.format("missing"))
        assertEquals("<missing>", file.format("missing", context))
        assertEquals("<message.missing>", file.format("message", "missing"))
        assertEquals("<message.missing>", file.format("message", "missing", context))
        run {
            val message by file.formatting()
            val label by file.formatting("message")
            assertEquals("Value", message)
            assertEquals("Label", label)
        }
        run {
            val message by file.formatting(context)
            val label by file.formatting("message", context)
            assertEquals("Value", message)
            assertEquals("Label", label)
        }
    }

    @Test
    fun `Parse UTF-8 sources`() {
        val source = Buffer().apply { write("message = Hello, 世界!".encodeToByteArray()) }
        assertEquals("Hello, 世界!", LocalizationFile.parse(source).format("message"))
    }

    @Test
    fun `Per-call variables override globals without changing later calls`() {
        val file = LocalizationFile.parse("message = { \$name } { \$suffix }\n    .label = { \$name }") {
            variable("name", string("Global"))
            variable("suffix", string("!"))
        }
        val context = evaluationContext(file) { variable("name", string("Local")) }
        assertEquals("Local !", file.format("message", context))
        assertEquals("Local", file.format("message", "label", context))
        assertEquals("Local !", file.format("message") { variable("name", string("Local")) })
        assertEquals("Local", file.format("message", "label") { variable("name", string("Local")) })
        assertEquals("Global !", file.format("message"))
        assertEquals("Global", file.format("message", "label"))
    }

    @Test
    fun `Reject lexer and parser errors instead of recovering silently`() {
        for (source in listOf("@invalid", "message = { }", "message = { \"bad\\q\" }", "message = stray }")) {
            assertFailsWith<FluentlyParserException>(source) { LocalizationFile.parse(source) }
        }
    }

    @Test
    fun `Parse empty file`() {
        val file = LocalizationFile.parse("")
        assertTrue(file.entries.isEmpty())
    }

    @Test
    fun `Parse simple file`() {
        val file = LocalizationFile.parse(
            """
            -my-term = TESTING
            message-number-one = HELLO
            message-number-two = HELLOU
        """.trimIndent()
        )
        assertEquals(2, file.entries.size)
    }

    @Test
    fun `Parse complex file`() {
        val file = LocalizationFile.parse(
            $$"""
            # Some line comments
            -my-term-1 = TESTING
            -my-term-2 = {-my-term-1}::
            -my-term-3 = {$test}
            animal-type = {-my-term-3(test: "fops")}
            ## With different significance
            message-number-one = {-my-term-2} Karma Krafts
            message-number-two = {-my-term-2} TESTING
            message-number-three = It's a { $test ->
                [fox] 🦊
                {"\n\u0020"}fops
                [wolf] 🐺
                {"\n\u0020"}wolp
                *[turtle] 🐢
                {"\n\u0020"}turt
            }! {DEXCL(name: "Pure Kotlin Fluent implementation", 42)}
                .foo = Testing
                .bar = Testing
                .baz = Testing
        """.trimIndent()
        )

        assertEquals(4, file.entries.size)

        assertEquals("""Testing""", file.format("message-number-three", "foo"))
        assertEquals("""fops""", file.format("animal-type") {
            variable("test", string("wolf"))
        })

        assertEquals("""TESTING:: Karma Krafts""", file.format("message-number-one"))
        assertEquals("""TESTING:: TESTING""", file.format("message-number-two"))

        assertEquals(
            """It's a 🐺${"\n\n"} wolp! Pure Kotlin Fluent implementation (42)!!""",
            file.format("message-number-three") {
                variable("test", string("wolf"))
                function("DEXCL") {
                    parameter("name", ExprType.STRING)
                    parameter("index", ExprType.NUMBER)
                    action { ctx, args ->
                        val name = args["name"]!!.evaluate(ctx)
                        val index = args["index"]!!.evaluate(ctx)
                        string("$name ($index)!!")
                    }
                }
            })
    }
}