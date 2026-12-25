package com.unverified.app.narrative

/**
 * Snapshot emitted after any DialogueQueueManager mutation so the caller can sync UI state,
 * schedule the next non-blocking dequeue wakeup, and persist immediately.
 */
data class DialogueDispatchResult(
    val displayedId: DialogueId? = null,
    val currentText: String,
    val logEntries: List<DialogueLogEntry>,
    val triggeredIds: Set<String>,
    val pendingAwayIds: Set<String>,
    val hasQueuedLines: Boolean,
    val nextAdvanceDelayMs: Long? = null,
    val shouldPersist: Boolean = false
)

/**
 * Non-blocking, Main-Screen-exclusive priority FIFO dialogue queue manager:
 * - Every DialogueId fires at most once per save file (persisted via triggeredIds).
 * - Triggers occurring while away from the Main Screen are stored in pendingAwayIds
 *   and enqueued only when the player returns to the Main Screen.
 * - Ordering: Priority 1 (Finale Beats) > Priority 2 (Mini Game Returns) >
 *   Priority 3 (Calibration & Milestones) > Priority 4 (Reactive Habits), FIFO within priority.
 * - Enforces a 3.5 second minimum readable display duration before auto-advancing,
 *   while allowing immediate advancement when the user taps the banner.
 */
class DialogueQueueManager {

    companion object {
        const val MIN_DISPLAY_DURATION_MS: Long = 3_500L
    }

    private data class QueuedEntry(
        val id: DialogueId,
        val seq: Long
    )

    private val triggeredIds = mutableSetOf<String>()
    private val pendingAwayIds = linkedSetOf<DialogueId>()
    private val queue = mutableListOf<QueuedEntry>()
    private val logEntries = mutableListOf<DialogueLogEntry>()

    private var seqCounter: Long = 0L
    private var activeId: DialogueId? = null
    private var activeText: String = ""
    private var activeShownAtMs: Long = 0L

    fun restore(
        currentText: String,
        savedLog: List<DialogueLogEntry>,
        savedTriggeredIds: Set<String>,
        savedPendingIds: Set<String>
    ) {
        triggeredIds.clear()
        triggeredIds.addAll(savedTriggeredIds)
        pendingAwayIds.clear()
        for (raw in savedPendingIds) {
            val id = DialogueRegistry.fromName(raw)
            if (id != null && id.name !in triggeredIds) {
                pendingAwayIds.add(id)
            }
        }
        queue.clear()
        logEntries.clear()
        logEntries.addAll(savedLog)
        activeId = null
        activeText = currentText
        activeShownAtMs = 0L
    }

    fun reset() {
        triggeredIds.clear()
        pendingAwayIds.clear()
        queue.clear()
        logEntries.clear()
        seqCounter = 0L
        activeId = null
        activeText = ""
        activeShownAtMs = 0L
    }

    fun hasTriggered(id: DialogueId): Boolean = id.name in triggeredIds

    fun currentText(): String = activeText

    fun activeDialogueId(): DialogueId? = activeId

    fun logSnapshot(): List<DialogueLogEntry> = logEntries.toList()

    fun triggeredIdsSnapshot(): Set<String> = triggeredIds.toSet()

    fun pendingAwayIdsSnapshot(): Set<String> = pendingAwayIds.mapTo(linkedSetOf()) { it.name }

    /**
     * Records a pending dialogue line to be flushed only when the player returns to the Main Screen.
     * Used for mini-game completion return lines and away-from-main triggers.
     */
    fun markPendingForMainReturn(id: DialogueId): DialogueDispatchResult {
        if (id.name in triggeredIds) {
            return snapshot(displayedId = null, nowMs = 0L, shouldPersist = false)
        }
        val added = pendingAwayIds.add(id)
        return snapshot(displayedId = null, nowMs = 0L, shouldPersist = added)
    }

    /**
     * Enqueues a single dialogue ID. If not currently on the Main Screen, stores it as a pending
     * flag instead of displaying or logging it.
     */
    fun enqueue(
        id: DialogueId,
        isOnMainScreen: Boolean,
        nowMs: Long
    ): DialogueDispatchResult = enqueueAll(listOf(id), isOnMainScreen, nowMs)

    /**
     * Enqueues multiple dialogue IDs atomically in order (e.g., FINALE_200_1..4), then sorts by
     * priority rank + FIFO sequence and dequeues immediately if the banner is ready.
     */
    fun enqueueAll(
        ids: List<DialogueId>,
        isOnMainScreen: Boolean,
        nowMs: Long,
        forceFirstImmediate: Boolean = false
    ): DialogueDispatchResult {
        if (!isOnMainScreen) {
            var addedAny = false
            for (id in ids) {
                if (id.name !in triggeredIds && pendingAwayIds.add(id)) {
                    addedAny = true
                }
            }
            return snapshot(displayedId = null, nowMs = nowMs, shouldPersist = addedAny)
        }

        var enqueuedAny = false
        for (id in ids) {
            if (id.name in triggeredIds) continue
            if (activeId == id) continue
            if (queue.any { it.id == id }) continue
            queue.add(QueuedEntry(id = id, seq = ++seqCounter))
            pendingAwayIds.remove(id)
            enqueuedAny = true
        }
        if (enqueuedAny) {
            sortQueue()
        }
        return tryDequeue(isOnMainScreen = true, nowMs = nowMs, forceAdvance = forceFirstImmediate)
    }

    /**
     * Called the exact moment the player returns to (or launches onto) the Main Screen.
     * Moves any pending away flags into the Main Screen queue and clears them.
     */
    fun onReturnedToMainScreen(nowMs: Long): DialogueDispatchResult {
        if (pendingAwayIds.isEmpty()) {
            return tryDequeue(isOnMainScreen = true, nowMs = nowMs, forceAdvance = false)
        }
        val flushed = pendingAwayIds
            .sortedWith(compareBy<DialogueId> { it.priority.rank }.thenBy { it.ordinal })
        pendingAwayIds.clear()
        for (id in flushed) {
            if (id.name in triggeredIds) continue
            if (activeId == id) continue
            if (queue.any { it.id == id }) continue
            queue.add(QueuedEntry(id = id, seq = ++seqCounter))
        }
        sortQueue()
        val result = tryDequeue(isOnMainScreen = true, nowMs = nowMs, forceAdvance = false)
        return result.copy(shouldPersist = true)
    }

    /**
     * Advances the queue when the 3.5s minimum readable display timer fires.
     */
    fun onTimerElapsed(isOnMainScreen: Boolean, nowMs: Long): DialogueDispatchResult {
        return tryDequeue(isOnMainScreen = isOnMainScreen, nowMs = nowMs, forceAdvance = false)
    }

    /**
     * Immediately advances to the next queued line when the player taps the Main Screen banner.
     */
    fun advanceImmediately(isOnMainScreen: Boolean, nowMs: Long): DialogueDispatchResult {
        if (!isOnMainScreen || queue.isEmpty()) {
            return snapshot(displayedId = null, nowMs = nowMs, shouldPersist = false)
        }
        return tryDequeue(isOnMainScreen = true, nowMs = nowMs, forceAdvance = true)
    }

    private fun tryDequeue(
        isOnMainScreen: Boolean,
        nowMs: Long,
        forceAdvance: Boolean
    ): DialogueDispatchResult {
        if (!isOnMainScreen || queue.isEmpty()) {
            return snapshot(displayedId = null, nowMs = nowMs, shouldPersist = false)
        }

        val elapsed = if (activeId == null) MIN_DISPLAY_DURATION_MS else (nowMs - activeShownAtMs).coerceAtLeast(0L)
        if (!forceAdvance && activeId != null && elapsed < MIN_DISPLAY_DURATION_MS) {
            return snapshot(displayedId = null, nowMs = nowMs, shouldPersist = false)
        }

        val next = queue.removeAt(0)
        // Guard against any edge case where the ID was already marked triggered
        if (!triggeredIds.add(next.id.name)) {
            return tryDequeue(isOnMainScreen = true, nowMs = nowMs, forceAdvance = forceAdvance)
        }

        activeId = next.id
        activeText = next.id.text
        activeShownAtMs = nowMs
        logEntries.add(DialogueLogEntry(id = next.id.name, text = next.id.text, timestampMs = nowMs))

        return snapshot(displayedId = next.id, nowMs = nowMs, shouldPersist = true)
    }

    private fun sortQueue() {
        queue.sortWith(compareBy<QueuedEntry> { it.id.priority.rank }.thenBy { it.seq })
    }

    private fun snapshot(
        displayedId: DialogueId?,
        nowMs: Long,
        shouldPersist: Boolean
    ): DialogueDispatchResult {
        val nextDelay = if (queue.isEmpty()) {
            null
        } else if (activeId == null) {
            0L
        } else {
            val elapsed = (nowMs - activeShownAtMs).coerceAtLeast(0L)
            (MIN_DISPLAY_DURATION_MS - elapsed).coerceAtLeast(0L)
        }
        return DialogueDispatchResult(
            displayedId = displayedId,
            currentText = activeText,
            logEntries = logEntries.toList(),
            triggeredIds = triggeredIds.toSet(),
            pendingAwayIds = pendingAwayIds.mapTo(linkedSetOf()) { it.name },
            hasQueuedLines = queue.isNotEmpty(),
            nextAdvanceDelayMs = nextDelay,
            shouldPersist = shouldPersist
        )
    }
}
