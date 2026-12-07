package com.legumlex.client.data.api

/**
 * A JSON object from Gson's loose answer, checked rather than cast: a Map with its String keys kept (Gson's keys are always
 * Strings), or null for anything that is not an object. Replaces `as? Map<String, Any?>`, an unchecked cast the compiler warns on.
 */
fun Any?.jsonObject(): Map<String, Any?>? =
    (this as? Map<*, *>)?.let { m -> buildMap(m.size) { m.forEach { (k, v) -> if (k is String) put(k, v) } } }
