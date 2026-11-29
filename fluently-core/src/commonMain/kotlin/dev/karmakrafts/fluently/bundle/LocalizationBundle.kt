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

import dev.karmakrafts.fluently.LocalizationFile
import dev.karmakrafts.fluently.eval.EvaluationContextSpec
import dev.karmakrafts.fluently.expr.DefaultExprScope
import dev.karmakrafts.fluently.util.json
import kotlinx.io.Sink
import kotlinx.io.Source
import kotlinx.io.readString
import kotlinx.io.writeString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.intellij.lang.annotations.Language

/**
 * A serializable container describing available locales and resources for an application.
 *
 * The bundle format maps locale codes to [BundleEntry] metadata and provides helpers to load the
 * underlying Fluent files with appropriate default variables. Use [fromJsonString] or [readJsonFrom]
 * to deserialize a bundle definition, and [loadLocale] to obtain a parsed [LocalizationFile].
 *
 * @property version Schema version of the bundle; used to validate compatibility.
 * @property defaultLocale The BCP-47 language code of the fallback locale used by this localization bundle.
 * @property entries Mapping from locale code to the corresponding [BundleEntry].
 * @property defaults Default variables for all locales, overriding variables registered by a loader's
 * context initializer and overridden in turn by the selected [BundleEntry.defaults].
 */
@ConsistentCopyVisibility
@Serializable
public data class LocalizationBundle private constructor( // @formatter:off
    public val version: Int = VERSION,
    @SerialName("default_locale") val defaultLocale: String,
    public val entries: Map<String, BundleEntry> = emptyMap(),
    public val defaults: Map<String, DefaultValue> = emptyMap()
) { // @formatter:on
    public companion object {
        /** Current supported [LocalizationBundle] schema version. */
        public const val VERSION: Int = 1

        /**
         * Parses a JSON [source] string into a [LocalizationBundle] and validates its schema version.
         * Unknown JSON keys are ignored, comments and trailing commas are accepted, and an
         * omitted version defaults to [VERSION].
         *
         * @throws FluentlyBundleException if the bundle version does not match [VERSION].
         * @throws kotlinx.serialization.SerializationException if [source] is not a valid bundle definition.
         */
        @Throws(FluentlyBundleException::class)
        public fun fromJsonString(@Language("json") source: String): LocalizationBundle =
            json.decodeFromString<LocalizationBundle>(source).apply {
                if (version != VERSION) {
                    throw FluentlyBundleException("Mismatched localization bundle version")
                }
            }

        /**
         * Reads all remaining UTF-8 JSON from [source] and delegates to [fromJsonString].
         * The caller retains responsibility for closing [source].
         *
         * @throws FluentlyBundleException if the bundle version does not match [VERSION].
         * @throws kotlinx.serialization.SerializationException if the JSON is not a valid bundle definition.
         */
        public fun readJsonFrom(source: Source): LocalizationBundle = fromJsonString(source.readString())
    }

    /** The set of locale codes available in this bundle. */
    inline val locales: Set<String> get() = entries.keys

    /**
     * Returns a human‑readable display name for the given [locale] code.
     *
     * If the bundle contains an entry for [locale] with a custom [BundleEntry.displayName],
     * that value is returned; otherwise the original [locale] code is returned as a
     * sensible fallback. This is useful when presenting a list of languages in UI where
     * some locales may not provide a localized name.
     *
     * @param locale BCP‑47 locale code to look up.
     * @return The display name from the bundle entry, or [locale] if not defined.
     */
    public fun getLocaleName(locale: String): String = entries[locale]?.displayName ?: locale

    /**
     * Resolves [locale] by exact entry key, then by exact alias in entry iteration order.
     *
     * Matching is case-sensitive and does not normalize locale codes or infer language subtags.
     * This method does not fall back to [defaultLocale].
     *
     * @param locale The requested locale.
     * @return The locale closest to the requested one based on this
     *  bundle's entries or null if no matching locale could be found.
     */
    public fun findClosestLocale(locale: String): String? {
        if (entries[locale] != null) return locale // Fast path, we don't need to look at aliases
        for ([closestLocale, entry] in entries) {
            if (locale !in entry.aliases) continue
            return closestLocale
        }
        return null
    }

    /**
     * Returns the entry resolved by [findClosestLocale], without default-locale fallback.
     *
     * @param locale The locale for which to retrieve the closest bundle entry.
     * @return The closest matching bundle entry for the given locale or null
     *  if no matching entry could be found.
     */
    public fun findClosestEntry(locale: String): BundleEntry? {
        val closestLocale = findClosestLocale(locale) ?: return null
        return entries[closestLocale]
    }

    /**
     * Resolves [locale] by exact key or alias, falling back to [defaultLocale] by the same rules.
     *
     * @throws FluentlyBundleException if neither the requested nor the default locale can be resolved.
     */
    @Throws(FluentlyBundleException::class)
    public fun getClosestEntryOrDefault(locale: String): BundleEntry =
        findClosestEntry(locale) ?: findClosestEntry(defaultLocale)
        ?: throw FluentlyBundleException("Could not load language $locale")

    /**
     * Loads and parses the Fluent resource for [locale] into a [LocalizationFile].
     *
     * The [resourceProvider] is responsible for returning a [Source] for the file path declared by the
     * entry resolved by [getClosestEntryOrDefault]. The returned source is closed after parsing,
     * including when parsing fails. No parsed-file cache is maintained.
     *
     * [globalContextInit] registers functions and variables first, followed by bundle-wide [defaults],
     * then the entry's defaults. Later registrations override variables with the same name.
     * Variables passed to a later formatting call can override these defaults.
     *
     * @param locale The locale code to load.
     * @param globalContextInit Optional initializer for the evaluation context builder.
     * @param resourceProvider Function that returns a [Source] for a given file path.
     * @return The parsed localization file ready for message formatting.
     * @throws FluentlyBundleException if neither [locale] nor [defaultLocale] can be resolved.
     * @throws dev.karmakrafts.fluently.parser.FluentlyParserException if the resource contains invalid Fluent.
     */
    public inline fun loadLocale( // @formatter:off
        locale: String,
        resourceProvider: (String) -> Source,
        crossinline globalContextInit: EvaluationContextSpec = {}
    ): LocalizationFile { // @formatter:on
        (val path, val defaults) = getClosestEntryOrDefault(locale)
        return resourceProvider(path).use { source ->
            LocalizationFile.parse(source) {
                globalContextInit()
                variables(this@LocalizationBundle.defaults.mapValues { [_, default] -> context(DefaultExprScope) { default.asExpr() } })
                variables(defaults.mapValues { [_, default] -> context(DefaultExprScope) { default.asExpr() } })
            }
        }
    }

    /**
     * Loads a locale as in [loadLocale], allowing [resourceProvider] to suspend while opening the resource.
     * The source is closed after parsing, even on failure. Lookup falls back to [defaultLocale];
     * variables are registered in initializer, bundle-default, then entry-default order.
     *
     * @param locale The locale code or alias to resolve.
     * @param resourceProvider Opens a source for the selected entry's resource path.
     * @param globalContextInit Registers global functions and variables before defaults are applied.
     * @return The parsed localization file.
     * @throws FluentlyBundleException if neither the requested nor the default locale can be resolved.
     * @throws dev.karmakrafts.fluently.parser.FluentlyParserException if the resource contains invalid Fluent.
     */
    public suspend inline fun loadLocaleSuspend(
        locale: String,
        resourceProvider: suspend (String) -> Source,
        crossinline globalContextInit: EvaluationContextSpec = {}
    ): LocalizationFile {
        (val path, val defaults) = getClosestEntryOrDefault(locale)
        return resourceProvider(path).use { source ->
            LocalizationFile.parse(source) {
                globalContextInit()
                variables(this@LocalizationBundle.defaults.mapValues { [_, default] -> default.asExpr() })
                variables(defaults.mapValues { [_, default] -> default.asExpr() })
            }
        }
    }

    /**
     * Loads and parses the Fluent resource for the bundle's [defaultLocale].
     *
     * This is a convenience wrapper around [loadLocale] that delegates to it with
     * [defaultLocale]. Any variables or functions provided by [globalContextInit]
     * are added to the evaluation context before bundle-wide and entry-specific defaults are applied.
     * The resource source is closed after parsing, including on failure.
     *
     * @param globalContextInit Optional initializer for the evaluation context builder.
     * It can be used to register global variables and functions available to all messages.
     * @param resourceProvider Function that returns a [Source] for a given file path.
     * Typically, this opens the .ftl file declared by the matching [BundleEntry].
     * @return The parsed localization file for [defaultLocale].
     * @throws FluentlyBundleException if [defaultLocale] cannot be resolved by key or alias.
     * @throws dev.karmakrafts.fluently.parser.FluentlyParserException if the resource contains invalid Fluent.
     */
    public inline fun loadDefaultLocale( // @formatter:off
        resourceProvider: (String) -> Source,
        crossinline globalContextInit: EvaluationContextSpec = {}
    ): LocalizationFile { // @formatter:on
        return loadLocale(defaultLocale, resourceProvider, globalContextInit)
    }

    /**
     * Loads [defaultLocale] through [loadLocaleSuspend] using a suspending [resourceProvider].
     * The source is closed after parsing; bundle-wide and entry-specific defaults override
     * variables registered by [globalContextInit], in that order.
     *
     * @param resourceProvider Opens a source for the default entry's resource path.
     * @param globalContextInit Registers global functions and variables before defaults are applied.
     * @return The parsed default localization file.
     * @throws FluentlyBundleException if [defaultLocale] cannot be resolved by key or alias.
     * @throws dev.karmakrafts.fluently.parser.FluentlyParserException if the resource contains invalid Fluent.
     */
    public suspend inline fun loadDefaultLocaleSuspend( // @formatter:off
        resourceProvider: suspend (String) -> Source,
        crossinline globalContextInit: EvaluationContextSpec = {}
    ): LocalizationFile { // @formatter:on
        return loadLocaleSuspend(defaultLocale, resourceProvider, globalContextInit)
    }

    /** Serializes this bundle to pretty-printed JSON, omitting properties equal to their defaults. */
    public fun toJsonString(): String = json.encodeToString(this)

    /** Writes [toJsonString] to [sink] as UTF-8 without flushing or closing the sink. */
    public fun writeJsonTo(sink: Sink): Unit = sink.writeString(toJsonString())
}