package com.unverified.app.core

enum class MiniGameId(
    val pageNumber: Int,
    val unlockLevel: Int,
    val totalLevels: Int,
    val title: String,
    val tokenSingular: String,
    val tokenPlural: String,
    val perkName: String,
    /**
     * Cumulative tokens needed from earlier levels to unlock Level 2, 3, (4, 5).
     * Level 1 always unlocks via the isolated internal Mini Button (10 taps).
     */
    val levelFarmTargets: List<Int>,
    /**
     * Internal Mini Button counter threshold to unlock Level 1, 2, 3 (, 4, 5).
     */
    val miniButtonThresholds: List<Int>
) {
    BAIT_THE_BOT(
        pageNumber = 1, unlockLevel = 6, totalLevels = 3,
        title = "Bait the Bot", tokenSingular = "Bot", tokenPlural = "Bots",
        perkName = "Precision Core",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    OPPOSITE_STAMP(
        pageNumber = 2, unlockLevel = 16, totalLevels = 3,
        title = "Flip the Script", tokenSingular = "ID", tokenPlural = "IDs",
        perkName = "Upgrade Rush",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    FIREWALL_LANES(
        pageNumber = 3, unlockLevel = 28, totalLevels = 3,
        title = "Firewall Lanes", tokenSingular = "Pass", tokenPlural = "Passes",
        perkName = "Cadence Ring",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    CROSSWALK_FREEZE(
        pageNumber = 4, unlockLevel = 42, totalLevels = 3,
        title = "Cursor Crawl", tokenSingular = "Check", tokenPlural = "Checks",
        perkName = "Tap Boost I",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    INBOX_CATCH(
        pageNumber = 5, unlockLevel = 55, totalLevels = 3,
        title = "Factor Sync", tokenSingular = "Token", tokenPlural = "Tokens",
        perkName = "Charged Press",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    CONVEYOR_PRESS(
        pageNumber = 6, unlockLevel = 70, totalLevels = 3,
        title = "Bot Filter", tokenSingular = "Batch", tokenPlural = "Batches",
        perkName = "Cycle Surge",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    SIGNAL_FLIP(
        pageNumber = 7, unlockLevel = 84, totalLevels = 3,
        title = "Tile Audit", tokenSingular = "Sheet", tokenPlural = "Sheets",
        perkName = "Orbital Precision",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    BEAM_BALANCE(
        pageNumber = 8, unlockLevel = 98, totalLevels = 3,
        title = "Upright Check", tokenSingular = "Audit", tokenPlural = "Audits",
        perkName = "Amplify Output I",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    PAPER_PEEL(
        pageNumber = 9, unlockLevel = 112, totalLevels = 3,
        title = "Slider Fit", tokenSingular = "Card", tokenPlural = "Cards",
        perkName = "Rhythm Reserve",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    SCANNER_SHAFT(
        pageNumber = 10, unlockLevel = 126, totalLevels = 3,
        title = "Check Burst", tokenSingular = "Panel", tokenPlural = "Panels",
        perkName = "Focus Chain",
        levelFarmTargets = listOf(0, 6, 15),
        miniButtonThresholds = listOf(10, 40, 120)
    ),
    GLITCH_WATCH(
        pageNumber = 11, unlockLevel = 140, totalLevels = 5,
        title = "Trace Verify", tokenSingular = "Trace", tokenPlural = "Traces",
        perkName = "Tighter Surge",
        levelFarmTargets = listOf(0, 6, 15, 24, 36),
        miniButtonThresholds = listOf(10, 40, 110, 220, 380)
    ),
    FUSE_TRIM(
        pageNumber = 12, unlockLevel = 154, totalLevels = 5,
        title = "DDoS Guard", tokenSingular = "Wave", tokenPlural = "Waves",
        perkName = "Tap Boost II",
        levelFarmTargets = listOf(0, 6, 15, 24, 36),
        miniButtonThresholds = listOf(10, 40, 110, 220, 380)
    ),
    SHAPE_CHUTE(
        pageNumber = 13, unlockLevel = 168, totalLevels = 5,
        title = "Passkey Echo", tokenSingular = "Audit", tokenPlural = "Audits",
        perkName = "Echo Strike",
        levelFarmTargets = listOf(0, 6, 15, 24, 36),
        miniButtonThresholds = listOf(10, 40, 110, 220, 380)
    ),
    RING_CATCH(
        pageNumber = 14, unlockLevel = 180, totalLevels = 5,
        title = "Biometric Ring", tokenSingular = "Scan", tokenPlural = "Scans",
        perkName = "Amplify Output II",
        levelFarmTargets = listOf(0, 6, 15, 24, 36),
        miniButtonThresholds = listOf(10, 40, 110, 220, 380)
    ),
    THE_FINAL_QUEUE(
        pageNumber = 15, unlockLevel = 192, totalLevels = 5,
        title = "Final Audit", tokenSingular = "Certificate", tokenPlural = "Certificates",
        perkName = "Page Resonance",
        levelFarmTargets = listOf(0, 9, 18, 27, 36),
        miniButtonThresholds = listOf(10, 50, 130, 250, 420)
    );

    val round0Target: Int
        get() = 100 + (pageNumber - 1) * 50

    companion object {
        val ordered: List<MiniGameId> = entries.sortedBy { it.pageNumber }
    }
}

enum class ActiveDestination {
    MAIN,
    MINI_GAME,
    STATS_LEDGER
}
