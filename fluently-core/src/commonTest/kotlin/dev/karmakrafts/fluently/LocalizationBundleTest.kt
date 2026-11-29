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

import dev.karmakrafts.fluently.bundle.DefaultValue
import dev.karmakrafts.fluently.bundle.FluentlyBundleException
import dev.karmakrafts.fluently.bundle.LocalizationBundle
import dev.karmakrafts.fluently.expr.string
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.buffered
import kotlinx.io.writeString
import kotlinx.serialization.SerializationException
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class LocalizationBundleTest {
    private val bundleJson = """
        {
            "default_locale": "en-US",
            "defaults": {
                "shared": {"type": "string", "value": "bundle"},
                "bundleOnly": {"type": "string", "value": "global"},
                "count": {"type": "long", "value": 42},
                "ratio": {"type": "double", "value": 1.5},
                "enabled": {"type": "bool", "value": true},
                "disabled": {"type": "bool", "value": false}
            },
            "entries": {
                "en-US": {
                    "display_name": "English (US)",
                    "path": "locales/en-US.ftl",
                    "aliases": ["en", "shared-alias", "de"],
                    "defaults": {"shared": {"type": "string", "value": "entry"}}
                },
                "de": {
                    "display_name": "Deutsch",
                    "path": "locales/de.ftl",
                    "aliases": ["de-DE", "shared-alias"]
                }
            }
        }
    """.trimIndent()

    private fun bundle(): LocalizationBundle = LocalizationBundle.fromJsonString(bundleJson)

    private fun source(text: String): Buffer = Buffer().apply { writeString(text) }

    private class TrackingSource(text: String) : RawSource {
        private val buffer = Buffer().apply { writeString(text) }
        var closed = false
            private set

        override fun readAtMostTo(sink: Buffer, byteCount: Long): Long = buffer.readAtMostTo(sink, byteCount)

        override fun close() {
            closed = true
            buffer.close()
        }
    }

    private fun <T> runSuspend(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(object : Continuation<T> {
            override val context = EmptyCoroutineContext

            override fun resumeWith(result: Result<T>) {
                outcome = result
            }
        })
        return checkNotNull(outcome).getOrThrow()
    }

    @Test
    fun `Read minimal bundle with default schema and empty collections`() {
        val bundle = LocalizationBundle.fromJsonString("""{"default_locale":"en"}""")
        assertEquals(LocalizationBundle.VERSION, bundle.version)
        assertEquals("en", bundle.defaultLocale)
        assertTrue(bundle.entries.isEmpty())
        assertTrue(bundle.defaults.isEmpty())
        assertTrue(bundle.locales.isEmpty())
        assertNull(bundle.findClosestLocale("en"))
        assertNull(bundle.findClosestEntry("en"))
        assertEquals("en", bundle.getLocaleName("en"))
    }

    @Test
    fun `Read entry metadata and all default value types`() {
        val bundle = bundle()
        assertEquals(setOf("en-US", "de"), bundle.locales)
        assertEquals("English (US)", bundle.getLocaleName("en-US"))
        assertEquals("en", bundle.getLocaleName("en"))
        assertEquals("unknown", bundle.getLocaleName("unknown"))
        assertEquals(DefaultValue.StringValue("global"), bundle.defaults["bundleOnly"])
        assertEquals(DefaultValue.LongValue(42), bundle.defaults["count"])
        assertEquals(DefaultValue.DoubleValue(1.5), bundle.defaults["ratio"])
        assertEquals(DefaultValue.BoolValue(true), bundle.defaults["enabled"])
        assertEquals(DefaultValue.BoolValue(false), bundle.defaults["disabled"])
        val german = bundle.entries.getValue("de")
        assertEquals("locales/de.ftl", german.path)
        assertTrue(german.defaults.isEmpty())
        assertEquals(listOf("de-DE", "shared-alias"), german.aliases)
    }

    @Test
    fun `Exact locale wins over earlier alias and aliases resolve in entry order`() {
        val bundle = bundle()
        assertEquals("de", bundle.findClosestLocale("de"))
        assertSame(bundle.entries["de"], bundle.findClosestEntry("de"))
        assertEquals("en-US", bundle.findClosestLocale("en"))
        assertEquals("de", bundle.findClosestLocale("de-DE"))
        assertEquals("en-US", bundle.findClosestLocale("shared-alias"))
        assertSame(bundle.entries["en-US"], bundle.findClosestEntry("en"))
        assertNull(bundle.findClosestLocale("fr"))
        assertNull(bundle.findClosestEntry("fr"))
    }

    @Test
    fun `Closest entry uses exact alias and default fallback`() {
        val bundle = bundle()
        assertSame(bundle.entries["de"], bundle.getClosestEntryOrDefault("de"))
        assertSame(bundle.entries["de"], bundle.getClosestEntryOrDefault("de-DE"))
        assertSame(bundle.entries["en-US"], bundle.getClosestEntryOrDefault("fr"))
    }

    @Test
    fun `Default locale may itself be an alias`() {
        val bundle = LocalizationBundle.fromJsonString(
            bundleJson.replace(
                "\"default_locale\": \"en-US\"",
                "\"default_locale\": \"en\""
            )
        )
        assertSame(bundle.entries["en-US"], bundle.getClosestEntryOrDefault("fr"))
        val paths = mutableListOf<String>()
        assertEquals("Hello", bundle.loadDefaultLocale({ path ->
            paths += path
            source("message = Hello")
        }).format("message"))
        assertEquals(listOf("locales/en-US.ftl"), paths)
    }

    @Test
    fun `Missing fallback throws bundle exception without requesting a resource`() {
        val bundle = LocalizationBundle.fromJsonString("""{"default_locale":"missing"}""")
        val exception = assertFailsWith<FluentlyBundleException> {
            bundle.getClosestEntryOrDefault("fr")
        }
        assertTrue(exception.message.orEmpty().contains("fr"))
        var requested = false
        assertFailsWith<FluentlyBundleException> {
            bundle.loadLocale("fr", {
                requested = true
                source("")
            })
        }
        assertFailsWith<FluentlyBundleException> {
            runSuspend {
                bundle.loadDefaultLocaleSuspend({
                    requested = true
                    source("")
                })
            }
        }
        assertFalse(requested)
    }

    @Test
    fun `Valid requested entry does not require a valid default locale`() {
        val bundle = LocalizationBundle.fromJsonString(
            bundleJson.replace(
                "\"default_locale\": \"en-US\"",
                "\"default_locale\": \"missing\""
            )
        )
        assertSame(bundle.entries["de"], bundle.getClosestEntryOrDefault("de-DE"))
    }

    @Test
    fun `Reject unsupported schema versions`() {
        for (version in listOf(-1, 0, LocalizationBundle.VERSION + 1)) {
            assertFailsWith<FluentlyBundleException> {
                LocalizationBundle.fromJsonString("""{"version":$version,"default_locale":"en"}""")
            }
        }
    }

    @Test
    fun `Reject malformed incomplete and unknown default type JSON`() {
        for (json in listOf(
            "{",
            "{}",
            """{"default_locale":"en","entries":{"en":{"path":"en.ftl"}}}""",
            """{"default_locale":"en","defaults":{"x":{"type":"unknown","value":1}}}"""
        )) {
            assertFailsWith<SerializationException> { LocalizationBundle.fromJsonString(json) }
        }
    }

    @Test
    fun `JSON string and source sink round trips preserve metadata and defaults`() {
        val bundle = bundle()
        assertEquals(bundle, LocalizationBundle.fromJsonString(bundle.toJsonString()))
        val buffer = Buffer()
        bundle.writeJsonTo(buffer)
        assertEquals(bundle, LocalizationBundle.readJsonFrom(buffer))
    }

    @Test
    fun `Load alias and fallback using resolved resource paths`() {
        val bundle = bundle()
        val paths = mutableListOf<String>()
        for (locale in listOf("de-DE", "fr", "en-US")) {
            val file = bundle.loadLocale(locale, { path ->
                paths += path
                source(if (path == "locales/de.ftl") "message = Hallo" else "message = Hello")
            })
            assertEquals(if (locale == "de-DE") "Hallo" else "Hello", file.format("message"))
        }
        assertEquals(listOf("locales/de.ftl", "locales/en-US.ftl", "locales/en-US.ftl"), paths)
    }

    @Test
    fun `Entry defaults override bundle defaults which override initializer variables`() {
        val file = bundle().loadDefaultLocale({
            source(
                $$"""
                message = {$shared}|{$bundleOnly}|{$initializerOnly}|{$count}|{$ratio}|{$enabled}|{$disabled}
            """.trimIndent()
            )
        }) {
            variable("shared", string("initializer"))
            variable("bundleOnly", string("initializer"))
            variable("initializerOnly", string("custom"))
        }
        assertEquals("entry|global|custom|42|1.5|true|false", file.format("message"))
        assertEquals("runtime|global|custom|42|1.5|true|false", file.format("message") {
            variable("shared", string("runtime"))
        })
    }

    @Test
    fun `Entry defaults do not leak between loaded locales`() {
        val bundle = bundle()
        val english = bundle.loadLocale("en", { source($$"message = {$shared}") })
        val german = bundle.loadLocale("de", { source($$"message = {$shared}") })
        assertEquals("entry", english.format("message"))
        assertEquals("bundle", german.format("message"))
        assertEquals("entry", english.format("message"))
    }

    @Test
    fun `Load closes resource on success and initialization failure`() {
        val bundle = bundle()
        val success = TrackingSource("message = Hello")
        assertEquals("Hello", bundle.loadDefaultLocale({ success.buffered() }).format("message"))
        assertTrue(success.closed)
        val failure = TrackingSource("message = Hello")
        val expected = IllegalStateException("initializer failed")
        val actual = assertFailsWith<IllegalStateException> {
            bundle.loadDefaultLocale({ failure.buffered() }) { throw expected }
        }
        assertSame(expected, actual)
        assertTrue(failure.closed)
    }

    @Test
    fun `Resource provider failures propagate unchanged`() {
        val expected = IllegalStateException("resource unavailable")
        assertSame(expected, assertFailsWith<IllegalStateException> {
            bundle().loadDefaultLocale({ throw expected })
        })
        assertSame(expected, assertFailsWith<IllegalStateException> {
            runSuspend { bundle().loadDefaultLocaleSuspend({ throw expected }) }
        })
    }

    @Test
    fun `Suspend loader waits for resource and applies the same default precedence`() {
        val bundle = bundle()
        var pending: Continuation<kotlinx.io.Source>? = null
        var outcome: Result<LocalizationFile>? = null
        val paths = mutableListOf<String>()
        val operation: suspend () -> LocalizationFile = {
            bundle.loadLocaleSuspend("en", { path ->
                paths += path
                suspendCoroutine { pending = it }
            }) {
                variable("shared", string("initializer"))
                variable("bundleOnly", string("initializer"))
                variable("initializerOnly", string("custom"))
            }
        }
        operation.startCoroutine(object : Continuation<LocalizationFile> {
            override val context = EmptyCoroutineContext

            override fun resumeWith(result: Result<LocalizationFile>) {
                outcome = result
            }
        })
        assertEquals(listOf("locales/en-US.ftl"), paths)
        assertNull(outcome)
        val resource =
            TrackingSource($$"message = {$shared}|{$bundleOnly}|{$initializerOnly}|{$count}|{$ratio}|{$enabled}|{$disabled}")
        assertNotNull(pending).resume(resource.buffered())
        val file = assertNotNull(outcome).getOrThrow()
        assertEquals("entry|global|custom|42|1.5|true|false", file.format("message"))
        assertTrue(resource.closed)
    }

    @Test
    fun `Suspend default loader uses fallback defaults and closes on initialization failure`() {
        val bundle = bundle()
        val paths = mutableListOf<String>()
        val file = runSuspend {
            bundle.loadDefaultLocaleSuspend({ path ->
                paths += path
                source($$"message = {$shared}")
            })
        }
        assertEquals(listOf("locales/en-US.ftl"), paths)
        assertEquals("entry", file.format("message"))
        assertEquals("entry", runSuspend {
            bundle.loadLocaleSuspend("unknown", { source($$"message = {$shared}") })
        }.format("message"))
        val resource = TrackingSource("message = Hello")
        val expected = IllegalStateException("initializer failed")
        assertSame(expected, assertFailsWith<IllegalStateException> {
            runSuspend {
                bundle.loadDefaultLocaleSuspend({ resource.buffered() }) { throw expected }
            }
        })
        assertTrue(resource.closed)
    }
}