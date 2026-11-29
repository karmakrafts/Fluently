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
import dev.karmakrafts.fluently.eval.EvaluationContextBuilder
import dev.karmakrafts.fluently.eval.EvaluationContextSpec
import dev.karmakrafts.fluently.util.Accessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.io.Source
import kotlin.coroutines.CoroutineContext

/**
 * Manages reactive localization loading and formatting.
 *
 * Loads default and selected locale files eagerly and exposes cold formatting flows that
 * combine the latest files with a reactive evaluation context. Missing messages or attributes
 * fall back to the default file; evaluation errors are not treated as missing values.
 *
 * Each internal pipeline collects [bundle] separately, so a cold bundle flow may run several
 * times. Prefer a shared or state flow when bundle production has side effects. Loading uses
 * latest-value semantics: newer inputs cancel obsolete loads. Loading failures propagate to
 * the internal scope rather than being emitted as values by the public state flows.
 *
 * The internal [CoroutineScope] uses [coroutineContext]. Supply a lifecycle-owned job to cancel
 * its work when no longer needed; the manager has no close operation. Formatting flows are
 * collected in their caller's context and emit only after all reactive variables have values.
 *
 * @property bundle Bundle updates, or [flowOf] for a static bundle.
 * @property resourceProvider Opens a source for an entry's resource path. The bundle loader closes
 * each returned source after parsing, including on failure.
 * @property coroutineContext Context for eager loading and state sharing, not formatting collectors.
 * @property globalContextInit File-wide function and variable initializer, retained by each loaded
 * file. It runs when the file's default evaluation context is created; bundle-wide and locale
 * defaults override its variables. Explicit formatting contexts can override those defaults.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public class LocalizationManager( // @formatter:off
    public val bundle: Flow<LocalizationBundle>,
    public val resourceProvider: suspend (String) -> Source,
    public val coroutineContext: CoroutineContext,
    public val globalContextInit: EvaluationContextSpec = {}
) { // @formatter:on
    public companion object;

    /**
     * Creates a manager with a static [bundle].
     * Retained for ABI compatibility with 1.3.X and earlier.
     *
     * @param bundle Bundle to load throughout this manager's lifetime.
     * @param resourceProvider Opens locale resources, which the bundle loader closes after parsing.
     * @param coroutineContext Context for the manager's internal scope and eager state flows.
     * @param globalContextInit File-wide initializer applied before bundle and locale defaults.
     */
    public constructor(
        bundle: LocalizationBundle,
        resourceProvider: suspend (String) -> Source,
        coroutineContext: CoroutineContext,
        globalContextInit: EvaluationContextBuilder.() -> Unit = {}
    ) : this(flowOf(bundle), resourceProvider, coroutineContext, globalContextInit)

    @PublishedApi
    internal val coroutineScope: CoroutineScope = CoroutineScope(coroutineContext)

    private val reloadVersion: MutableStateFlow<Long> = MutableStateFlow(0L)

    /**
     * Primary locale codes in the latest [bundle], excluding aliases.
     * Eagerly shared with an initial empty set; equal sets are conflated.
     */
    public val locales: StateFlow<Set<String>> = bundle.mapLatest { bundle ->
        bundle.locales
    }.stateIn(coroutineScope, SharingStarted.Eagerly, emptySet())

    /**
     * Localizations loaded for the bundle's default locale.
     * Eagerly shared, initially [LocalizationFile.empty], and reloaded on bundle updates or [reload].
     * Retains the previous file while loading. Formatting uses this file for missing-value fallback.
     */
    public val defaultLocalizations: StateFlow<LocalizationFile> = combine(bundle, reloadVersion) { bundle, _ ->
        bundle
    }.mapLatest { bundle ->
        bundle.loadDefaultLocaleSuspend(resourceProvider, globalContextInit)
    }.stateIn(coroutineScope, SharingStarted.Eagerly, LocalizationFile.empty)

    /**
     * Requested locale code or alias, initially `null`.
     * On each distinct bundle default-locale emission, a `null` value is initialized to that default.
     * A non-null selection is retained across bundle changes. Setting `null` does not itself reset
     * the selection to the default or clear the currently loaded file.
     */
    public val locale: MutableStateFlow<String?> = MutableStateFlow<String?>(null).apply {
        coroutineScope.launch { // @formatter:off
            bundle.mapLatest { bundle -> bundle.defaultLocale }
                .distinctUntilChanged()
                .collect { locale ->
                    if(value != null) return@collect
                    value = locale
                }
        } // @formatter:on
    }

    /**
     * Eagerly shared localizations for [locale], initially [LocalizationFile.empty].
     * Uses [defaultLocalizations] directly when the requested code equals the bundle default;
     * otherwise resolves the code or alias through the bundle, falling back to its default locale.
     * Reloads on bundle, non-null locale, default-file, or [reload] updates and retains the previous
     * file while loading. Obsolete loads are cancelled when newer inputs arrive.
     */
    public val currentLocalizations: StateFlow<LocalizationFile> =
        combine(bundle, locale.filterNotNull(), defaultLocalizations, reloadVersion) { bundle, locale, default, _ ->
            Triple(bundle, locale, default)
        }.mapLatest { (bundle, locale, defaultLocalizations) ->
            if (locale == bundle.defaultLocale) return@mapLatest defaultLocalizations
            bundle.loadLocaleSuspend(locale, resourceProvider, globalContextInit)
        }.stateIn(coroutineScope, SharingStarted.Eagerly, LocalizationFile.empty)

    /**
     * Whether [currentLocalizations] is the shared [LocalizationFile.empty] sentinel; initially true.
     * This is not an in-flight-load indicator: reloads retain the previous file and do not reset it.
     */
    public val isLoading: StateFlow<Boolean> = currentLocalizations.mapLatest { file ->
        file === LocalizationFile.empty
    }.stateIn(coroutineScope, SharingStarted.Eagerly, true)

    /**
     * Formats a message by name with the supplied reactive [context].
     *
     * @param name Message identifier.
     * @param context Reactive evaluation inputs. Its functions and variables override file-wide
     * defaults; references resolve in the file being formatted, not in the context's file.
     * @return A cold flow of current-file values, falling back to the default file, or `null` if
     * neither contains a message value. Recomputes on file or context updates without suppressing
     * duplicate results. Evaluation failures propagate to the collector.
     */
    public fun formatOrNull( // @formatter:off
        name: String,
        context: ReactiveEvaluationContext
    ): Flow<String?> {
        val contextFlow = context.asContextFlow()
        return combine(currentLocalizations, defaultLocalizations, contextFlow) { current, default, context ->
            current.formatOrNull(name, context) ?: default.formatOrNull(name, context)
        }
    }

    /**
     * Formats a message using a context backed by [currentLocalizations].
     *
     * @param name Message identifier.
     * @param contextInit Configures a new builder once, immediately when this method is called.
     * @return A cold flow with the fallback, missing-value, and error semantics of [formatOrNull].
     */
    public inline fun formatOrNull( // @formatter:off
        name: String,
        crossinline contextInit: ReactiveEvaluationContextSpec = {}
    ): Flow<String?> {
        return formatOrNull(name, reactiveEvaluationContext(currentLocalizations, contextInit))
    }

    /**
     * Formats a message attribute by [name] and [attribName] with the supplied reactive [context].
     *
     * @param name Message identifier.
     * @param attribName Attribute identifier.
     * @param context Reactive evaluation inputs. Its functions and variables override file-wide
     * defaults; references resolve in the file being formatted, not in the context's file.
     * @return A cold flow of current-file attribute values, falling back to the default file, or
     * `null` if neither contains the attribute. Recomputes on file or context updates without
     * suppressing duplicate results. Evaluation failures propagate to the collector.
     */
    public fun formatOrNull( // @formatter:off
        name: String,
        attribName: String,
        context: ReactiveEvaluationContext
    ): Flow<String?> {
        val contextFlow = context.asContextFlow()
        return combine(currentLocalizations, defaultLocalizations, contextFlow) { current, default, context ->
            current.formatOrNull(name, attribName, context) ?: default.formatOrNull(name, attribName, context)
        }
    }

    /**
     * Formats a message attribute using a context backed by [currentLocalizations].
     *
     * @param name Message identifier.
     * @param attribName Attribute identifier.
     * @param contextInit Configures a new builder once, immediately when this method is called.
     * @return A cold flow with the fallback, missing-value, and error semantics of [formatOrNull].
     */
    public inline fun formatOrNull( // @formatter:off
        name: String,
        attribName: String,
        crossinline contextInit: ReactiveEvaluationContextSpec = {}
    ): Flow<String?> {
        return formatOrNull(name, attribName, reactiveEvaluationContext(currentLocalizations, contextInit))
    }

    /**
     * Formats a message as in [formatOrNull], emitting `<name>` instead of `null` when missing.
     * @param name Message identifier.
     * @param context Reactive evaluation inputs.
     * @return A cold flow of formatted values or missing-message placeholders.
     */
    public fun format(name: String, context: ReactiveEvaluationContext): Flow<String> = formatOrNull(name, context)
        .mapLatest { text -> text ?: "<$name>" }

    /**
     * Formats a message using [currentLocalizations] for the reactive context's file.
     * @param name Message identifier.
     * @param contextInit Configures a new builder once, immediately when this method is called.
     * @return A cold flow with default-file fallback and `<name>` for missing messages.
     * Evaluation failures propagate to the collector.
     */
    public fun format(name: String, contextInit: ReactiveEvaluationContextSpec = {}): Flow<String> =
        formatOrNull(name, contextInit).mapLatest { text -> text ?: "<$name>" }

    /**
     * Formats an attribute as in [formatOrNull], emitting `<name.attribName>` when missing.
     * @param name Message identifier.
     * @param attribName Attribute identifier.
     * @param context Reactive evaluation inputs.
     * @return A cold flow of formatted values or missing-attribute placeholders.
     */
    public fun format(name: String, attribName: String, context: ReactiveEvaluationContext): Flow<String> = formatOrNull(name, attribName, context)
        .mapLatest { text -> text ?: "<$name.$attribName>" }

    /**
     * Formats an attribute using [currentLocalizations] for the reactive context's file.
     * @param name Message identifier.
     * @param attribName Attribute identifier.
     * @param contextInit Configures a new builder once, immediately when this method is called.
     * @return A cold flow with default-file fallback and `<name.attribName>` for missing attributes.
     * Evaluation failures propagate to the collector.
     */
    public fun format(name: String, attribName: String, contextInit: ReactiveEvaluationContextSpec = {}): Flow<String> =
        formatOrNull(name, attribName, contextInit).mapLatest { text -> text ?: "<$name.$attribName>" }

    /**
     * Returns an accessor that formats message values by name.
     *
     * @param context Reactive evaluation inputs reused by every access.
     * @return An accessor mapping each message identifier to a new [format] flow, without collecting it.
     */
    public fun formatting(context: ReactiveEvaluationContext): Accessor<Flow<String>> = Accessor { format(it, context) }

    /**
     * Returns an accessor that formats message values by name.
     *
     * @param contextInit Configures a new reactive context on each accessor lookup.
     * @return An accessor mapping each message identifier to a new [format] flow, without collecting it.
     */
    public fun formatting(contextInit: ReactiveEvaluationContextSpec = {}): Accessor<Flow<String>> = Accessor { format(it, contextInit) }

    /**
     * Returns an accessor for attributes of the given [entryName].
     *
     * @param entryName Message whose attributes are accessed.
     * @param context Reactive evaluation inputs reused by every access.
     * @return An accessor mapping each attribute identifier to a new [format] flow, without collecting it.
     */
    public fun formatting(entryName: String, context: ReactiveEvaluationContext): Accessor<Flow<String>> = Accessor { attribName ->
        format(entryName, attribName, context)
    }

    /**
     * Returns an accessor for attributes of the given [entryName].
     *
     * @param entryName Message whose attributes are accessed.
     * @param contextInit Configures a new reactive context on each accessor lookup.
     * @return An accessor mapping each attribute identifier to a new [format] flow, without collecting it.
     */
    public fun formatting(entryName: String, contextInit: ReactiveEvaluationContextSpec = {}): Accessor<Flow<String>> =
        Accessor { attribName ->
            format(entryName, attribName, contextInit)
        }

    /**
     * Requests asynchronous reloads of the default and currently selected locale resources.
     * Returns without waiting for loading; rapid requests may be conflated. Existing files remain
     * available until replaced, and [isLoading] is not reset. No resources load before a bundle is emitted.
     */
    public fun reload(): Unit = reloadVersion.update { it + 1 }
}