package com.chuckerteam.chucker.internal.support

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class JsonEntry(
    val path: String,
    val value: String,
    val valueType: JsonValueType,
    val depth: Int,
    /** Non-null for OBJECT / ARRAY entries: the raw JSON string of that sub-block. */
    val rawJsonValue: String? = null,
) {
    /** True when the last path segment is a named key (not an array index like [0]). */
    val isKeyRenameable: Boolean
        get() = path.isNotEmpty() && !path.contains(Regex("\\[\\d+\\]$"))
}

internal enum class JsonValueType { STRING, NUMBER, BOOLEAN, NULL, OBJECT, ARRAY }

internal object JsonBodyHelper {

    fun isValidJson(json: String): Boolean =
        try { JSONObject(json); true } catch (e: JSONException) {
            try { JSONArray(json); true } catch (e2: JSONException) { false }
        }

    fun rootIsArray(json: String): Boolean =
        try { JSONObject(json); false } catch (e: JSONException) {
            try { JSONArray(json); true } catch (e2: JSONException) { false }
        }

    fun flatten(json: String): List<JsonEntry> =
        try {
            flattenObject(JSONObject(json), prefix = "", depth = 0)
        } catch (e: JSONException) {
            try {
                flattenArray(JSONArray(json), prefix = "", depth = 0)
            } catch (e2: JSONException) {
                emptyList()
            }
        }

    /**
     * Replaces the value at [path] in [json] with [newRawValue].
     * [newRawValue] can be a primitive, a JSON-quoted string, or a raw JSON object/array.
     * Empty [path] replaces the entire root.
     */
    fun updateValue(json: String, path: String, newRawValue: String): String {
        if (path.isEmpty()) {
            return try { JSONObject(newRawValue).toString() } catch (e: JSONException) {
                try { JSONArray(newRawValue).toString() } catch (e2: JSONException) { json }
            }
        }
        val segments = parsePath(path)
        return try {
            val root = JSONObject(json)
            setAtObject(root, segments, newRawValue)
            root.toString()
        } catch (e: JSONException) {
            try {
                val root = JSONArray(json)
                setAtArray(root, segments, newRawValue)
                root.toString()
            } catch (e2: JSONException) {
                json
            }
        }
    }

    /** Adds [key]=[rawValue] to the object located at [path] (empty = root object). */
    fun addToObject(json: String, path: String, key: String, rawValue: String): String =
        try {
            val root = JSONObject(json)
            val target = if (path.isEmpty()) root else getAtPath(root, parsePath(path)) as? JSONObject ?: return json
            target.put(key, parseTypedValue(rawValue))
            root.toString()
        } catch (e: JSONException) { json }

    /**
     * Duplicates the node at [path] inside its parent:
     * - Object key → inserts a copy with a unique key name ({key}_copy, _copy2, …)
     * - Array item → appends a deep copy at the end of the parent array
     */
    fun duplicateNode(json: String, path: String): String {
        val segments = parsePath(path)
        if (segments.isEmpty()) return json
        val lastSegment = segments.last()
        val parentSegments = segments.dropLast(1)
        return try {
            val root = JSONObject(json)
            val parent = if (parentSegments.isEmpty()) root
                         else getAtPath(root, parentSegments) ?: return json
            applyDuplicate(parent, lastSegment)
            root.toString()
        } catch (e: JSONException) {
            try {
                val root = JSONArray(json)
                if (parentSegments.isEmpty()) { applyDuplicate(root, lastSegment); root.toString() }
                else json
            } catch (e2: JSONException) { json }
        }
    }

    /**
     * Renames the last key segment of [path] to [newKey].
     * Has no effect when [path] ends with an array index.
     */
    fun renameKey(json: String, path: String, newKey: String): String {
        if (newKey.isBlank()) return json
        val lastDot = path.lastIndexOf('.')
        val parentPath = if (lastDot >= 0) path.substring(0, lastDot) else ""
        val oldKey = if (lastDot >= 0) path.substring(lastDot + 1) else path
        if (oldKey.startsWith("[")) return json
        return try {
            val root = JSONObject(json)
            val parent = if (parentPath.isEmpty()) root
                         else getAtPath(root, parsePath(parentPath)) as? JSONObject ?: return json
            val value = parent.opt(oldKey) ?: return json
            parent.remove(oldKey)
            parent.put(newKey, value)
            root.toString()
        } catch (e: JSONException) { json }
    }

    /**
     * Removes the node at [path] from [json].
     * Handles root-level keys, nested keys, and array items.
     */
    fun deleteNode(json: String, path: String): String {
        val segments = parsePath(path)
        if (segments.isEmpty()) return json
        // Root is an array
        if (json.trimStart().startsWith("[")) {
            return try {
                val root = JSONArray(json)
                if (segments.size == 1 && segments[0].startsWith("[")) {
                    val index = segments[0].removeSurrounding("[", "]").toIntOrNull() ?: return json
                    root.remove(index)
                    root.toString()
                } else json
            } catch (e: JSONException) { json }
        }
        return try {
            val root = JSONObject(json)
            if (segments.size == 1) {
                root.remove(segments[0])
                return root.toString()
            }
            val parent = getAtPath(root, segments.dropLast(1)) ?: return json
            val last = segments.last()
            when (parent) {
                is JSONObject -> parent.remove(last)
                is JSONArray -> {
                    val index = last.removeSurrounding("[", "]").toIntOrNull() ?: return json
                    parent.remove(index)
                }
            }
            root.toString()
        } catch (e: JSONException) { json }
    }

    /** Appends [rawValue] to the array located at [path] (empty = root array). */
    fun addToArray(json: String, path: String, rawValue: String): String =
        try {
            if (path.isEmpty()) {
                val root = JSONArray(json)
                root.put(parseTypedValue(rawValue))
                root.toString()
            } else {
                val root = JSONObject(json)
                val target = getAtPath(root, parsePath(path)) as? JSONArray ?: return json
                target.put(parseTypedValue(rawValue))
                root.toString()
            }
        } catch (e: JSONException) { json }

    // ── Private helpers ──────────────────────────────────────────────────────────

    private fun flattenObject(obj: JSONObject, prefix: String, depth: Int): List<JsonEntry> =
        buildList {
            obj.keys().forEach { key ->
                val path = if (prefix.isEmpty()) key else "$prefix.$key"
                when (val value = obj.get(key)) {
                    is JSONObject -> {
                        add(JsonEntry(path, "{${value.length()} keys}", JsonValueType.OBJECT, depth, value.toString()))
                        addAll(flattenObject(value, path, depth + 1))
                    }
                    is JSONArray -> {
                        add(JsonEntry(path, "[${value.length()} items]", JsonValueType.ARRAY, depth, value.toString()))
                        addAll(flattenArray(value, path, depth + 1))
                    }
                    else -> add(JsonEntry(path, value.toString(), typeOf(value), depth, null))
                }
            }
        }

    private fun flattenArray(arr: JSONArray, prefix: String, depth: Int): List<JsonEntry> =
        buildList {
            for (i in 0 until arr.length()) {
                val path = "$prefix[$i]"
                when (val value = arr.get(i)) {
                    is JSONObject -> {
                        add(JsonEntry(path, "{${value.length()} keys}", JsonValueType.OBJECT, depth, value.toString()))
                        addAll(flattenObject(value, path, depth + 1))
                    }
                    is JSONArray -> {
                        add(JsonEntry(path, "[${value.length()} items]", JsonValueType.ARRAY, depth, value.toString()))
                        addAll(flattenArray(value, path, depth + 1))
                    }
                    else -> add(JsonEntry(path, value.toString(), typeOf(value), depth, null))
                }
            }
        }

    /** Parses "foo.bar[0].baz" → ["foo", "bar", "[0]", "baz"] */
    private fun parsePath(path: String): List<String> =
        Regex("([^.\\[]+)|(\\[\\d+\\])").findAll(path).map { it.value }.toList()

    private fun setAtObject(obj: JSONObject, segments: List<String>, value: String) {
        if (segments.isEmpty()) return
        val key = segments[0]
        if (segments.size == 1) { obj.put(key, parseTypedValue(value)); return }
        when (val child = obj.opt(key)) {
            is JSONObject -> setAtObject(child, segments.drop(1), value)
            is JSONArray -> setAtArray(child, segments.drop(1), value)
        }
    }

    private fun setAtArray(arr: JSONArray, segments: List<String>, value: String) {
        if (segments.isEmpty()) return
        val index = segments[0].removeSurrounding("[", "]").toIntOrNull() ?: return
        if (segments.size == 1) { arr.put(index, parseTypedValue(value)); return }
        when (val child = arr.opt(index)) {
            is JSONObject -> setAtObject(child, segments.drop(1), value)
            is JSONArray -> setAtArray(child, segments.drop(1), value)
        }
    }

    /** Returns the live mutable reference at [segments] depth inside [root]. */
    private fun getAtPath(root: JSONObject, segments: List<String>): Any? {
        var current: Any = root
        for (segment in segments) {
            current = if (segment.startsWith("[")) {
                val i = segment.removeSurrounding("[", "]").toIntOrNull() ?: return null
                (current as? JSONArray)?.opt(i) ?: return null
            } else {
                (current as? JSONObject)?.opt(segment) ?: return null
            }
        }
        return current
    }

    /** Converts a raw text input back to the most appropriate JSON type. */
    private fun parseTypedValue(raw: String): Any =
        when {
            raw == "null" -> JSONObject.NULL
            raw == "true" -> true
            raw == "false" -> false
            raw.toLongOrNull() != null -> raw.toLong()
            raw.toDoubleOrNull() != null -> raw.toDouble()
            raw.trimStart().startsWith("{") -> try { JSONObject(raw) } catch (e: JSONException) { raw }
            raw.trimStart().startsWith("[") -> try { JSONArray(raw) } catch (e: JSONException) { raw }
            raw.startsWith("\"") && raw.endsWith("\"") && raw.length >= 2 ->
                raw.substring(1, raw.length - 1)
            else -> raw
        }

    private fun applyDuplicate(parent: Any, lastSegment: String) {
        when {
            lastSegment.startsWith("[") && parent is JSONArray -> {
                val index = lastSegment.removeSurrounding("[", "]").toIntOrNull() ?: return
                val value = parent.opt(index) ?: return
                // Shift items after the index right by one, then insert copy at index+1
                val length = parent.length()
                for (i in length downTo index + 2) {
                    parent.put(i, parent.get(i - 1))
                }
                parent.put(index + 1, deepCopy(value))
            }
            parent is JSONObject -> {
                val value = parent.opt(lastSegment) ?: return
                val copyKey = uniqueKey(parent, lastSegment)
                // Rebuild object preserving insertion order, placing copy right after original key
                val entries = parent.keys().asSequence().map { k -> k to parent.get(k) }.toList()
                entries.forEach { (k, _) -> parent.remove(k) }
                entries.forEach { (k, v) ->
                    parent.put(k, v)
                    if (k == lastSegment) parent.put(copyKey, deepCopy(value))
                }
            }
        }
    }

    private fun uniqueKey(obj: JSONObject, base: String): String {
        var candidate = "${base}_copy"
        var counter = 2
        while (obj.has(candidate)) { candidate = "${base}_copy$counter"; counter++ }
        return candidate
    }

    private fun deepCopy(value: Any): Any = when (value) {
        is JSONObject -> JSONObject(value.toString())
        is JSONArray -> JSONArray(value.toString())
        else -> value
    }

    private fun typeOf(value: Any?): JsonValueType =
        when (value) {
            is Boolean -> JsonValueType.BOOLEAN
            is Number -> JsonValueType.NUMBER
            JSONObject.NULL, null -> JsonValueType.NULL
            else -> JsonValueType.STRING
        }
}
