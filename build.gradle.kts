/*
 * SPDX-FileCopyrightText: 2024, 2026 INFO.nl
 * SPDX-License-Identifier: EUPL-1.2+
 */

import com.diffplug.gradle.spotless.SpotlessExtension
import com.github.gradle.node.npm.task.NpmTask
import dev.detekt.gradle.Detekt
import groovy.json.JsonSlurper
import io.smallrye.openapi.api.OpenApiConfig.DuplicateOperationIdBehavior
import io.smallrye.openapi.api.OpenApiConfig.OperationIdStrategy
import org.cyclonedx.gradle.CyclonedxDirectTask
import org.cyclonedx.model.Component
import org.gradle.api.plugins.JavaBasePlugin.BUILD_TASK_NAME
import org.gradle.api.plugins.JavaBasePlugin.DOCUMENTATION_GROUP
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.time.Instant
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    java
    war
    jacoco
    `jvm-test-suite`

    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.jsonschema2pojo)
    alias(libs.plugins.openapi.generator)
    alias(libs.plugins.gradle.node)
    alias(libs.plugins.openapi)
    alias(libs.plugins.detekt)
    alias(libs.plugins.spotless)
    alias(libs.plugins.owasp.dependencycheck)
    alias(libs.plugins.cyclonedx)
    alias(libs.plugins.allopen)
    alias(libs.plugins.noarg)
}

repositories {
    mavenLocal()
    mavenCentral()
    // Add the Public JBoss Maven repository.
    // This is the best practice when provisioning a WildFly server, as some WildFly components may not be available in Maven Central.
    maven("https://repository.jboss.org/nexus/content/groups/public-jboss") {
        // The Node.js distribution is served by the Gradle Node plugin's own repository.
        // Without this filter an outage of the JBoss repository fails the build, because Gradle
        // treats a 5xx from any candidate repository as fatal instead of moving on to the next one.
        content { excludeGroup("org.nodejs") }
    }
}

buildscript {
    dependencies {
        // Temporary workaround that enables the Smallrye OpenAPI Gradle plugin to be able to scan Kotlin metadata.
        // This can be removed once this issue is fixed in a future version of Smallrye.
        // See: https://github.com/smallrye/smallrye-open-api/pull/2471
        classpath(libs.kotlinx.metadata.jvm)
    }
}

group = "nl.info.common-ground"
description = "Zaakafhandelcomponent"

// Sets the Java version for all Kotlin and Java compilation tasks (source and target compatibility).
// Make sure this Java version is supported by the version of Kotlin and of the WildFly Application Server that we use
// and try to keep this Java version in sync with the JRE and JDK versions used in the
// ZAC Docker image and in our GitHub workflows.
val javaVersion = 25

val branchName = if (project.hasProperty("branchName")) {
    project.property("branchName").toString()
} else {
    "localdev"
}
extra.set("branchName", branchName)

val commitHash = if (project.hasProperty("commitHash")) {
    project.property("commitHash").toString()
} else {
    "localdev"
}
extra.set("commitHash", commitHash)

// create custom configuration for the JaCoCo agent JAR used to generate code coverage of our integration tests
// see: https://blog.akquinet.de/2018/09/06/test-coverage-for-containerized-java-apps/
val jacocoAgentJarForItest: Configuration = configurations.create("jacocoAgentJarForItest") {
    isTransitive = false
}

val versionNumber = if (project.hasProperty("versionNumber")) {
    project.property("versionNumber").toString()
} else {
    "dev"
}
extra.set("versionNumber", versionNumber)

// create custom configuration for extra dependencies that are required in the generated WAR
val warLib: Configuration = configurations.create("warLib") {
    extendsFrom(configurations["compileOnly"])
}

// pom.xml's <wildfly.version> is the single source of truth for the version of WildFly we build
// against; read it here so it does not need to be duplicated in the Gradle build. It is used below
// to import WildFly's own published BOMs, so that most of the 'dependencies provided by WildFly'
// get their version directly from WildFly instead of it being hand-copied into libs.versions.toml.
val wildflyVersion: String = readWildFlyVersion(layout.projectDirectory.file("pom.xml").asFile)

val zacDockerImage = if (project.hasProperty("zacDockerImage")) {
    project.property("zacDockerImage").toString()
} else {
    "ghcr.io/infonl/zaakafhandelcomponent:dev"
}
extra.set("zacDockerImage", zacDockerImage)

fun Directory.toProjectRelativePath() = toString().replace("${layout.projectDirectory}/", "")

// For consistency, the layout of some known paths are determined here, and below as relative paths.
// This means that we can use these and are less likely to make mistakes when using them
val srcGenerated = layout.projectDirectory.dir("src/generated")
val srcResources = layout.projectDirectory.dir("src/main/resources")
val srcApp = layout.projectDirectory.dir("src/main/app")
val appPath = srcApp.toProjectRelativePath()
val srcE2e = layout.projectDirectory.dir("src/e2e")
val e2ePath = srcE2e.toProjectRelativePath()

// WildFly loads its logging filters from a module of the server, not from a deployment, so the ZAC logging filter
// has a source set of its own that the build packages as such a module; see ADR-0011
val logFilter: SourceSet = sourceSets.create("logFilter")

// Detekt loads its rules from a plugin, so the ZAC rules for log events have a source set of their own that the
// detekt tasks load as such a plugin, and a test source set that runs them against code snippets
val detektRules: SourceSet = sourceSets.create("detektRules")
val detektRulesTest: SourceSet = sourceSets.create("detektRulesTest") {
    compileClasspath += detektRules.output
    runtimeClasspath += detektRules.output
}
val wildflyExtraServerContent = layout.buildDirectory.dir("wildfly/extra-server-content")

dependencies {
    implementation(kotlin("stdlib-jdk8"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.apache.commons.lang)
    implementation(libs.apache.commons.text)
    implementation(libs.apache.commons.collections)
    implementation(libs.commons.io)
    implementation(libs.opencsv)
    implementation(libs.flowable.engine)
    implementation(libs.flowable.cdi)
    implementation(libs.flowable.cmmn.engine)
    implementation(libs.flowable.cmmn.cdi)
    implementation(libs.flowable.cmmn.engine.configurator)
    implementation(libs.slf4j.jdk14)
    implementation(libs.auth0.java.jwt)
    implementation(libs.javax.cache.api)
    implementation(libs.google.guava)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.apache.solr)
    implementation(libs.apache.solr.jetty)
    implementation(libs.webdav.servlet)
    implementation(libs.htmlcleaner)
    implementation(libs.caffeine)
    implementation(libs.jol.core)
    implementation(libs.jackson.core)
    implementation(libs.jackson.annotations)
    implementation(libs.jackson.kotlin)
    implementation(libs.jackson.jsr310)
    implementation(libs.opentelemetry.api)
    implementation(libs.opentelemetry.instrumentation.annotations)
    implementation(libs.opentelemetry.extension.kotlin)
    implementation(libs.keycloak.admin.client) {
        // exclude RESTEasy transitive dependencies because RESTEasy is already provided for by WildFly
        // and these transitive dependencies may cause conflicts with the RESTEasy version provided by WildFly
        exclude(group = "org.jboss.resteasy")
    }
    implementation(libs.jacobras.human.readable)
    implementation(libs.okhttp)
    implementation(libs.okhttp.urlconnection)

    runtimeOnly(libs.infinispan.jcache)
    runtimeOnly(libs.infinispan.cdi.embedded)

    // declare dependencies that are required in the generated WAR; see war section below
    // simply marking them as 'compileOnly' or 'implementation' does not work
    warLib(libs.apache.httpclient)
    warLib(libs.reactive.streams)
    // WildFly does already include the Jakarta Mail API lib so not sure why, but we need to
    // include it in the WAR or else ZAC will fail to be deployed
    warLib(libs.jakarta.mail)
    // commons-io is also a transitive dependency of the WildFly BOMs imported below (via
    // jboss-resteasy-multipart-provider), and now resolves to the exact same version there as our
    // own dependency below; Gradle's war plugin excludes anything that also resolves inside
    // 'providedCompile' from the WAR, so without this it would be silently dropped even though
    // WildFly does not actually provide it to our deployment, causing a NoClassDefFoundError
    // for org.apache.commons.io.FilenameUtils at runtime
    warLib(libs.commons.io)

    // dependencies provided by WildFly
    // import WildFly's own published BOMs as platforms, so that the versions of the dependencies
    // below come directly from WildFly instead of being hand-copied into libs.versions.toml;
    // see the comment above the WildFly-provided entries in libs.versions.toml for the small
    // number of exceptions that are not covered by these BOMs and are still pinned manually
    providedCompile(platform("org.wildfly.bom:wildfly-ee:$wildflyVersion"))
    providedCompile(platform("org.wildfly.bom:wildfly-expansion:$wildflyVersion"))
    providedCompile(libs.jakarta.jakartaee)
    providedCompile(libs.eclipse.microprofile.rest.client.api)
    providedCompile(libs.eclipse.microprofile.config.api)
    providedCompile(libs.eclipse.microprofile.health.api)
    providedCompile(libs.eclipse.microprofile.fault.tolerance.api)
    providedCompile(libs.eclipse.microprofile.openapi.api)
    providedCompile(libs.jboss.resteasy.multipart.provider)
    // resteasy-client brings commons-codec with it, which would make the war plugin drop the commons-codec that
    // Flowable needs from the WAR, while WildFly does not provide it to our deployment
    providedCompile(libs.jboss.resteasy.client) {
        exclude(group = "commons-codec")
    }
    providedCompile(libs.wildfly.security.elytron.http.oidc)
    providedCompile(libs.hibernate.validator)
    providedCompile(libs.jboss.logging)
    // ~dependencies provided by WildFly

    "logFilterImplementation"(kotlin("stdlib"))
    "logFilterCompileOnly"(libs.jboss.logmanager)
    // ZacLogger writes a ZacLogRecord, which WildFly provides to the deployment from the ZAC logging filter module
    compileOnly(logFilter.output)
    compileOnly(libs.jboss.logmanager)

    testImplementation(logFilter.output)
    testImplementation(libs.jboss.logmanager)
    // the JSON formatter of jboss-logmanager needs a javax.json implementation, which WildFly provides as a module
    testImplementation(libs.glassfish.javax.json)
    testImplementation(libs.kotlinx.coroutines.test)
    // yasson is required for using a JSONB context in our unit tests
    // where we do not have the WildFly runtime environment available
    testImplementation(libs.eclipse.yasson)
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.mockk)
    testImplementation(libs.archunit)
    testImplementation(libs.json)
    // SmallRye Health implementation for MicroProfile Health tests
    testImplementation(libs.smallrye.health)
    // Hibernate Validator requires an implementation of the Jakarta Expression Language
    // runtime this is provided for by the WildFly runtime environment
    // for our unit tests we use the reference implementation
    testImplementation(libs.glassfish.expressly)

    detektPlugins(libs.detekt.rules.ktlint.wrapper)
    detektPlugins(detektRules.output)

    "detektRulesCompileOnly"(libs.detekt.api)
    "detektRulesTestImplementation"(libs.detekt.test)
    "detektRulesTestImplementation"(libs.kotest.runner.junit5)

    jacocoAgentJarForItest(variantOf(libs.jacoco.agent) { classifier("runtime") })
}

val itestShardsFile = layout.projectDirectory.file("src/itest/itest-shards.txt")
val itestSpecsDirectory = layout.projectDirectory.dir("src/itest/kotlin")

/**
 * Returns the fully qualified names of the integration test specs that [itestShardsFile] assigns to the given
 * shard, after checking that every spec under [itestSpecsDirectory] is assigned to exactly one shard.
 */
fun itestSpecsInShard(shard: String): List<String> {
    val shards = readItestShards()
    val specsInShard = shards[shard] ?: error(
        "Integration test shard '$shard' does not exist in '${itestShardsFile.asFile.path}'. " +
            "Available shards: ${shards.keys}"
    )
    val assignedSpecs = shards.values.flatten()
    val existingSpecs = findItestSpecs()
    val problems = buildList {
        assignedSpecs.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            .takeIf { it.isNotEmpty() }?.let { add("assigned to more than one shard: $it") }
        (existingSpecs - assignedSpecs.toSet())
            .takeIf { it.isNotEmpty() }?.let { add("not assigned to any shard: $it") }
        (assignedSpecs.toSet() - existingSpecs)
            .takeIf { it.isNotEmpty() }
            ?.let { add("assigned to a shard but not found under '${itestSpecsDirectory.asFile.path}': $it") }
    }
    if (problems.isNotEmpty()) {
        error("'${itestShardsFile.asFile.path}' is out of date. Specs ${problems.joinToString("; ")}")
    }
    return specsInShard
}

/**
 * Reads [itestShardsFile]: a `[shard N]` header starts a shard and every following non-blank, non-comment line
 * is the fully qualified name of a spec in that shard.
 */
fun readItestShards(): Map<String, List<String>> {
    val shards = linkedMapOf<String, MutableList<String>>()
    var currentShard: String? = null
    val lines = itestShardsFile.asFile.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
    for (line in lines) {
        val shardHeader = Regex("""\[shard (\d+)]""").matchEntire(line)
        if (shardHeader != null) {
            currentShard = shardHeader.groupValues[1]
            shards.getOrPut(shardHeader.groupValues[1]) { mutableListOf() }
        } else {
            val shard = currentShard
                ?: error("'${itestShardsFile.asFile.path}': '$line' is listed before the first '[shard N]' header")
            shards.getValue(shard).add(line)
        }
    }
    return shards
}

/**
 * Finds the fully qualified names of all Kotest specs under [itestSpecsDirectory]: the top-level classes
 * that extend one of the Kotest spec styles.
 */
fun findItestSpecs(): Set<String> =
    itestSpecsDirectory.asFileTree.matching { include("**/*.kt") }.files.mapNotNullTo(sortedSetOf()) { specFile ->
        val source = specFile.readText()
        val packageName = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE).find(source)?.groupValues?.get(1)
        val specName = Regex("""^class\s+(\w+)\s*:\s*\w*Spec\(""", RegexOption.MULTILINE).find(source)?.groupValues?.get(1)
        if (packageName != null && specName != null) "$packageName.$specName" else null
    }

testing {
    suites {
        // configure the default unit test suite to use JUnit Jupiter
        getByName<JvmTestSuite>("test") {
            useJUnitJupiter()

            targets.all {
                testTask.configure {
                    // run the unit tests in multiple JVM forks so they use the available CPU cores
                    // instead of a single fork. Process-level isolation keeps tests independent.
                    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
                    // jboss-logmanager is on the test classpath for the tests of the WildFly logging filter, but
                    // would otherwise replace the JDK log manager, so that tests can no longer capture log records
                    systemProperty("java.util.logging.manager", "java.util.logging.LogManager")
                }
            }
        }

        // register integration test suite named `itest` to preserve existing task/config names
        register<JvmTestSuite>("itest") {
            useJUnitJupiter()

            dependencies {
                implementation(libs.jacoco.core)
                implementation(libs.json)
                implementation(libs.kotest.runner.junit5)
                implementation(libs.kotest.assertions.json)
                implementation(libs.slf4j.simple)
                implementation(libs.okhttp)
                implementation(libs.okhttp.urlconnection)
                implementation(libs.auth0.java.jwt)
                implementation(libs.github.kotlin.logging)
                implementation(libs.kotlin.csv.jvm)
            }

            targets {
                all {
                    // configure the generated test task for this suite
                    testTask.configure {
                        // mirror previous behavior
                        useJUnitPlatform()
                        systemProperty("zacDockerImage", zacDockerImage)
                        // The tests take each date from an explicit time zone ('src/itest/.../util/ItestTime.kt'):
                        // Europe/Amsterdam for a date that ZAC computes or reads, UTC for one of Open Zaak, which
                        // always runs in UTC. The test JVM runs in UTC like ZAC in the itest stack (see
                        // 'scripts/kind/values/zac-itest.yaml'), so that code that still uses the default time zone
                        // behaves the same on a developer's machine as in CI.
                        systemProperty("user.timezone", "UTC")
                        // write the (very verbose) integration test log to a file instead of the console
                        // when the 'itestLogFile' Gradle property is set, as is done in CI
                        providers.gradleProperty("itestLogFile").orNull?.let { itestLogFile ->
                            systemProperty("org.slf4j.simpleLogger.logFile", itestLogFile)
                            val itestLogDirectory = file(itestLogFile).parentFile
                            doFirst { itestLogDirectory.mkdirs() }
                        }
                        // run only the specs of one shard from 'src/itest/itest-shards.txt' when the 'itestShard'
                        // Gradle property is set, as is done in CI
                        providers.gradleProperty("itestShard").orNull?.let { itestShard ->
                            val specsInShard = itestSpecsInShard(itestShard)
                            systemProperty("zac.itest.shard", itestShard)
                            filter { specsInShard.forEach { includeTestsMatching(it) } }
                        }
                        // override the number of specs that run concurrently, for example with
                        // '-PitestSpecConcurrency=1' to run the specs one by one when debugging
                        providers.gradleProperty("itestSpecConcurrency").orNull?.let {
                            systemProperty("zac.itest.specConcurrency", it)
                        }
                        testLogging {
                            events(TestLogEvent.FAILED)
                            exceptionFormat = TestExceptionFormat.FULL
                        }
                        dependsOn("buildDockerImage")
                        // always execute the integration tests
                        outputs.upToDateWhen { false }
                    }
                }
            }
        }
    }
}

allOpen {
    // enable all-open plugin for Kotlin so that WildFly's dependency injection framework (Weld)
    // can proxy our Kotlin classes when they have our custom annotation
    // because by default Kotlin classes are final
    annotation("nl.info.zac.util.AllOpen")
}

noArg {
    // enable no-arg plugin for Kotlin so that WildFly's dependency injection framework (Weld)
    // can instantiate our Kotlin classes without a no-arg constructor
    annotation("nl.info.zac.util.NoArgConstructor")
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

java {
    // add our generated client code to the main source set
    sourceSets["main"].java
        .srcDir(srcGenerated.dir("productaanvraag/java"))
        .srcDir(srcGenerated.dir("kvk/zoeken/java"))
        .srcDir(srcGenerated.dir("kvk/basisprofiel/java"))
        .srcDir(srcGenerated.dir("kvk/vestigingsprofiel/java"))
        .srcDir(srcGenerated.dir("brp/java"))
        .srcDir(srcGenerated.dir("bag/java"))
        .srcDir(srcGenerated.dir("klanten/java"))
        .srcDir(srcGenerated.dir("zgw/brc/java"))
        .srcDir(srcGenerated.dir("zgw/drc/java"))
        .srcDir(srcGenerated.dir("zgw/zrc/java"))
        .srcDir(srcGenerated.dir("zgw/ztc/java"))
        .srcDir(srcGenerated.dir("or/objects/java"))
        .srcDir(srcGenerated.dir("pabc/java"))
        .srcDir(srcGenerated.dir("notificaties/consumer/java"))
}

jsonSchema2Pojo {
    // generates Java model files for the "productaanvraag" JSON schema(s)
    setSource(srcResources.dir("json-schemas/productaanvraag").asFileTree)
    setSourceType("jsonschema")
    targetDirectory = srcGenerated.dir("productaanvraag/java").asFile
    targetPackage = "nl.info.zac.productaanvraag.model.generated"
    setAnnotationStyle("JSONB2")
    dateType = "java.time.LocalDate"
    dateTimeType = "java.time.ZonedDateTime"
    timeType = "java.time.LocalTime"
    includeHashcodeAndEquals = false
    includeToString = false
    initializeCollections = false
    includeAdditionalProperties = false
}

kotlin {
    // Set the Java version for all Kotlin and Java compilation tasks,
    // including source and target compatibility.
    // See: https://www.baeldung.com/kotlin/gradle-kotlin-bytecode-version
    jvmToolchain(javaVersion)
}

node {
    fun isNodeVersionAvailable(version: String): Boolean {
        val url = URI("https://nodejs.org/dist/v$version/").toURL()
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "HEAD"
        return connection.responseCode == HttpURLConnection.HTTP_OK
    }

    fun getLatestAvailableVersion(version: String): String {
        val baseVersion = version.substringBeforeLast('.')
        var patchVersion = version.substringAfterLast('.').toInt()
        while (patchVersion >= 0) {
            val currentVersion = "$baseVersion.$patchVersion"
            if (isNodeVersionAvailable(currentVersion)) {
                return currentVersion
            }
            patchVersion--
        }
        error("No available version found for base version $baseVersion")
    }

    fun packageJsonNodeVersion(): String {
        val packageJson = file("$srcApp/package.json").readText()
        val regex = """"node":\s*"([^"]+)"""".toRegex()
        return regex.find(packageJson)?.groups?.get(1)?.value ?: error("Node version not found")
    }

    fun packageJsonNpmVersion(): String {
        val packageJson = file("$srcApp/package.json").readText()
        val regex = """"npm":\s*"([^"]+)"""".toRegex()
        return regex.find(packageJson)?.groups?.get(1)?.value ?: error("npm version not found")
    }

    download.set(true)
    version.set(packageJsonNodeVersion().let(::getLatestAvailableVersion))
    npmVersion.set(packageJsonNpmVersion())
    distBaseUrl.set("https://nodejs.org/dist")
    nodeProjectDir.set(srcApp.asFile)
    if (System.getenv("CI") != null) {
        npmInstallCommand.set("ci")
    } else {
        npmInstallCommand.set("install")
    }
}

smallryeOpenApi {
    infoTitle.set("Zaakafhandelcomponent backend API")
    schemaFilename.set("META-INF/openapi/openapi")
    operationIdStrategy.set(OperationIdStrategy.METHOD)
    duplicateOperationIdBehavior.set(DuplicateOperationIdBehavior.FAIL)
    outputFileTypeFilter.set("JSON")
}

val nodeExt = extensions.getByType(com.github.gradle.node.NodeExtension::class.java)
val npmExec = file(".gradle/npm/npm-v${nodeExt.npmVersion.get()}/bin/npm")
val nodeExec = file(".gradle/nodejs/node-v${nodeExt.version.get()}-linux-x64/bin/node")

val prettierBase = libs.versions.spotless.prettier.base.get()
val prettierOrganizeImports = libs.versions.spotless.prettier.organize.imports.get()
// prettier-plugin-organize-imports only declares an unbounded ">=2.9" peer dependency on TypeScript, so without
// pinning it explicitly, npm resolves whatever the latest TypeScript release happens to be at install time. That
// makes the import-organizing result non-deterministic across environments/CI runs. Pin it to the same version
// the frontend itself uses, read directly from src/main/app/package.json, so results are consistent everywhere.
val prettierTypescript = readPackageJsonDependencyVersion(srcApp.file("package.json").asFile, "typescript")
val prettierDevDependencies = mapOf(
    "prettier" to prettierBase,
    "prettier-plugin-organize-imports" to prettierOrganizeImports,
    "typescript" to prettierTypescript
)
val prettierTypescriptConfig = mapOf("parser" to "typescript", "plugins" to arrayOf("prettier-plugin-organize-imports"))

fun com.diffplug.gradle.spotless.FormatExtension.PrettierConfig.withNodeExecutables() =
    npmExecutable(npmExec).nodeExecutable(nodeExec)

configure<SpotlessExtension> {
    format("misc") {
        target(".gitattributes", ".gitignore", ".containerignore", ".dockerignore")

        trimTrailingWhitespace()
        leadingTabsToSpaces()
        endWithNewline()
    }
    java {
        target("src/main/java/**/*.java")

        removeUnusedImports()
        importOrderFile("config/importOrder.txt")

        formatAnnotations()

        // Latest supported version:
        // https://github.com/diffplug/spotless/tree/main/lib-extra/src/main/resources/com/diffplug/spotless/extra/eclipse_wtp_formatter
        eclipse(libs.versions.spotless.eclipse.formatter.get()).configFile("config/zac.xml")
    }
    format("e2e") {
        target("$e2ePath/**/*.js", "$e2ePath/**/*.ts")
        targetExclude(
            "$e2ePath/node_modules/**",
            "$e2ePath/.features-gen/**",
            "$e2ePath/generated/**",
            "$e2ePath/playwright-report/**",
            "$e2ePath/test-results/**"
        )

        prettier(prettierDevDependencies).withNodeExecutables().config(prettierTypescriptConfig)
    }
    gherkin {
        target("$e2ePath/**/*.feature")
        targetExclude("$e2ePath/node_modules/**")

        gherkinUtils()
    }
    format("app") {
        target("$appPath/**/*.js", "$appPath/**/*.ts")
        targetExclude(
            "$appPath/node_modules/**",
            "$appPath/src/generated/**",
            "$appPath/coverage/**",
            "$appPath/dist/**",
            "$appPath/.angular/**"
        )

        prettier(prettierDevDependencies).withNodeExecutables().config(prettierTypescriptConfig)
    }
    format("json") {
        target(
            "src/**/*.json",
            "scripts/bruno/**/*.json",
            "scripts/kind/seed/**/*.json",
            "scripts/load-test/**/*.json"
        )
        targetExclude(
            "$e2ePath/node_modules/**",
            "$e2ePath/reports/**",
            "$e2ePath/.auth/**",
            "$e2ePath/playwright-report/**",
            "$e2ePath/test-results/**",
            "$appPath/node_modules/**",
            "$appPath/dist/**",
            "$appPath/.angular/**",
            "src/**/package-lock.json",
            "$appPath/coverage/**"
        )

        prettier(mapOf("prettier" to prettierBase)).withNodeExecutables().config(mapOf("parser" to "json"))
    }
    format("html") {
        target("src/**/*.html", "src/**/*.htm")
        targetExclude(
            "$e2ePath/node_modules/**",
            "$e2ePath/reports/**",
            "$e2ePath/.auth/**",
            "$e2ePath/playwright-report/**",
            "$e2ePath/test-results/**",
            "$appPath/node_modules/**",
            "$appPath/dist/**",
            "$appPath/.angular/**",
            "$appPath/coverage/**",
        )

        prettier(mapOf("prettier" to prettierBase)).withNodeExecutables().config(mapOf("parser" to "angular"))
    }
    format("less") {
        target("src/**/*.less")
        targetExclude(
            "$e2ePath/node_modules/**",
            "$e2ePath/reports/**",
            "$e2ePath/.auth/**",
            "$e2ePath/playwright-report/**",
            "$e2ePath/test-results/**",
            "$appPath/node_modules/**",
            "$appPath/dist/**",
            "$appPath/.angular/**",
        )

        prettier(mapOf("prettier" to prettierBase)).withNodeExecutables().config(mapOf("parser" to "less"))
    }
}

tasks {
    clean {
        dependsOn("cleanMaven")

        delete(".gradle/configuration-cache")
        delete(srcGenerated)

        finalizedBy("cleanApp", "cleanE2e")
    }

    register<Delete>("cleanApp") {
        description = "Deletes the App build output"
        group = "build"

        delete(srcApp.dir("dist"))
        delete(srcApp.dir("reports"))
        delete(srcApp.dir("src/generated"))
        delete(srcApp.dir("coverage"))
    }

    register<Delete>("cleanE2e") {
        description = "Cleans the e2e build output"
        group = "build"

        delete(srcE2e.dir("reports"))
    }

    build {
        dependsOn("generateWildFlyBootableJar")
    }

    compileJava {
        dependsOn("generateJavaClients")
    }

    compileKotlin {
        dependsOn("generateJavaClients")

        compilerOptions {
            // Enable the experimental return value checker so that we can use the `@CheckReturnValue` annotation
            // in our codebase to report on unused return values.
            // see: https://kotlinlang.org/docs/whatsnew23.html#unused-return-value-checker
            freeCompilerArgs.add("-Xreturn-value-checker=check")
        }
    }

    jacocoTestReport {
        dependsOn(test)

        reports {
            xml.required = true
            html.required = false
        }
    }

    processResources {
        // exclude resources that we do not need in the build artefacts
        exclude("api-specs/**")
        exclude("wildfly/**")
    }

    register<Detekt>("detektApply") {
        description = "Apply detekt fixes."
        autoCorrect = true
        ignoreFailures = true
    }

    withType<Detekt>().configureEach {
        config.setFrom("$rootDir/config/detekt.yml")
        // our Detekt configuration build builds upon the default configuration
        buildUponDefaultConfig = true
    }

    // detektMain, detektTest and detektItest analyse the Kotlin source sets with type resolution, which rules such as
    // UnsafeCallOnNullableType need to fire at all. The plain detekt task has no classpath, so it only covers the
    // build script and runs the type resolution tasks for everything else.
    named<Detekt>("detekt") {
        setSource(files("build.gradle.kts"))
        dependsOn("detektMain", "detektTest", "detektItest", "detektLogFilter", "detektDetektRules", "detektDetektRulesTest")
    }

    named<Detekt>("detektApply") {
        setSource(
            files(
                "src/main/kotlin",
                "src/test/kotlin",
                "src/itest/kotlin",
                "src/logFilter/kotlin",
                "src/detektRules/kotlin",
                "src/detektRulesTest/kotlin",
                "build.gradle.kts"
            )
        )
    }

    getByName("spotlessApply").finalizedBy(listOf("detektApply"))

    // run all spotless frontend tasks after the frontend linting task because
    // the linting task has as it's output the frontend source files which are
    // input for the spotless tasks
    getByName("spotlessApp").dependsOn("npmRunBuild").mustRunAfter("npmRunLint")
    getByName("spotlessE2e").dependsOn("npmSetup")
    getByName("spotlessHtml").dependsOn("npmRunBuild").mustRunAfter("npmRunLint")
    getByName("spotlessJson").dependsOn("npmRunBuild").mustRunAfter("npmRunLint")
    getByName("spotlessLess").dependsOn("npmRunBuild").mustRunAfter("npmRunLint")

    // ensure the integration test compilation task depends on the jacoco agent copy and runs after docker image build
    getByName("compileItestKotlin") {
        dependsOn("copyJacocoAgentForItest")
        mustRunAfter("buildDockerImage")
    }

    withType<JacocoReport> {
        // exclude Java client code that was auto generated at build time
        afterEvaluate {
            classDirectories.setFrom(
                classDirectories.files.map {
                    fileTree(it).matching {
                        exclude("**/generated/**")
                    }
                }
            )
        }
    }

    withType<Test> {
        useJUnitPlatform()
    }

    named<Test>("test") {
        // ArchUnit freezes the violations of an unknown rule, such as a renamed one, and drops fixed violations by
        // updating the store. On CI it may not update the store, so the build fails when the committed store is not up to date.
        if (providers.environmentVariable("CI").orNull == "true") {
            systemProperty("archunit.freeze.store.default.allowStoreUpdate", "false")
        }
    }

    register<Test>("detektRulesTest") {
        description = "Runs the tests of the ZAC Detekt rules"
        group = "verification"
        testClassesDirs = detektRulesTest.output.classesDirs
        classpath = detektRulesTest.runtimeClasspath
    }

    named("test") {
        dependsOn("detektRulesTest")
    }

    withType<Javadoc> {
        options.encoding = "UTF-8"
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
    }

    withType<War> {
        dependsOn("npmRunBuild")

        // add built frontend resources to WAR archive
        from("$appPath/dist/zaakafhandelcomponent")

        // explicitly add our 'warLib' 'transitive' dependencies that are required in the generated WAR
        classpath(files(configurations["warLib"]))
    }

    // Generic configuration for the generate Java clients tasks.
    // Note that we do not specify one generic output directory but instead
    // specify a specific non-overlapping output directory per task so that
    // Gradle can cache the outputs for these tasks.
    withType<GenerateTask> {
        group = BUILD_TASK_NAME
        generatorName.set("java")
        generateApiTests.set(false)
        generateApiDocumentation.set(false)
        generateModelTests.set(false)
        generateModelDocumentation.set(false)
        globalProperties.set(
            mapOf(
                // generate model files only (note that an empty string indicates: generate all)
                "modelDocs" to "false",
                "apis" to "false",
                "models" to ""
            )
        )
        configOptions.set(
            mapOf(
                "library" to "microprofile",
                "microprofileRestClientVersion" to libs.versions.openapi.generator.eclipse.microprofile.rest.client.api.get(),
                "sourceFolder" to "",
                "dateLibrary" to "java8",
                "useJakartaEe" to "true",
                "useBeanValidation" to "true"
            )
        )
        // Specify custom Mustache template dir as temporary workaround for issues we have with the OpenAPI Generator.
        // Both issues have to do with the support for JSON-B polymorphism type annotations introduced by
        // https://github.com/OpenAPITools/openapi-generator/pull/20164 in OpenAPI Generator version 7.11.
        // Instead of overriding these Mustache templates, the obvious workaround seems to set the additional property
        // 'jsonbPolymorphism' to false in this Gradle build file. However, that does not seem to work.
        // Probably because this property is set by the OpenAPI Generator library itself regardless of our configuration.
        templateDir.set("$rootDir/src/main/resources/openapi-generator-templates")
    }

    register<GenerateTask>("generateKvkZoekenClient") {
        description = "Generates Java client code for the KVK Zoeken API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/kvk/zoeken-openapi.yaml")
        outputDir.set("$rootDir/src/generated/kvk/zoeken/java")
        modelPackage.set("nl.info.client.kvk.zoeken.model.generated")
    }

    register<GenerateTask>("generateKvkBasisProfielClient") {
        description = "Generates Java client code for the KVK Basisprofiel API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/kvk/basisprofiel-openapi.yaml")
        outputDir.set("$rootDir/src/generated/kvk/basisprofiel/java")
        modelPackage.set("nl.info.client.kvk.basisprofiel.model.generated")
    }

    register<GenerateTask>("generateKvkVestigingsProfielClient") {
        description = "Generates Java client code for the KVK Vestigingsprofiel API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/kvk/vestigingsprofiel-openapi.yaml")
        outputDir.set("$rootDir/src/generated/kvk/vestigingsprofiel/java")
        modelPackage.set("nl.info.client.kvk.vestigingsprofiel.model.generated")
    }

    register<GenerateTask>("generateBrpClient") {
        description = "Generates Java client code for the BRP API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/brp/brp-openapi.yaml")
        outputDir.set("$rootDir/src/generated/brp/java")
        modelPackage.set("nl.info.client.brp.model.generated")
    }

    register<GenerateTask>("generateBagClient") {
        description = "Generates Java client code for the BAG API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/bag/bag-openapi.yaml")
        outputDir.set("$rootDir/src/generated/bag/java")
        modelPackage.set("nl.info.client.bag.model.generated")
        // We need to use the `java8-localdatetime` date library for this client,
        // or else certain date time fields for this client cannot be deserialized.
        // This is because the BAG API uses the ISO 8601 standard for `date-time` fields, where a trailing time zone is optional,
        // instead of the more commonly used RFC 3339 extension, where a trailing time zone is required.
        // E.g., the BAG API uses `2024-01-01T00:00:00` instead of `2024-01-01T00:00:00Z` for `date-time` fields.
        // See: https://github.com/lvbag/BAG-API/blob/master/Getting%20started.md
        configOptions.put("dateLibrary", "java8-localdatetime")
    }

    register<GenerateTask>("generateKlantenClient") {
        description = "Generates Java client code for the Klanten API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/klanten/klantinteracties-openapi.yaml")
        outputDir.set("$rootDir/src/generated/klanten/java")
        modelPackage.set("nl.info.client.klanten.model.generated")
    }

    register<GenerateTask>("generateZgwBrcClient") {
        description = "Generates Java client code for the ZGW BRC API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/zgw/brc-openapi.yaml")
        outputDir.set("$rootDir/src/generated/zgw/brc/java")
        modelPackage.set("nl.info.client.zgw.brc.model.generated")
    }

    register<GenerateTask>("generateZgwDrcClient") {
        description = "Generates Java client code for the ZGW DRC API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/zgw/drc-openapi.yaml")
        outputDir.set("$rootDir/src/generated/zgw/drc/java")
        modelPackage.set("nl.info.client.zgw.drc.model.generated")
    }

    register<GenerateTask>("generateZgwZrcClient") {
        description = "Generates Java client code for the ZGW ZRC API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/zgw/zrc-openapi.yaml")
        outputDir.set("$rootDir/src/generated/zgw/zrc/java")
        modelPackage.set("nl.info.client.zgw.zrc.model.generated")
    }

    register<GenerateTask>("generateZgwZtcClient") {
        description = "Generates Java client code for the ZGW ZTC API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/zgw/ztc-openapi.yaml")
        outputDir.set("$rootDir/src/generated/zgw/ztc/java")
        modelPackage.set("nl.info.client.zgw.ztc.model.generated")
    }

    register<GenerateTask>("generateOrObjectsClient") {
        description = "Generates Java client code for the Objects API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/or/objects-openapi.yaml")
        outputDir.set("$rootDir/src/generated/or/objects/java")
        modelPackage.set("nl.info.client.or.objects.model.generated")
    }

    /**
     * Generates Java client code for the Platform Autorisatie Beheer Component (PABC) API.
     * When upgrading the PABC OpenAPI spec, you need to manually fix the following issues in the `pabc-openapi.json` file:
     * - Replace all occurrences of `"additionalProperties": { }` with: `"additionalProperties": false`.
     *   Also see: https://github.com/Platform-Autorisatie-Beheer-Component/PABC-API/issues/59
     */
    register<GenerateTask>("generatePabcClient") {
        description = "Generates Java client code for the Platform Autorisatie Beheer Component API"
        inputSpec.set("$rootDir/src/main/resources/api-specs/pabc/pabc-openapi.json")
        outputDir.set("$rootDir/src/generated/pabc/java")
        modelPackage.set("nl.info.client.pabc.model.generated")
    }

    register<GenerateTask>("generateNotificatiesConsumerModels") {
        description = "Generates the Java models of the consumer API of the ZGW Notificaties API, which ZAC implements"
        inputSpec.set("$rootDir/src/main/resources/api-specs/notificaties/consumer-openapi.yaml")
        outputDir.set("$rootDir/src/generated/notificaties/consumer/java")
        modelPackage.set("nl.info.client.notificaties.model.generated")
    }

    register("generateJavaClients") {
        description = "Generates Java client code for the various REST APIs"
        dependsOn(
            generateJsonSchema2Pojo,
            "generateKvkZoekenClient",
            "generateKvkBasisProfielClient",
            "generateKvkVestigingsProfielClient",
            "generateBrpClient",
            "generateBagClient",
            "generateKlantenClient",
            "generateZgwBrcClient",
            "generateZgwDrcClient",
            "generateZgwZrcClient",
            "generateZgwZtcClient",
            "generateOrObjectsClient",
            "generatePabcClient",
            "generateNotificatiesConsumerModels"
        )
    }

    getByName("npmInstall") {
        description = "Installs the frontend application dependencies"
        group = "build"
        inputs.file("$appPath/package.json")
        outputs.dir("$appPath/node_modules")
    }

    register<NpmTask>("npmRunLint") {
        description = "Runs the linter"
        group = "verification"
        dependsOn("npmInstall")
        dependsOn("generateOpenApiSpec")
        npmCommand.set(listOf("run", "lint"))

        val sentinelFile = layout.buildDirectory.file(".lint-sentinel").get().asFile

        inputs.files(fileTree("$appPath/src"))
        inputs.files(
            fileTree(appPath) {
                include("*.json", "*.js", "*.cjs")
            }
        )
        outputs.file(sentinelFile)

        doLast {
            sentinelFile.parentFile.mkdirs()
            sentinelFile.writeText(Instant.now().toString())
        }
    }

    register<NpmTask>("npmRunBuild") {
        description = "Builds the frontend application"
        group = "build"
        dependsOn("npmInstall")
        dependsOn("generateOpenApiSpec")
        dependsOn("npmRunLint")

        npmCommand.set(listOf("run", "build"))

        inputs.files(fileTree("$appPath/node_modules"))
        inputs.files(fileTree("$appPath/src"))
        inputs.files(fileTree("$appPath/fonts"))
        inputs.files(fileTree("$appPath/scripts"))
        outputs.files(fileTree("$appPath/dist/zaakafhandelcomponent"))
        outputs.files(fileTree("$appPath/src/generated/types"))
        outputs.cacheIf { true }
    }

    register<NpmTask>("npmRunTest") {
        description = "Runs the frontend test suite"
        group = "verification"
        dependsOn("npmRunBuild")

        npmCommand.set(listOf("run", "test"))

        inputs.files(fileTree("$appPath/node_modules"))
        inputs.files(fileTree("$appPath/src"))

        // directory used by the Jest reporter(s) that we have configured
        outputs.dir("$appPath/reports")
    }

    register<NpmTask>("npmRunTestCoverage") {
        description = "Generates the frontend test suite code coverage report"
        group = "verification"
        dependsOn("npmInstall")

        npmCommand.set(listOf("run", "test:report"))
        outputs.dir("$appPath/coverage")
    }

    register<Exec>("buildDockerImage") {
        description = "Builds the Docker image for the Zaakafhandelcomponent"
        group = "build"
        dependsOn("generateWildFlyBootableJar")

        inputs.file("Dockerfile")
        inputs.file("target/zaakafhandelcomponent.jar")

        workingDir(".")
        commandLine(
            "scripts/docker/build-docker-image.sh",
            "-v", versionNumber,
            "-b", branchName,
            "-c", commitHash,
            "-t", zacDockerImage
        )
    }

    register<Copy>("copyJacocoAgentForItest") {
        description = "Copies and renames the JaCoCo agent runtime JAR file for instrumentation during the integration tests"
        from(configurations.getByName("jacocoAgentJarForItest"))
        // simply rename the JaCoCo agent runtime JAR file name to strip away the version number
        rename {
            "org.jacoco.agent-runtime.jar"
        }
        into(layout.buildDirectory.dir("jacoco/itest/jacoco-agent"))
    }

    register<JacocoReport>("jacocoIntegrationTestReport") {
        dependsOn("itest")

        description = "Generates code coverage report for the integration tests"
        group = "verification"
        val resultFile = layout.buildDirectory.file("jacoco/itest/jacoco-report/jacoco-it.exec").orNull
        inputs.files(resultFile)
        executionData.setFrom(resultFile)
        // tell JaCoCo to report on our code base
        sourceSets(sourceSets["main"])
        reports {
            xml.required = true
            html.required = false
        }
        // do not use the Gradle build cache for this task
        outputs.cacheIf { false }
        outputs.dir(layout.buildDirectory.dir("reports/jacoco/jacocoIntegrationTestReport"))
    }

    register<Jar>("logFilterJar") {
        description = "Assembles the JAR with the ZAC logging filter"
        group = "build"
        archiveFileName = "zac-log-filter.jar"
        destinationDirectory = layout.buildDirectory.dir("libs")
        from(logFilter.output)
    }

    register<Sync>("assembleLogFilterWildFlyModule") {
        description = "Assembles the WildFly module with the ZAC logging filter, which the WildFly server build adds to the server"
        group = "build"
        into(wildflyExtraServerContent.map { it.dir("modules/nl/info/zac/logfilter/main") })
        from(named<Jar>("logFilterJar"))
        from(configurations.named("logFilterRuntimeClasspath")) {
            include("kotlin-stdlib-*.jar")
            rename("kotlin-stdlib-.*\\.jar", "kotlin-stdlib.jar")
        }
        from(layout.projectDirectory.file("src/logFilter/module/module.xml"))
    }

    register<Maven>("generateWildFlyBootableJar") {
        description = "Generates a WildFly bootable JAR"
        group = "build"
        dependsOn("war", "assembleLogFilterWildFlyModule")
        // Gradle already tracks the relevant inputs (WAR, pom.xml, wildfly/*.cli) and only re-runs
        // this task when one of them changes. Without this flag, the wildfly-maven-plugin would still
        // silently skip provisioning a new server whenever 'target/server' already exists from a
        // previous run, leaving Gradle's invalidation decision without effect.
        execGoal("wildfly:package", "-Dwildfly.provisioning.overwrite-provisioned-server=true")

        val wildflyResources = srcResources.dir("wildfly")
        inputs.files(wildflyResources.asFileTree)
        inputs.file(layout.buildDirectory.file("libs/zaakafhandelcomponent.war"))
        inputs.dir(wildflyExtraServerContent)
        inputs.file(layout.projectDirectory.file("pom.xml"))
        inputs.file(wildflyResources.file("configure-wildfly.cli"))
        inputs.file(wildflyResources.file("deploy-zaakafhandelcomponent.cli"))
        outputs.dir(layout.projectDirectory.dir("target"))
    }

    register<Exec>("generateZacApiDocs") {
        description = "Generate ZAC HTML API documentation from OpenAPI spec."
        dependsOn("generateOpenApiSpec")
        group = DOCUMENTATION_GROUP
        commandLine(
            "npx",
            "@redocly/cli",
            "build-docs",
            file("$rootDir/build/generated/openapi/META-INF/openapi/openapi.json"),
            "-o",
            file("build/generated/zac-api-docs/index.html")
        )
        outputs.cacheIf { false }
    }

    register<Maven>("cleanMaven") {
        description = "Deletes the Maven build output"
        group = "build"
        execGoal("clean")
    }

    getByName("dependencyCheckAnalyze") {
        // Never cache
    }
}

// CycloneDX SBOM of the dependencies that ZAC ships, for the 'License Check' workflow (ADR 0032).
// These are the configurations of the WAR, its WildFly-provided dependencies and the WildFly logging filter module.
tasks.named<CyclonedxDirectTask>("cyclonedxDirectBom") {
    projectType = Component.Type.APPLICATION
    includeConfigs = listOf("runtimeClasspath", "warLib", "logFilterRuntimeClasspath")
    failOnUnresolvedDependencies = true
}

// OWASP Dependency Check configuration
// This plugin scans all dependencies for known vulnerabilities
dependencyCheck {
    // Set explicit scan configurations because by default it will scan all configurations, including all test configurations
    scanConfigurations = listOf(
        "compileClasspath",
        "providedCompile",
        "providedRuntime",
        "runtimeClasspath",
        "warLib"
    )

    // Configure output formats - generates HTML, JSON, and SARIF reports
    formats = listOf("HTML", "JSON", "SARIF")

    // Pin the report output directory to `build/reports`. The dependency-check
    // plugin otherwise writes into a `build/reports/dependency-check/`
    // subdirectory, which the security scan workflow does not look in, causing
    // the generated SARIF/JSON reports to be silently ignored.
    outputDirectory = layout.buildDirectory.dir("reports")

    // The CI workflow runs `dependencyCheckUpdate` as a dedicated, cached step
    // before scanning, so the analysis tasks must not trigger their own NVD
    // download. Without this, `dependencyCheckAnalyze` re-downloads from the
    // (heavily rate-limited) NVD API, wasting its time budget and writing the
    // data directory while it is being cached. Note: when running the scan
    // locally, run `./gradlew dependencyCheckUpdate` once first to populate the
    // database.
    autoUpdate = false

    // Set severity threshold - only report HIGH and CRITICAL vulnerabilities
    failBuildOnCVSS = 7.0f

    // Configure data directory (for caching in CI)
    data.directory = "${System.getProperty("user.home")}/.gradle/dependency-check-data"

    suppressionFile = "config/owasp-suppression.xml"

    // Configure analyzers - disable some that might not be relevant
    analyzers {
        // Disable OSS Index analyzer to avoid rate limiting issues
        // NVD database provides comprehensive vulnerability coverage
        ossIndex { enabled = false }

        // Enable/disable specific analyzers
        assemblyEnabled = false // .NET assemblies
        nuspecEnabled = false // NuGet packages
        cocoapodsEnabled = false // iOS CocoaPods
        swiftEnabled = false // Swift packages
        bundleAuditEnabled = false // Ruby Bundle Audit
        pyDistributionEnabled = false // Python distributions
        pyPackageEnabled = false // Python packages
        composerEnabled = false // PHP Composer
        // Node.js analyzers - enabled for defense-in-depth alongside npm audit
        nodePackage { enabled = true } // Node.js dependency analyzer
        nodeAudit {
            enabled = true // Node Audit analyzer for package-lock.json/yarn.lock
            useCache = true // Cache audit results for performance
            skipDevDependencies = true // Skip devDependencies to focus on production
            yarnEnabled = true // Enable Yarn audit analyzer
            pnpmEnabled = true // Enable PNPM audit analyzer
        }
        retirejs {
            enabled = true // RetireJS analyzer for JavaScript vulnerabilities
            filterNonVulnerable = true // Remove non-vulnerable JS from reports
        }

        // Keep enabled for Java/Kotlin ecosystem
        jarEnabled = true // JAR files
        centralEnabled = true // Maven Central

        // Keep OS package analyzers disabled unless needed
        autoconfEnabled = false
        cmakeEnabled = false
    }

    // Configure NVD API settings (optional - improves performance)
    val nvdApiKey = System.getenv("NVD_API_KEY")
        ?.takeIf(String::isNotBlank)
        ?: project.findProperty("nvdApiKey")?.toString()?.takeIf(String::isNotBlank)
    nvd {
        apiKey = nvdApiKey
        // With an API key NVD allows 50 req/30s so 2s delay is safe;
        // without a key the free-tier limit requires 16s between calls.
        delay = if (nvdApiKey != null) 2000 else 16000
        // Consider cached NVD data valid for 24h so daily CI runs reuse the
        // restored cache instead of re-validating against the NVD API every run
        // (the plugin default is 4h).
        validForHours = 24
    }
}

abstract class Maven : Exec() {
    // Simple function to invoke a maven goal, dependent on the os, with optional arguments
    fun execGoal(goal: String, vararg args: String) = commandLine(
        if (System.getProperty("os.name").lowercase(Locale.ROOT).contains("windows")) {
            "./mvnw.cmd"
        } else {
            "./mvnw"
        },
        goal,
        *args
    )
}

// Reads the WildFly version pinned in pom.xml's <wildfly.version> property, so that version does
// not need to be duplicated anywhere in the Gradle build.
fun readWildFlyVersion(pomFile: File): String {
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(pomFile)
    val wildflyVersionNodes = document.getElementsByTagName("wildfly.version")
    check(wildflyVersionNodes.length > 0) { "Could not find a <wildfly.version> property in ${pomFile.path}" }
    return wildflyVersionNodes.item(0).textContent.trim()
}

// Reads a dependency version pinned in a package.json file, so that version does not need to be
// duplicated anywhere in the Gradle build.
fun readPackageJsonDependencyVersion(packageJsonFile: File, dependencyName: String): String {
    val packageJson = JsonSlurper().parse(packageJsonFile) as Map<*, *>
    return listOf("dependencies", "devDependencies")
        .firstNotNullOfOrNull { (packageJson[it] as? Map<*, *>)?.get(dependencyName) as? String }
        ?: error("Could not find dependency '$dependencyName' in ${packageJsonFile.path}")
}

