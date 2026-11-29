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

import com.strumenta.antlrkotlin.gradle.AntlrKotlinTask
import dev.karmakrafts.conventions.configureJava
import dev.karmakrafts.conventions.dokka.configureDokka
import dev.karmakrafts.conventions.dokka.withKotlin
import dev.karmakrafts.conventions.kotlin.defaultCompilerOptions
import dev.karmakrafts.conventions.kotlin.withAndroidLibrary
import dev.karmakrafts.conventions.kotlin.withBrowser
import dev.karmakrafts.conventions.kotlin.withDefaultDeviceTests
import dev.karmakrafts.conventions.kotlin.withDefaultHostTests
import dev.karmakrafts.conventions.kotlin.withJvm
import dev.karmakrafts.conventions.kotlin.withLinuxArm64StandaloneTests
import dev.karmakrafts.conventions.kotlin.withNative
import dev.karmakrafts.conventions.kotlin.withNodeJs
import dev.karmakrafts.conventions.kotlin.withWasmWasi
import dev.karmakrafts.conventions.kotlin.withWasmtime
import dev.karmakrafts.conventions.kotlin.withWeb
import dev.karmakrafts.conventions.setProjectInfo
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.gradle.jvm.tasks.Jar as JvmJar

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.antlrKotlin)
    alias(libs.plugins.dokka)
    signing
    `maven-publish`
}

configureJava(libs.versions.java)

configureDokka {
    withKotlin()
}

@OptIn(ExperimentalWasmDsl::class) //
kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    explicitApi()
    defaultCompilerOptions()
    withSourcesJar()
    withAndroidLibrary("$group.frontend") {
        withDefaultHostTests()
        withDefaultDeviceTests()
    }
    withNative()
    withLinuxArm64StandaloneTests()
    withJvm()
    withWeb {
        compilerOptions {
            target = "es2020"
        }
        useEsModules()
        withBrowser()
        withNodeJs()
    }
    withWasmWasi {
        @OptIn(ExperimentalWasmDsl::class) //
        withWasmtime()
    }
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain {
            kotlin.srcDir(layout.buildDirectory.dir("generatedAntlr"))
            dependencies {
                api(libs.antlrKotlin.runtime)
            }
        }
        commonTest {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.annotations)
            }
        }
    }
}

tasks {
    val generateKotlinGrammarSource = register<AntlrKotlinTask>("generateKotlinGrammarSource") {
        group = "antlr"
        description = "Generate the Kotlin source code for the Fluently language frontend"
        dependsOn("cleanGenerateKotlinGrammarSource")
        source = fileTree(layout.projectDirectory.dir("src/main/antlr")) {
            include("*.g4")
        }
        packageName = "${project.group}.frontend"
        arguments = listOf("-visitor")
        outputDirectory = layout.buildDirectory.dir("generatedAntlr/${packageName!!.replace('.', '/')}").get().asFile
    }
    withType<KotlinCompilationTask<*>> {
        dependsOn(generateKotlinGrammarSource)
    }
    withType<JvmJar> {
        dependsOn(generateKotlinGrammarSource)
    }
    named("prepareKotlinIdeaImport") {
        dependsOn(generateKotlinGrammarSource)
    }
}

publishing {
    setProjectInfo(
        name = "Fluently Frontend",
        description = "Lexer and parser frontend for the Fluently localization system",
        url = "https://git.karmakrafts.dev/kk/fluently"
    )
}