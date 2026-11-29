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

package dev.karmakrafts.fluently.reactive

import dev.karmakrafts.fluently.LocalizationFile
import dev.karmakrafts.fluently.bundle.LocalizationBundle
import dev.karmakrafts.fluently.eval.FluentlyEvaluationException
import dev.karmakrafts.fluently.expr.string
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LocalizationManagerTest {
    private val bundle = LocalizationBundle.fromJsonString(
        """
            {
              "version": 1,
              "default_locale": "en-US",
              "entries": {
                "en-US": {
                  "display_name": "English (US)",
                  "path": "en_us.ftl"
                },
                "de-DE": {
                  "display_name": "Deutsch (Deutschland)",
                  "path": "de_de.ftl"
                }
              }
            }
        """.trimIndent()
    )

    private fun testSource(source: (String) -> String): suspend (String) -> Source = { locale ->
        Buffer().apply {
            writeString(source(locale))
        }
    }

    private fun TestScope.manager(
        english: String = "message = Hello, { \$name }!\n    .label = English label",
        german: String = "message = Hallo, { \$name }!\n    .label = German label"
    ): LocalizationManager = LocalizationManager(bundle, testSource {
        if (it == "en_us.ftl") english else german
    }, backgroundScope.coroutineContext)

    @Test
    fun `Initialize locale and expose loading state while resources are pending`() = runTest {
        val ready = CompletableDeferred<Unit>()
        val manager = LocalizationManager(bundle, {
            ready.await()
            Buffer().apply { writeString("message = Hello") }
        }, backgroundScope.coroutineContext)
        assertTrue(manager.isLoading.value)
        assertSame(LocalizationFile.empty, manager.currentLocalizations.value)
        runCurrent()
        assertEquals("en-US", manager.locale.value)
        assertEquals(setOf("en-US", "de-DE"), manager.locales.value)
        assertTrue(manager.isLoading.value)
        ready.complete(Unit)
        runCurrent()
        assertFalse(manager.isLoading.value)
        assertSame(manager.defaultLocalizations.value, manager.currentLocalizations.value)
        assertEquals("Hello", manager.format("message").first())
    }

    @Test
    fun `React to variable and locale changes without timing delays`() = runTest {
        val manager = manager()
        runCurrent()
        val name = MutableStateFlow("World")
        val entry = manager.format("message") { variable("name", string(name)) }.stateIn(backgroundScope)
        assertEquals("Hello, World!", entry.value)
        name.value = "Ada"
        runCurrent()
        assertEquals("Hello, Ada!", entry.value)
        manager.locale.value = "de-DE"
        runCurrent()
        assertEquals("Hallo, Ada!", entry.value)
        name.value = "Welt"
        runCurrent()
        assertEquals("Hallo, Welt!", entry.value)
    }

    @Test
    fun `Preserve a locale selected before initialization`() = runTest {
        val manager = manager()
        manager.locale.value = "de-DE"
        runCurrent()
        assertEquals("de-DE", manager.locale.value)
        assertEquals("German label", manager.format("message", "label").first())
    }

    @Test
    fun `Fall back per message and attribute including references in the default file`() = runTest {
        val manager = manager(
            "base = English\nfallback = { base } { \$name }\nmessage = Default\n    .label = { base } label",
            "base = German\nmessage = Translated"
        )
        manager.locale.value = "de-DE"
        runCurrent()
        assertEquals("Translated", manager.format("message").first())
        assertEquals("English Ada", manager.format("fallback") { variable("name", string("Ada")) }.first())
        assertEquals("English label", manager.format("message", "label").first())
    }

    @Test
    fun `Return null or placeholders for missing messages and attributes`() = runTest {
        val manager = manager()
        runCurrent()
        val context = reactiveEvaluationContext(manager.currentLocalizations) {}
        assertNull(manager.formatOrNull("missing").first())
        assertNull(manager.formatOrNull("missing", context).first())
        assertNull(manager.formatOrNull("message", "missing").first())
        assertNull(manager.formatOrNull("message", "missing", context).first())
        assertEquals("<missing>", manager.format("missing").first())
        assertEquals("<missing>", manager.format("missing", context).first())
        assertEquals("<message.missing>", manager.format("message", "missing").first())
        assertEquals("<message.missing>", manager.format("message", "missing", context).first())
    }

    @Test
    fun `Overlay global variables and functions with per-call context`() = runTest {
        val manager =
            LocalizationManager(
                bundle, testSource { "message = { LABEL() } { \$name } { \$suffix }" }, backgroundScope.coroutineContext
            ) {
                variable("name", string("Global"))
                variable("suffix", string("!"))
                function("LABEL") { action { _, _ -> string("Global label") } }
            }
        runCurrent()
        assertEquals("Global label Global !", manager.format("message").first())
        assertEquals("Local label Ada !", manager.format("message") {
            variable("name", string("Ada"))
            function("LABEL") { action { _, _ -> string("Local label") } }
        }.first())
        assertEquals("Global label Global !", manager.format("message").first())
    }

    @Test
    fun `Do not mask evaluation errors as missing entries`() = runTest {
        val manager = manager("message = { UNKNOWN() }")
        runCurrent()
        assertFailsWith<FluentlyEvaluationException> { manager.formatOrNull("message").first() }
    }

    @Test
    fun `Format through delegated accessors with explicit and built contexts`() = runTest {
        val manager = manager("message = Value\n    .label = Label")
        runCurrent()
        val context = reactiveEvaluationContext(manager.currentLocalizations) {}
        run {
            val message by manager.formatting()
            val label by manager.formatting("message")
            assertEquals("Value", message.first())
            assertEquals("Label", label.first())
        }
        run {
            val message by manager.formatting(context)
            val label by manager.formatting("message", context)
            assertEquals("Value", message.first())
            assertEquals("Label", label.first())
        }
    }

    @Test
    fun `Reload default locale resources without changing locale`() = runTest {
        var text = "Before"
        var loads = 0
        val manager = LocalizationManager(bundle, testSource {
            loads++
            "message = $text"
        }, backgroundScope.coroutineContext)
        runCurrent()
        val before = loads
        text = "After"
        manager.reload()
        runCurrent()
        assertTrue(loads > before)
        assertEquals("en-US", manager.locale.value)
        assertEquals("After", manager.format("message").first())
    }

    @Test
    fun `Reload both selected locale and default fallback resources`() = runTest {
        var text = "Before"
        val manager = LocalizationManager(bundle, testSource {
            if (it == "en_us.ftl") "fallback = $text" else "message = $text"
        }, backgroundScope.coroutineContext)
        manager.locale.value = "de-DE"
        runCurrent()
        text = "After"
        manager.reload()
        runCurrent()
        assertEquals("After", manager.format("message").first())
        assertEquals("After", manager.format("fallback").first())
    }

    @Test
    fun `Cancel obsolete locale loads when selection changes`() = runTest {
        val pending = CompletableDeferred<Unit>()
        var cancelled = false
        val manager = LocalizationManager(bundle, { path ->
            if (path == "de_de.ftl") {
                try {
                    pending.await()
                }
                finally {
                    cancelled = true
                }
            }
            Buffer().apply { writeString("message = $path") }
        }, backgroundScope.coroutineContext)
        runCurrent()
        manager.locale.value = "de-DE"
        runCurrent()
        manager.locale.value = "en-US"
        runCurrent()
        assertTrue(cancelled)
        assertEquals("en_us.ftl", manager.format("message").first())
    }

    @Test
    fun `Update loaded resources and available locales when bundle changes`() = runTest {
        val bundles = MutableStateFlow(bundle)
        val manager = LocalizationManager(bundles, testSource { "message = $it" }, backgroundScope.coroutineContext)
        runCurrent()
        bundles.value = LocalizationBundle.fromJsonString(
            """{"default_locale":"en-US","entries":{"en-US":{"display_name":"English","path":"updated.ftl"}}}"""
        )
        runCurrent()
        assertEquals(setOf("en-US"), manager.locales.value)
        assertEquals("updated.ftl", manager.format("message").first())
    }
}