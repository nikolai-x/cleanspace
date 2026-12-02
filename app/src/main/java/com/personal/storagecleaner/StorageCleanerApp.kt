package com.personal.storagecleaner

import android.app.Application
import androidx.media3.common.util.UnstableApi
import com.personal.storagecleaner.data.db.CleanerDatabase
import com.personal.storagecleaner.data.scanner.FastMetadataScanner
import com.personal.storagecleaner.data.settings.CleanerSettingsRepository
import com.personal.storagecleaner.data.trash.HoldingTrashManager
import com.personal.storagecleaner.data.trash.MediaStoreTrashManager
import com.personal.storagecleaner.data.trash.TrashRestoreRepository
import com.personal.storagecleaner.domain.AndroidImageDHasher
import com.personal.storagecleaner.domain.PersonalPreferenceLearner
import com.personal.storagecleaner.domain.SizeFirstDuplicateDetector
import com.personal.storagecleaner.domain.StreamingSha256Hasher
import com.personal.storagecleaner.domain.WhatsAppSentDetector
import com.personal.storagecleaner.domain.phase3.AccidentalVideoDetector
import com.personal.storagecleaner.domain.phase3.AndroidImageMetricsAnalyzer
import com.personal.storagecleaner.domain.phase3.BurstGroupDetector
import com.personal.storagecleaner.domain.phase3.InstantJunkDetector
import com.personal.storagecleaner.domain.phase3.Media3VideoFrameMetricsSampler
import com.personal.storagecleaner.domain.phase3.MlKitFaceOpenEyesEvaluator
import com.personal.storagecleaner.domain.phase3.MlKitOcrTextExtractor
import com.personal.storagecleaner.domain.phase3.MultiTakeVideoDetector
import com.personal.storagecleaner.domain.phase3.OcrScreenshotComparator
import com.personal.storagecleaner.domain.phase3.S23SmartCoverageDetector
import com.personal.storagecleaner.domain.phase3.TemporaryUtilityDetector

@UnstableApi
class AppContainer(val application: Application) {
    val database: CleanerDatabase = CleanerDatabase.getInstance(application)
    val settingsRepository = CleanerSettingsRepository(application)
    val fastMetadataScanner = FastMetadataScanner(
        context = application,
        fileRecordDao = database.fileRecordDao(),
        protectedPathDao = database.protectedPathDao()
    )
    val imageDHasher = AndroidImageDHasher()
    val imageMetricsAnalyzer = AndroidImageMetricsAnalyzer()
    val ocrExtractor = MlKitOcrTextExtractor(application)

    // Verified Redundancy & Preference Learning
    val duplicateDetector = SizeFirstDuplicateDetector(StreamingSha256Hasher())
    val whatsAppSentDetector = WhatsAppSentDetector(imageDHasher)
    val preferenceLearner = PersonalPreferenceLearner(database.preferenceStatDao())

    // 2-Layer Reversible Trash & Restore
    val trashRestoreRepository = TrashRestoreRepository(
        fileRecordDao = database.fileRecordDao(),
        trashedHoldingDao = database.trashedHoldingDao(),
        mediaStoreTrashManager = MediaStoreTrashManager(application),
        holdingTrashManager = HoldingTrashManager()
    )

    // Broad S23-Smart & Timeline 7-Step Engines
    val s23SmartCoverageDetector = S23SmartCoverageDetector(imageDHasher)
    val instantJunkDetector = InstantJunkDetector(imageMetricsAnalyzer)
    val accidentalVideoDetector = AccidentalVideoDetector(Media3VideoFrameMetricsSampler(application))
    val burstGroupDetector = BurstGroupDetector(
        dHasher = imageDHasher,
        metricsAnalyzer = imageMetricsAnalyzer,
        faceEvaluator = MlKitFaceOpenEyesEvaluator(application)
    )
    val multiTakeVideoDetector = MultiTakeVideoDetector()
    val ocrScreenshotComparator = OcrScreenshotComparator(ocrExtractor)
    val temporaryUtilityDetector = TemporaryUtilityDetector(ocrExtractor)
}

@UnstableApi
class StorageCleanerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
