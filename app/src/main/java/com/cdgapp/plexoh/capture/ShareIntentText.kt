package com.cdgapp.plexoh.capture

/**
 * Bounds text received from exported Android share activities before concatenation,
 * deduplication, URL extraction, or persistence.
 */
internal object ShareIntentText {
    const val MAX_SHARED_TEXT_CHARS = 32_000
    const val MAX_TITLE_HINT_CHARS = 200
    private const val MAX_ACTION_CHARS = 64
    private const val MAX_DATA_CHARS = 2_048

    fun bound(value: CharSequence?): String = value?.toString()?.take(MAX_SHARED_TEXT_CHARS).orEmpty()

    fun combine(vararg values: CharSequence?): String =
        values.joinToString(separator = "\n") { bound(it) }
            .take(MAX_SHARED_TEXT_CHARS)
            .trim()

    fun key(
        action: String?,
        data: String?,
        vararg values: CharSequence?
    ): String = buildString {
        append(action.orEmpty().take(MAX_ACTION_CHARS))
        append('|')
        append(data.orEmpty().take(MAX_DATA_CHARS))
        values.forEach { value ->
            append('|')
            append(bound(value))
        }
    }.take(MAX_SHARED_TEXT_CHARS + MAX_DATA_CHARS + MAX_ACTION_CHARS + values.size * (MAX_SHARED_TEXT_CHARS + 1))
}
