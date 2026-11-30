// The API client, generated from the server's spec. Never hand-edit the
// output: change the spec (in ../Server), run `make spec-sync`, rebuild.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.openapi.generator)
}

kotlin { jvmToolchain(17) }

val generatedDir = layout.buildDirectory.dir("generated/openapi")

openApiGenerate {
    generatorName.set("kotlin")
    inputSpec.set(file("spec/openapi.yaml").absolutePath)
    outputDir.set(generatedDir.get().asFile.absolutePath)
    packageName.set("com.corelearnly.brain.api")
    apiPackage.set("com.corelearnly.brain.api.apis")
    modelPackage.set("com.corelearnly.brain.api.models")
    library.set("jvm-retrofit2")
    configOptions.set(
        mapOf(
            "serializationLibrary" to "kotlinx_serialization",
            "useCoroutines" to "true",
            "dateLibrary" to "string",
            "enumPropertyNaming" to "camelCase",
            "sourceFolder" to "src/main/kotlin",
            "omitGradleWrapper" to "true",
        ),
    )
    typeMappings.set(mapOf("number" to "kotlin.Double", "decimal" to "kotlin.Double", "UUID" to "kotlin.String", "URI" to "kotlin.String"))
    importMappings.set(mapOf("UUID" to "kotlin.String", "URI" to "kotlin.String"))
    ignoreFileOverride.set(file("openapi-generator-ignore").absolutePath)
    cleanupOutput.set(true)
    globalProperties.set(mapOf("models" to "", "apis" to "", "supportingFiles" to "", "modelDocs" to "false", "apiDocs" to "false", "modelTests" to "false", "apiTests" to "false"))
}

sourceSets.main {
    kotlin.srcDir(generatedDir.map { it.dir("src/main/kotlin") })
}
tasks.named("compileKotlin") { dependsOn("openApiGenerate") }

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.retrofit)
    api(libs.okhttp)
}
