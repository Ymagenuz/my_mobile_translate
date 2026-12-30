package com.ymagenuz.snipdotranslate.core

/** What belongs to a model rather than to its service, so it changes with the model. */
data class ModelOptions(val supportsVision: Boolean, val disableThinking: Boolean, val routing: ProviderRouting)

/**
 * The options chosen for each OpenRouter model while its settings are open. Another model may
 * not read images or be served by the same providers, so each has its own, and going back to
 * one brings back what was chosen for it.
 */
class ModelChoices {
    private val routings = mutableMapOf<String, ProviderRouting>()
    private val switches = mutableMapOf<String, Pair<Boolean, Boolean>>()

    // A newly chosen model whose image and thinking options wait for its details.
    private var due: String? = null

    /** The options for the model [to], after leaving [from] with [current]. */
    fun change(from: String, to: String, current: ModelOptions): ModelOptions {
        val left = from.trim()
        val chosen = to.trim()
        if (left == chosen) return current
        routings[left] = current.routing
        // While they wait, a model only borrows these from the one before it.
        if (due != left) switches[left] = current.supportsVision to current.disableThinking
        val known = switches[chosen]
        due = chosen.takeIf { known == null }
        return ModelOptions(
            supportsVision = known?.first ?: current.supportsVision,
            disableThinking = known?.second ?: current.disableThinking,
            routing = routings[chosen] ?: defaultRouting(OPENROUTER_API_PROVIDER, chosen),
        )
    }

    /** Sets a newly chosen model's image and thinking options from its details, once. */
    fun apply(details: ModelDetails, current: ModelOptions): ModelOptions {
        if (due != details.model) return current
        due = null
        return current.copy(
            supportsVision = details.readsImages,
            disableThinking = if (details.thinks == null) current.disableThinking else details.canSkipThinking,
        )
    }
}
