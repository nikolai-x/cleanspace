package com.personal.storagecleaner.domain.phase3

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.personal.storagecleaner.data.db.FileRecordEntity
import com.personal.storagecleaner.domain.ImageDHasher
import com.personal.storagecleaner.domain.PerceptualHash
import com.personal.storagecleaner.domain.PriorityRanker
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.concurrent.TimeUnit

data class FaceEyeStatus(
    val faceCount: Int,
    val allEyesOpen: Boolean,
    val averageEyeOpenProb: Float
)

interface FaceOpenEyesEvaluator {
    suspend fun evaluateEyes(path: String): FaceEyeStatus
}

/**
 * Uses Google ML Kit Face Detection (via Play Services, ~0 MB app bloat)
 * to check whether subjects' eyes are open in burst shots.
 */
class MlKitFaceOpenEyesEvaluator(private val context: Context) : FaceOpenEyesEvaluator {

    private val detector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build()
        FaceDetection.getClient(options)
    }

    override suspend fun evaluateEyes(path: String): FaceEyeStatus {
        return runCatching {
            val image = InputImage.fromFilePath(context, Uri.fromFile(File(path)))
            val faces = detector.process(image).await()
            if (faces.isEmpty()) {
                return FaceEyeStatus(faceCount = 0, allEyesOpen = true, averageEyeOpenProb = 1f)
            }
            var sum = 0f
            var count = 0
            var allOpen = true
            for (face in faces) {
                val left = face.leftEyeOpenProbability
                val right = face.rightEyeOpenProbability
                if (left != null) {
                    sum += left
                    count++
                    if (left < 0.60f) allOpen = false
                }
                if (right != null) {
                    sum += right
                    count++
                    if (right < 0.60f) allOpen = false
                }
            }
            val avg = if (count > 0) sum / count else 0.8f
            FaceEyeStatus(faceCount = faces.size, allEyesOpen = allOpen, averageEyeOpenProb = avg)
        }.getOrDefault(FaceEyeStatus(faceCount = 0, allEyesOpen = true, averageEyeOpenProb = 1f))
    }
}

data class BurstPhotoScore(
    val file: FileRecordEntity,
    val sharpness: Double,
    val faceCount: Int,
    val eyesOpen: Boolean,
    val isBestShot: Boolean,
    val reasonLabel: String
)

data class BurstGroup(
    val groupId: String,
    val bestShot: BurstPhotoScore,
    val rejects: List<BurstPhotoScore>,
    val reclaimableBytes: Long,
    val deleteProbability: Double,
    val preSelected: Boolean
) {
    val allPhotos: List<BurstPhotoScore>
        get() = listOf(bestShot) + rejects
}

/**
 * Step 2 of every Quest: Similar Photo Bursts
 * - Groups photos taken within 5 minutes with high visual similarity (dHash distance <= 14).
 * - Pins the 1 Best Shot using relative sharpness within the burst + ML Kit open-eyes.
 * - Pre-selects the remaining rejects (P = 0.85).
 */
class BurstGroupDetector(
    private val dHasher: ImageDHasher,
    private val metricsAnalyzer: ImageMetricsAnalyzer,
    private val faceEvaluator: FaceOpenEyesEvaluator
) {

    companion object {
        val BURST_WINDOW_MILLIS: Long = TimeUnit.MINUTES.toMillis(5)
        const val MAX_BURST_HAMMING = 14
    }

    suspend fun detectBursts(photos: List<FileRecordEntity>): List<BurstGroup> {
        if (photos.size < 2) return emptyList()
        val sorted = photos.sortedBy { it.dateTakenMillis }

        // 1. Time-window clustering (5 minutes)
        val timeClusters = mutableListOf<MutableList<FileRecordEntity>>()
        for (photo in sorted) {
            val lastCluster = timeClusters.lastOrNull()
            if (lastCluster == null ||
                photo.dateTakenMillis - lastCluster.last().dateTakenMillis > BURST_WINDOW_MILLIS
            ) {
                timeClusters += mutableListOf(photo)
            } else {
                lastCluster += photo
            }
        }

        val bursts = mutableListOf<BurstGroup>()

        // 2. Within each time cluster, group visually similar shots via dHash
        for (cluster in timeClusters) {
            if (cluster.size < 2) continue
            val hashed = cluster.mapNotNull { photo ->
                val hash = photo.dHash ?: dHasher.computeDHash(photo.absolutePath)
                hash?.let { photo to it }
            }
            val visited = BooleanArray(hashed.size)
            for (i in hashed.indices) {
                if (visited[i]) continue
                visited[i] = true
                val batch = mutableListOf(hashed[i].first)
                val anchorHash = hashed[i].second
                for (j in i + 1 until hashed.size) {
                    if (visited[j]) continue
                    if (PerceptualHash.hammingDistance(anchorHash, hashed[j].second) <= MAX_BURST_HAMMING) {
                        visited[j] = true
                        batch += hashed[j].first
                    }
                }
                if (batch.size >= 2) {
                    bursts += scoreBurstBatch(batch)
                }
            }
        }

        return bursts.sortedByDescending { it.reclaimableBytes }
    }

    private suspend fun scoreBurstBatch(batch: List<FileRecordEntity>): BurstGroup {
        val rawScores = batch.map { file ->
            val sharpness = metricsAnalyzer.analyzeMetrics(file.absolutePath)?.laplacianVariance ?: 0.0
            val eyes = faceEvaluator.evaluateEyes(file.absolutePath)
            Triple(file, sharpness, eyes)
        }

        val maxSharpness = rawScores.maxOf { it.second }.coerceAtLeast(1.0)

        // Composite score: relative sharpness (0..1) + eye-open bonus when faces exist
        val ranked = rawScores.sortedByDescending { (_, sharpness, eyes) ->
            val relSharp = sharpness / maxSharpness
            val eyeBonus = when {
                eyes.faceCount == 0 -> 0.0
                eyes.allEyesOpen -> 0.55 + (eyes.averageEyeOpenProb * 0.25)
                else -> -0.35
            }
            relSharp + eyeBonus
        }

        val bestTriple = ranked.first()
        val bestReason = when {
            bestTriple.third.faceCount > 0 && bestTriple.third.allEyesOpen -> "Sharpest • Eyes open"
            else -> "Sharpest in burst"
        }
        val bestShot = BurstPhotoScore(
            file = bestTriple.first,
            sharpness = bestTriple.second,
            faceCount = bestTriple.third.faceCount,
            eyesOpen = bestTriple.third.allEyesOpen,
            isBestShot = true,
            reasonLabel = bestReason
        )

        val rejects = ranked.drop(1).map { (file, sharpness, eyes) ->
            val reason = when {
                eyes.faceCount > 0 && !eyes.allEyesOpen -> "Burst reject • Eyes closed"
                else -> "Burst reject • Softer shot"
            }
            BurstPhotoScore(
                file = file,
                sharpness = sharpness,
                faceCount = eyes.faceCount,
                eyesOpen = eyes.allEyesOpen,
                isBestShot = false,
                reasonLabel = reason
            )
        }

        val prob = 0.85
        return BurstGroup(
            groupId = "burst_${bestShot.file.fileKey.hashCode()}",
            bestShot = bestShot,
            rejects = rejects,
            reclaimableBytes = rejects.sumOf { it.file.sizeBytes },
            deleteProbability = prob,
            preSelected = PriorityRanker.shouldPreSelect(prob)
        )
    }
}
