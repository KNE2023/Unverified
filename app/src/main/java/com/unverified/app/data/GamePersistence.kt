package com.unverified.app.data

import android.content.Context
import com.unverified.app.minigames.BaitTheBotState
import com.unverified.app.minigames.BiometricRingState
import com.unverified.app.minigames.BotFilterState
import com.unverified.app.minigames.CheckBurstState
import com.unverified.app.minigames.CursorCrawlState
import com.unverified.app.minigames.DDoSGuardState
import com.unverified.app.minigames.FactorSyncState
import com.unverified.app.minigames.FinalAuditState
import com.unverified.app.minigames.FirewallLanesState
import com.unverified.app.minigames.FlipTheScriptState
import com.unverified.app.minigames.PasskeyEchoState
import com.unverified.app.minigames.SliderFitState
import com.unverified.app.minigames.TileAuditState
import com.unverified.app.minigames.TraceVerifyState
import com.unverified.app.minigames.UprightCheckState
import com.unverified.app.narrative.DialogueLogEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Isolated per-mini-game persisted progress (kept for backwards JSON save compatibility).
 */
@Serializable
data class PersistedMiniGameProgress(
    val miniButtonScore: Int = 0,
    val unlockedLevel: Int = 0,
    val activeTab: Int = 0,
    val farmedTokens: Int = 0,
    val availableTokens: Int = 0,
    val poolFarmed: List<Int> = listOf(0, 0, 0, 0),
    val poolAvailable: List<Int> = listOf(0, 0, 0, 0),
    val feederBars: List<Int> = listOf(0, 0, 0, 0),
    val totalInternalTaps: Long = 0L,
    val redXCount: Int = 0,
    val completed: Boolean = false
)

@Serializable
data class PersistedGameState(
    val version: Int = 7,
    val pointsStr: String = "0",
    val highestSingleTapStr: String = "0",
    val amplifyLevel: Int = 0,
    val totalTaps: Long = 0L,
    val totalAmplifyBuys: Long = 0L,
    val precisionHits: Long = 0L,
    val precisionAttempts: Long = 0L,
    val bestFocusChain: Int = 0,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val upgradeRushTapsRemaining: Int = 0,
    val surgeNotchProgress: Int = 0,
    val focusChainStacks: Int = 0,
    val rhythmReserveStoredStr: String = "0",
    val finaleCompleted: Boolean = false,
    val nameRevealed: Boolean = false,
    val postgameTapCount: Long = 0L,
    val currentDialogueText: String = "",
    val dialogueLog: List<DialogueLogEntry> = emptyList(),
    val triggeredDialogueIds: Set<String> = emptySet(),
    val pendingDialogueIds: Set<String> = emptySet(),
    val dialogueVersion: Int = 1,
    val baitTheBot: BaitTheBotState = BaitTheBotState(),
    val flipTheScript: FlipTheScriptState = FlipTheScriptState(),
    val firewallLanes: FirewallLanesState = FirewallLanesState(),
    val cursorCrawl: CursorCrawlState = CursorCrawlState(),
    val factorSync: FactorSyncState = FactorSyncState(),
    val botFilter: BotFilterState = BotFilterState(),
    val tileAudit: TileAuditState = TileAuditState(),
    val uprightCheck: UprightCheckState = UprightCheckState(),
    val sliderFit: SliderFitState = SliderFitState(),
    val checkBurst: CheckBurstState = CheckBurstState(),
    val traceVerify: TraceVerifyState = TraceVerifyState(),
    val ddosGuard: DDoSGuardState = DDoSGuardState(),
    val passkeyEcho: PasskeyEchoState = PasskeyEchoState(),
    val biometricRing: BiometricRingState = BiometricRingState(),
    val finalAudit: FinalAuditState = FinalAuditState(),
    val miniGames: Map<String, PersistedMiniGameProgress> = emptyMap(),
    val lastActiveTimestampMs: Long = 0L,
    /**
     * One-time Amplify economy migration flag (spend-points -> cumulative milestones).
     * Missing in legacy saves, so it decodes as false and the migration runs exactly once.
     */
    val amplifyCumulativeMigrated: Boolean = false
) {
    /**
     * One-time Amplify milestone migration:
     * Legacy saves spent points on every Amplify purchase. For any save above Level 0,
     * add amplifyMilestone(amplifyLevel - 1) to the stored points once, so the counter
     * reflects the cumulative total under the new non-spending milestone system.
     * Leaves every other progression field untouched.
     */
    fun migrateCumulativeAmplifyIfNeeded(): Pair<PersistedGameState, Boolean> {
        if (amplifyCumulativeMigrated) return this to false
        val stored = runCatching { java.math.BigInteger(pointsStr) }.getOrDefault(java.math.BigInteger.ZERO)
        val credited = if (amplifyLevel > 0) {
            stored.add(com.unverified.app.core.EconomyEngine.amplifyMilestone(amplifyLevel - 1))
        } else {
            stored
        }
        return copy(pointsStr = credited.toString(), amplifyCumulativeMigrated = true) to true
    }

    /**
     * One-time dialogue migration guard (dialogueVersion 1 -> 2):
     * - Clears ONLY legacy triggeredDialogueIds, legacy dialogueLog, and legacy banner text.
     * - Silently marks already-passed Calibration and Progression Milestone IDs as triggered
     *   so returning players are not flooded on startup.
     * - Leaves every non-dialogue progression field completely untouched.
     */
    fun migrateDialogueIfNeeded(): Pair<PersistedGameState, Boolean> {
        if (dialogueVersion >= com.unverified.app.narrative.DialogueRegistry.CURRENT_DIALOGUE_VERSION) {
            return this to false
        }
        val silentlyPassed = com.unverified.app.narrative.DialogueRegistry.passedMilestoneIdsForMigration(
            totalTaps = totalTaps,
            amplifyLevel = amplifyLevel,
            finaleCompleted = finaleCompleted
        )
        val migrated = copy(
            dialogueVersion = com.unverified.app.narrative.DialogueRegistry.CURRENT_DIALOGUE_VERSION,
            currentDialogueText = "",
            dialogueLog = emptyList(),
            triggeredDialogueIds = silentlyPassed,
            pendingDialogueIds = emptySet()
        )
        return migrated to true
    }
}

class GamePersistence(context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val saveFile = File(context.filesDir, "unverified_state.json")
    private val tempFile = File(context.filesDir, "unverified_state.tmp")

    @Synchronized
    fun load(): PersistedGameState? {
        if (!saveFile.exists()) return null
        return try {
            json.decodeFromString<PersistedGameState>(saveFile.readText())
        } catch (_: Throwable) {
            null
        }
    }

    @Synchronized
    fun save(state: PersistedGameState) {
        try {
            val encoded = json.encodeToString(state)
            tempFile.writeText(encoded)
            if (!tempFile.renameTo(saveFile)) {
                saveFile.writeText(encoded)
            }
        } catch (_: Throwable) {
            // Non-fatal fallback
        }
    }

    fun exportToJson(state: PersistedGameState): String = prettyJson.encodeToString(state)

    fun importFromJson(rawJson: String): Result<PersistedGameState> {
        return runCatching {
            val decoded = json.decodeFromString<PersistedGameState>(rawJson.trim())
            require(decoded.amplifyLevel >= 0 && decoded.totalTaps >= 0L) { "Invalid save" }
            decoded
        }
    }

    @Synchronized
    fun clear() {
        runCatching {
            if (saveFile.exists()) saveFile.delete()
            if (tempFile.exists()) tempFile.delete()
        }
    }
}
