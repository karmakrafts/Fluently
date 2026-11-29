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

import dev.karmakrafts.fluently.element.Attribute
import dev.karmakrafts.fluently.element.ElementReducer
import dev.karmakrafts.fluently.entry.LocalizationEntry
import dev.karmakrafts.fluently.entry.Message
import dev.karmakrafts.fluently.entry.Term
import dev.karmakrafts.fluently.eval.EvaluationContext
import dev.karmakrafts.fluently.eval.EvaluationContextBuilder
import dev.karmakrafts.fluently.eval.EvaluationContextSpec
import dev.karmakrafts.fluently.eval.evaluationContext
import dev.karmakrafts.fluently.frontend.FluentLexer
import dev.karmakrafts.fluently.frontend.FluentParser
import dev.karmakrafts.fluently.parser.FluentlyParserException
import dev.karmakrafts.fluently.parser.ParserContext
import dev.karmakrafts.fluently.parser.TermParser
import dev.karmakrafts.fluently.util.Accessor
import dev.karmakrafts.fluently.util.FluentlyErrorListener
import kotlinx.io.Source
import kotlinx.io.readString
import org.antlr.v4.kotlinruntime.CharStreams
import org.antlr.v4.kotlinruntime.CommonTokenStream
import org.antlr.v4.kotlinruntime.Token
import org.intellij.lang.annotations.Language

/**
 * Parsed Fluent messages, optional runtime terms, and their source tokens.
 *
 * Create a file with [parse]. Lookups and formatting read the current [entries], so changes to
 * that mutable list affect subsequent calls. Formatting returns placeholders for missing messages
 * or attributes; [formatOrNull] returns `null` instead. Neither suppresses evaluation failures.
 *
 * @property tokens The original lexer tokens used to resolve element token ranges to source positions.
 * @property entries Mutable entry list. Parsing retains terms only when term expansion is disabled.
 * @property globalContextInit Initializer for file-wide functions and variables. It runs once for
 * the cached default context and again when an existing message or attribute is formatted using
 * a context initializer.
 */
@ConsistentCopyVisibility
public data class LocalizationFile private constructor( // @formatter:off
    public val tokens: List<Token> = emptyList(),
    public val entries: MutableList<LocalizationEntry> = ArrayList(),
    public val globalContextInit: EvaluationContextSpec = {}
) { // @formatter:on
    public companion object {
        /**
         * A shared localization file initially containing no entries or tokens.
         *
         * Useful as a neutral default when no resources are available. Formatting calls
         * against this instance will return placeholders as the requested messages/attributes
         * do not exist. Its [entries] list is mutable; treat this shared instance as read-only.
         */
        public val empty: LocalizationFile = LocalizationFile()

        /**
         * Parses Fluent [source] text into a [LocalizationFile].
         *
         * This builds an ANTLR lexer and parser, collects terms for attribute resolution, and
         * constructs the message entries. By default, term references are recursively expanded into
         * expressions and term entries are omitted. Disabling expansion retains term entries and
         * resolves their references during evaluation instead.
         *
         * The optional [globalContextInit] is stored for later formatting calls and also invoked
         * while creating this file's cached default context.
         *
         * @param source The Fluent source text to parse.
         * @param expandTerms Whether to inline term references during parsing rather than resolve them at runtime.
         * @param globalContextInit A closure to seed every [EvaluationContext] created
         *  by the resulting file instance.
         * @return The parsed file with messages and, if expansion is disabled, terms.
         * @throws FluentlyParserException if the source is invalid, or an expanded term reference
         * is missing, references a missing attribute, or forms a cycle.
         */
        @Throws(FluentlyParserException::class)
        public fun parse( // @formatter:off
            @Language("fluent") source: String,
            expandTerms: Boolean = true,
            globalContextInit: EvaluationContextSpec = {}
        ): LocalizationFile { // @formatter:on
            val charStream = CharStreams.fromString(source)
            val lexer = FluentLexer(charStream)
            lexer.removeErrorListeners()
            lexer.addErrorListener(FluentlyErrorListener(""))
            val tokenStream = CommonTokenStream(lexer)
            tokenStream.fill()
            val tokens = tokenStream.tokens.toList() // Create a copy of the token stream list
            val parser = FluentParser(tokenStream)
            parser.removeErrorListeners()
            parser.addErrorListener(FluentlyErrorListener(""))
            val fileNode = parser.file()
            val file = LocalizationFile( // @formatter:off
                tokens = tokens,
                globalContextInit = globalContextInit
            ) // @formatter:on
            val terms = fileNode.accept(TermParser(file))
            val context = ParserContext(file, terms, expandTerms)
            file.entries += fileNode.accept(context.messageParser)
            if (!expandTerms) file.entries += terms.values // If we don't expand terms at parse time, retain them as entries
            return file
        }

        /**
         * Reads all remaining UTF-8 text from [source] and parses it with term expansion enabled.
         * The caller retains responsibility for closing [source].
         *
         * @param source The Fluent resource to consume.
         * @param globalContextInit Initializer for file-wide functions and variables, as in the string overload.
         * @return The parsed file with term references expanded.
         * @throws FluentlyParserException if the source or an expanded term reference is invalid.
         */
        @Throws(FluentlyParserException::class)
        public fun parse( // @formatter:off
            source: Source,
            globalContextInit: EvaluationContextSpec = {}
        ): LocalizationFile { // @formatter:on
            return parse(source.readString(), globalContextInit = globalContextInit)
        }
    }

    private val defaultContext: EvaluationContext = evaluationContext(this, globalContextInit)

    /** Returns a lazy sequence of messages in current [entries] order. */
    public fun messages(): Sequence<Message> = sequence {
        for (entry in entries) {
            if (entry !is Message) continue
            yield(entry)
        }
    }

    /** Returns a snapshot of messages by name; the last entry wins for duplicate names. */
    public fun messageMap(): Map<String, Message> = messages().associateBy { message -> message.name }

    /** Returns a lazy sequence of retained terms in current [entries] order. */
    public fun terms(): Sequence<Term> = sequence {
        for (entry in entries) {
            if (entry !is Term) continue
            yield(entry)
        }
    }

    /** Returns a snapshot of retained terms by name, without leading dashes; the last duplicate wins. */
    public fun termMap(): Map<String, Term> = terms().associateBy { term -> term.name }

    /** Returns whether this file contains a message named [name]. Terms are not considered. */
    public fun hasMessage(name: String): Boolean = this[name] != null

    /** Returns whether the first message named [entryName] has an attribute named [attribName]. */
    public fun hasAttribute(entryName: String, attribName: String): Boolean = this[entryName, attribName] != null

    /**
     * Returns the first message with the given [name], or `null` if it does not exist.
     */
    public operator fun get(name: String): Message? =
        entries.filterIsInstance<Message>().find { message -> message.name == name }

    /**
     * Returns [attribName] from the first message named [entryName], or `null` if either is missing.
     */
    public operator fun get(entryName: String, attribName: String): Attribute? =
        this[entryName]?.attributes?.get(attribName)

    /**
     * Formats the message with the given [name] using the provided [context].
     *
     * The supplied [context] is merged with this file's preconfigured [globalContextInit]
     * so that variables and functions from both are available during evaluation. Values in
     * [context] take precedence over the file-wide defaults.
     *
     * @param name The message identifier to format.
     * @param context Additional [EvaluationContext] to merge for this call.
     * @return The formatted string, or null if the message does not exist.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if message evaluation fails.
     */
    public fun formatOrNull( // @formatter:off
        name: String,
        context: EvaluationContext
    ): String? { // @formatter:on
        return this[name]?.evaluate(defaultContext + context)
    }

    /**
     * Formats the message [name] by building a transient [EvaluationContext] via [contextInit].
     *
     * The created context is combined with this file's [globalContextInit] so that shared
     * variables and functions are available. [contextInit] runs after the global initializer
     * and can override its registrations. Neither initializer runs if the message is missing.
     *
     * @param name The message identifier to format.
     * @param contextInit Lambda to populate an [EvaluationContextBuilder] per call.
     * @return The formatted string, or null if the message does not exist.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if message evaluation fails.
     */
    public inline fun formatOrNull( // @formatter:off
        name: String,
        crossinline contextInit: EvaluationContextSpec = {}
    ): String? { // @formatter:on
        return this[name]?.evaluate(evaluationContext(this) {
            globalContextInit()
            contextInit()
        })
    }

    /**
     * Formats the attribute [attribName] of message [entryName] using the provided [context].
     *
     * The supplied [context] is merged with this file's cached default context derived from
     * [globalContextInit]. Values in [context] take precedence over file-wide defaults.
     *
     * @param entryName The message identifier that owns the attribute.
     * @param attribName The attribute name to format.
     * @param context Additional [EvaluationContext] to merge for this call.
     * @return The formatted string, or null if the message or attribute does not exist.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if attribute evaluation fails.
     */
    public fun formatOrNull( // @formatter:off
        entryName: String,
        attribName: String,
        context: EvaluationContext
    ): String? { // @formatter:on
        return this[entryName, attribName]?.evaluate(defaultContext + context)
    }

    /**
     * Formats the attribute [attribName] of message [entryName] by constructing a per-call
     * [EvaluationContext] via [contextInit]. The resulting context is combined with the
     * file-level [globalContextInit], which runs first so that [contextInit] can override it.
     * Neither initializer runs if the message or attribute is missing.
     *
     * @param entryName The message identifier that owns the attribute.
     * @param attribName The attribute name to format.
     * @param contextInit Lambda to populate an [EvaluationContextBuilder] per call.
     * @return The formatted string, or null if the message or attribute does not exist.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if attribute evaluation fails.
     */
    public inline fun formatOrNull( // @formatter:off
        entryName: String,
        attribName: String,
        crossinline contextInit: EvaluationContextSpec = {}
    ): String? { // @formatter:on
        return this[entryName, attribName]?.evaluate(evaluationContext(this) {
            globalContextInit()
            contextInit()
        })
    }

    /**
     * Formats the message [name] and returns a non-null string.
     *
     * If the message does not exist, returns `<name>`. Context registrations override file-wide defaults.
     *
     * @param name The message identifier to format.
     * @param context The [EvaluationContext] to merge with the file-level context.
     * @return The formatted message, or a placeholder if missing.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if message evaluation fails.
     */
    public fun format(name: String, context: EvaluationContext): String = formatOrNull(name, context) ?: "<$name>"

    /**
     * Formats the message [name] using an [EvaluationContext] built by [contextInit].
     *
     * If the message does not exist, returns `<name>`. [contextInit] runs after [globalContextInit]
     * and can override its registrations, as in [formatOrNull].
     *
     * @param name The message identifier to format.
     * @param contextInit Lambda to populate an [EvaluationContextBuilder] per call.
     * @return The formatted message, or a placeholder if missing.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if message evaluation fails.
     */
    public fun format(name: String, contextInit: EvaluationContextSpec = {}): String =
        formatOrNull(name, contextInit) ?: "<$name>"

    /**
     * Formats the attribute [attribName] of message [name] and returns a non-null string.
     *
     * If the attribute or message does not exist, returns a placeholder token in the form
     * `<name.attribName>`. Context registrations override file-wide defaults.
     *
     * @param name The message identifier that owns the attribute.
     * @param attribName The attribute name to format.
     * @param context The [EvaluationContext] to merge with the file-level context.
     * @return The formatted attribute, or a placeholder if missing.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if attribute evaluation fails.
     */
    public fun format(name: String, attribName: String, context: EvaluationContext): String =
        formatOrNull(name, attribName, context) ?: "<$name.$attribName>"

    /**
     * Formats the attribute [attribName] of message [name] using a context built by [contextInit].
     *
     * If the attribute or message does not exist, returns a placeholder token in the form
     * `<name.attribName>`. [contextInit] runs after [globalContextInit] and can override its registrations.
     *
     * @param name The message identifier that owns the attribute.
     * @param attribName The attribute name to format.
     * @param contextInit Lambda to populate an [EvaluationContextBuilder] per call.
     * @return The formatted attribute, or a placeholder if missing.
     * @throws dev.karmakrafts.fluently.eval.FluentlyEvaluationException if attribute evaluation fails.
     */
    public fun format(name: String, attribName: String, contextInit: EvaluationContextSpec = {}): String =
        formatOrNull(name, attribName, contextInit) ?: "<$name.$attribName>"

    /**
     * Returns an accessor that formats message values by name.
     *
     * Each delegated-property read formats the message matching the property's name, using
     * [context] over the file-wide defaults. Missing messages produce `<name>` placeholders;
     * evaluation failures propagate to the property reader.
     */
    public fun formatting(context: EvaluationContext): Accessor<String> = Accessor { format(it, context) }

    /**
     * Returns an accessor that formats message values by name.
     *
     * Each delegated-property read formats the message matching the property's name, running
     * [globalContextInit] followed by [contextInit]. Missing messages produce `<name>` placeholders;
     * evaluation failures propagate to the property reader.
     */
    public fun formatting(contextInit: EvaluationContextSpec = {}): Accessor<String> =
        Accessor { format(it, contextInit) }

    /**
     * Returns an accessor for attributes of the given [entryName].
     *
     * Each delegated-property read uses the property's name as an attribute of [entryName],
     * with [context] overriding file-wide defaults. Missing values produce `<entryName.attribute>`
     * placeholders; evaluation failures propagate to the property reader.
     */
    public fun formatting(entryName: String, context: EvaluationContext): Accessor<String> = Accessor { attribName ->
        format(entryName, attribName, context)
    }

    /**
     * Returns an accessor for attributes of the given [entryName].
     *
     * Each delegated-property read uses the property's name as an attribute of [entryName],
     * running [globalContextInit] followed by [contextInit]. Missing values produce
     * `<entryName.attribute>` placeholders; evaluation failures propagate to the property reader.
     */
    public fun formatting(entryName: String, contextInit: EvaluationContextSpec = {}): Accessor<String> =
        Accessor { attribName ->
            format(entryName, attribName, contextInit)
        }

    /**
     * Applies [reducer] to all entries, including retained terms, in list order and sequentially
     * aggregates the results. A single entry's result is returned without aggregation.
     *
     * @param R The type of the value produced by reducing this file
     *  using the given [ElementReducer].
     * @param reducer The [ElementReducer] instance which to apply
     *  to all entries of this file.
     * @return A value aggregated by the given [ElementReducer] instance.
     * @throws UnsupportedOperationException if [entries] is empty.
     */
    public fun <R> accept(reducer: ElementReducer<R>): R {
        return entries.map { entry -> entry.accept(reducer) }.reduce(reducer::aggregate)
    }

    /**
     * Reduces entries of type [T] in list order and sequentially aggregates their results.
     *
     * @param T The entry type to include; other entry types are ignored.
     * @param R The result type produced by [reducer].
     * @param reducer The reducer applied to each matching entry.
     * @return The combined result, or the sole entry's result without aggregation.
     * @throws UnsupportedOperationException if there are no entries of type [T].
     */
    public inline fun <reified T : LocalizationEntry, R> acceptOnly(reducer: ElementReducer<R>): R { // @formatter:off
        return entries.filterIsInstance<T>()
            .map { entry -> entry.accept(reducer) }
            .reduce(reducer::aggregate)
    } // @formatter:on
}