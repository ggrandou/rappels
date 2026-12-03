package net.grandou.rappels.recognize

import kotlin.math.exp

/** An icon the picture looks like, with the probability the model gives it (0–1). */
data class IconGuess(val key: String, val score: Float)

object IconScores {
    /** Below this, a guess is not even offered. */
    const val OFFERED = 0.15f
    /** From this, a guess is chosen in advance. */
    const val LIKELY = 0.45f

    /**
     * [seen] added to the [known] icons: each appears once, with its best score. Known ones keep their place, so
     * that nothing moves under the finger; new ones go to the end.
     */
    fun gather(known: List<IconGuess>, seen: List<IconGuess>): List<IconGuess> {
        val scores = LinkedHashMap<String, Float>()
        (known + seen).forEach { scores[it.key] = maxOf(it.score, scores[it.key] ?: 0f) }
        return scores.map { IconGuess(it.key, it.value) }
    }

    /**
     * Probabilities of the icons from the image embedding and one text embedding per prompt ([prompts] holds
     * them one after the other). Prompts of a same icon add up; those labelled "" stand for "nothing known"
     * and take their share without being returned. Best first, at most 3.
     */
    fun rank(image: FloatArray, prompts: FloatArray, labels: List<String>, scale: Float): List<IconGuess> {
        val size = image.size
        require(prompts.size == labels.size * size) { "Embeddings do not match the labels" }
        val logits = FloatArray(labels.size) { i ->
            var dot = 0f
            for (j in 0 until size) dot += image[j] * prompts[i * size + j]
            dot * scale
        }
        val max = logits.maxOrNull() ?: return emptyList()
        val weights = logits.map { exp(it - max) }
        val total = weights.sum()
        val byKey = HashMap<String, Float>()
        labels.forEachIndexed { i, key -> byKey[key] = (byKey[key] ?: 0f) + weights[i] / total }
        return byKey.filter { (key, score) -> key.isNotEmpty() && score >= OFFERED }
            .map { IconGuess(it.key, it.value) }.sortedByDescending { it.score }.take(3)
    }
}
