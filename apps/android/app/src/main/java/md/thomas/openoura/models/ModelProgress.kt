package md.thomas.openoura.models

/**
 * One structured progress event from [ModelPipeline]. The pipeline knows which
 * model owns every stretch of its run, so it tags each progress emission with a
 * [model] id ("sleep", "activity", "illness", "cva", or null for pipeline
 * overhead phases like the initial read). [done]/[total] carry a phase
 * fraction when one exists (e.g. "detecting activity · day 34/108"); -1 means
 * unknown, and the UI then estimates from the recorded per-model average
 * instead of inventing a percentage.
 */
data class ModelProgress(
    val model: String?,
    val done: Int = -1,
    val total: Int = -1,
    val label: String,
)
