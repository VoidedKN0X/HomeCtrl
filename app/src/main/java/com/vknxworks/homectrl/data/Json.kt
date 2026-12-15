package com.vknxworks.homectrl.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Small helpers that make Home Assistant's JSON as easy to read as serde_json's `Value` in HomeCtrl for Linux:
 * `v["a"]["b"].str` never throws, a missing key is [JsonNull].
 */
val JsonFormat = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

operator fun JsonElement?.get(key: String): JsonElement = (this as? JsonObject)?.get(key) ?: JsonNull
operator fun JsonElement?.get(i: Int): JsonElement = (this as? JsonArray)?.getOrNull(i) ?: JsonNull

/** The string, when it is one (not a number or a boolean). */
val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
/** A string, number or boolean as text. */
val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
val JsonElement?.num: Double? get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
val JsonElement?.long: Long? get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
val JsonElement?.bool: Boolean? get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
val JsonElement?.obj: JsonObject? get() = this as? JsonObject
val JsonElement?.arr: JsonArray? get() = this as? JsonArray
val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()
val JsonElement?.isNull: Boolean get() = this == null || this is JsonNull
val JsonElement?.isNumber: Boolean get() = this is JsonPrimitive && !this.isString && this !is JsonNull && this.doubleOrNull != null
val JsonElement?.isString: Boolean get() = this is JsonPrimitive && this.isString
val JsonElement?.strings: List<String> get() = list.mapNotNull { it.str }

/** A JSON value from a Kotlin one: maps, lists, strings, numbers, booleans, null and JSON elements. */
fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
    is Iterable<*> -> JsonArray(v.map { toJson(it) })
    is Array<*> -> JsonArray(v.map { toJson(it) })
    else -> JsonPrimitive(v.toString())
}

/** `jo("type" to "tile", "entity" to id)`. */
fun jo(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.associate { (k, v) -> k to toJson(v) })

fun ja(vararg items: Any?): JsonArray = JsonArray(items.map { toJson(it) })

/** A copy of [this] object with [key] set (or removed for null). */
fun JsonElement.with(key: String, value: Any?): JsonObject {
    val m = (this as? JsonObject)?.toMutableMap() ?: mutableMapOf()
    if (value == null) m.remove(key) else m[key] = toJson(value)
    return JsonObject(m)
}

fun parseJson(text: String): JsonElement? = runCatching { JsonFormat.parseToJsonElement(text) }.getOrNull()
