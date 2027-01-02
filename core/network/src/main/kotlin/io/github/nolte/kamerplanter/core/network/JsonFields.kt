package io.github.nolte.kamerplanter.core.network

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Lenient reads for answers taken as raw JSON: a field that is missing, null or of another
// type is simply absent, so an instance older or newer than this build costs a detail and
// never the whole answer.

internal fun JsonObject.textOrNull(name: String): String? =
    (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

internal fun JsonObject.intOrNull(name: String): Int? =
    (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()

internal fun JsonObject.isTrue(name: String): Boolean =
    (this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.content == "true"
