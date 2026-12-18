package com.plcoding.cardiganapp.convention

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Writes a copy of [spec] without any `enum` keyword, so the generator types every enum as `String`
 * and the app survives enum values the backend adds later.
 */
@CacheableTask
abstract class PrepareOpenApiSpecTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val spec: RegularFileProperty

    @get:OutputFile
    abstract val preparedSpec: RegularFileProperty

    @TaskAction
    fun prepare() {
        val parsed = JsonSlurper().parse(spec.get().asFile, Charsets.UTF_8.name())
        preparedSpec.get().asFile.writeText(
            JsonOutput.prettyPrint(JsonOutput.toJson(withoutEnums(parsed))),
            Charsets.UTF_8,
        )
    }
}

/**
 * [json] without `enum` keywords. Only a key named `enum` holding a list is the keyword; a property or
 * schema named `enum` maps to an object and stays.
 */
internal fun withoutEnums(json: Any?): Any? =
    when (json) {
        is Map<*, *> -> {
            json
                .filterNot { (key, value) -> key == ENUM_KEYWORD && value is List<*> }
                .mapValues { (_, value) -> withoutEnums(value) }
        }

        is List<*> -> {
            json.map(::withoutEnums)
        }

        else -> {
            json
        }
    }

private const val ENUM_KEYWORD = "enum"
