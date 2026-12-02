package com.jorgepineda.blind_assistant.feedback

import com.jorgepineda.blind_assistant.ml.DetectionResult


enum class SpatialZone(val phrase: String, val shortLabel: String) {
    LEFT("a la izquierda", "IZQ"),
    CENTER("al frente", "FRENTE"),
    RIGHT("a la derecha", "DER")
}

enum class ProximityLevel(val phrase: String) {
    VERY_CLOSE("muy cerca"),
    NEAR("cerca"),
    FAR("lejos")
}

/**
 * Represents a validated obstacle, translated to Spanish, spatial zone and distance
 */
data class FilteredObstacle(
    val detection: DetectionResult,
    val spanishName: String,
    val zone: SpatialZone,
    val proximity: ProximityLevel,
    val distanceMeters: Float,
    val priorityScore: Float
)

/**
 * Filtered layer between IA and Multisensorial feedback
 * -Whitelist useful obstacles, COCO labels translation, temporal persistency
 */
class ObstacleFilter(
    private val minConfidence: Float = 0.55f,
    private val requiredConsecutiveFrames: Int = 3
) {
    private val obstacleWhiteList: Map<String, String> = mapOf(
        "person" to "persona",
        "bicycle" to "bicicleta",
        "car" to "auto",
        "motorcycle" to "motocicleta",
        "bus" to "autobús",
        "truck" to "camión",
        "traffic light" to "semáforo",
        "fire hydrant" to "hidrante",
        "stop sign" to "señal de alto",
        "bench" to "banca",
        "dog" to "perro",
        "umbrella" to "paraguas",
        "chair" to "silla",
        "couch" to "sillón",
        "potted plant" to "maceta",
        "bed" to "cama",
        "dining table" to "mesa",
        "laptop" to "computadora",
        "bottle" to "botella",
        "door" to "puerta"
    )

    //Average real height in meters for pinhole model
    private val realHeightMeters: Map<String, Float> = mapOf(
        "person" to 1.70f,
        "bicycle" to 1.10f,
        "car" to 1.50f,
        "motorcycle" to 1.15f,
        "bus" to 3.00f,
        "truck" to 2.80f,
        "traffic light" to 2.80f,
        "fire hydrant" to 0.85f,
        "stop sign" to 2.00f,
        "bench" to 0.85f,
        "dog" to 0.55f,
        "umbrella" to 1.00f,
        "chair" to 0.85f,
        "couch" to 0.90f,
        "potted plant" to 0.60f,
        "bed" to 0.70f,
        "dining table" to 0.75f,
        "laptop" to 0.35f,
        "bottle" to 0.25f,
        "door" to 2.10f
    )

    //Count consecutive frames for each label
    private val consecutiveCounts = mutableMapOf<String, Int>()

    /**
     * Filters YOLO detections and returns only stable obstacles
     * ordered by size (bigger/closer first)
     */
    fun filter(rawDetections: List<DetectionResult>): List<FilteredObstacle> {
        //1. Whitelist and minimum confidence
        val candidates = rawDetections.filter { det ->
            det.confidence >= minConfidence && obstacleWhiteList.containsKey(det.label)
        }

        val labelsSeenThisFrame = candidates.map { it.label }.toSet()

        //2. Temporal counters, sum seen ones and restart missing ones
        val iterator = consecutiveCounts.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in labelsSeenThisFrame) {
                iterator.remove()
            }
        }
        for (label in labelsSeenThisFrame) {
            consecutiveCounts[label] = (consecutiveCounts[label] ?: 0) + 1
        }

        //3. Keep only if N continuous frames are reached
        return candidates
            .filter { (consecutiveCounts[it.label] ?: 0) >= requiredConsecutiveFrames }
            .map { det -> buildFilteredObstacle(det) }
            // Closer and upfront first
            .sortedByDescending { it.priorityScore }
    }

    private fun buildFilteredObstacle(det: DetectionResult): FilteredObstacle {
        val centerX = (det.left + det.right) / 2f
        val boxHeight = (det.bottom - det.top).coerceAtLeast(0.05f)

        val zone = when {
            centerX < 0.30f -> SpatialZone.LEFT
            centerX > 0.70f -> SpatialZone.RIGHT
            else -> SpatialZone.CENTER
        }

        //Approximated focal factor for common mobile vertical POV (~60°)
        val realHeight = realHeightMeters[det.label] ?: 1.0f
        val distanceMeters = ((realHeight * 0.60f) / boxHeight).coerceIn(0.3f, 15.0f)

        val proximity = when {
            distanceMeters < 1.5f || boxHeight >= 0.65f -> ProximityLevel.VERY_CLOSE
            distanceMeters < 3.5f || boxHeight >= 0.35f -> ProximityLevel.NEAR
            else -> ProximityLevel.FAR
        }

        //Greater score if closer, 1.5x if its ahead
        val centerMultiplier = if (zone == SpatialZone.CENTER) 1.5f else 1.0f
        val priorityScore = (10f / distanceMeters) * centerMultiplier

        return FilteredObstacle(
            detection = det,
            spanishName = obstacleWhiteList[det.label] ?: det.label,
            zone = zone,
            proximity = proximity,
            distanceMeters = distanceMeters,
            priorityScore = priorityScore
        )
    }

    fun reset() {
        consecutiveCounts.clear()
    }
}