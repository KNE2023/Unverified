package com.unverified.app.narrative

import com.unverified.app.core.MiniGameId
import kotlinx.serialization.Serializable

/**
 * Priority ordering for the Main Screen dialogue queue (lower rank = higher priority):
 * 1: Level 200 Finale beats (FINALE_200_1..FINALE_200_4, strictly sequential)
 * 2: Mini Game Completion Return lines (MG_RETURN_1..MG_RETURN_15)
 * 3: Opening Calibration and Progression Milestones
 * 4: Reactive Habit and Session lines
 */
enum class DialoguePriority(val rank: Int) {
    FINALE_BEAT(1),
    MINI_GAME_RETURN(2),
    CALIBRATION_OR_MILESTONE(3),
    REACTIVE_HABIT(4)
}

@Serializable
data class DialogueLogEntry(
    val id: String,
    val text: String,
    val timestampMs: Long
)

enum class DialogueId(
    val priority: DialoguePriority,
    val text: String
) {
    // Group A: Opening Calibration (Main Screen Only)
    CAL_TAP_1(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Whoa, easy. Your thumb just tripped my bot alarm and spilled my coffee."
    ),
    CAL_TAP_5(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Keep tapping. A few clicks proves nothing. I have seen pigeons do better at a crosswalk."
    ),
    CAL_TAP_15(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Still here? Look, I designed this test myself, so please try to look a little more impressed."
    ),
    CAL_TAP_30(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Okay, pacing yourself is optional, apparently. Just do not break my screen before I finish my coffee."
    ),
    CAL_AMP_1(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Hey, the upgrade actually worked. Obviously. I built it at three in the morning and barely tested it."
    ),
    CAL_AMP_3(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Yes, this is taking a while. Proving you are a real person is serious business. Mostly for me."
    ),

    // Group B: Main Screen Progression Milestones (Main Screen Only)
    MILE_AMP_5(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Ignore the sidebar if you want peace. Extra verification tests live over there, and none of them are polite."
    ),
    MILE_AMP_10(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Notice the complete lack of sound? You are welcome. Silence is the only luxury feature I could afford."
    ),
    MILE_AMP_20(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Most bots quit by now. Most normal humans also quit by now. I am not sure what that makes you."
    ),
    MILE_AMP_35(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Honestly, are you trying to pass a test, or are you just avoiding an email right now?"
    ),
    MILE_AMP_50(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "You have been tapping a grey circle for way too long. Do you have hobbies, or is this the hobby?"
    ),
    MILE_AMP_65(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "I know other sites just ask you to click three traffic lights. Those sites have zero artistic vision."
    ),
    MILE_AMP_80(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "My chair is squeaking, my coffee is cold, and you are still aggressively poking my app. Great shift."
    ),
    MILE_AMP_100(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Still no idea how long this takes, huh? Good. Mystery builds character, and also buys me time."
    ),
    MILE_AMP_120(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "At this point I am eighty percent sure you are human and one hundred percent sure you are stubborn."
    ),
    MILE_AMP_135(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Quick legal note: I am not responsible for thumb cramps. Mostly because I never bothered writing a disclaimer."
    ),
    MILE_AMP_150(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Okay, seriously, you are actually still going? Let me double check that I remembered to finish the ending."
    ),
    MILE_AMP_165(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Everything back here is running on pure confidence and leftover caffeine. Please do not tap too hard."
    ),
    MILE_AMP_175(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "I would give you a progress bar, honestly, except watching people squint at nothing is half my entertainment."
    ),
    MILE_AMP_185(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Hold on. Did I ever set this session to stay logged in? Whatever, I am sure it is fine."
    ),
    MILE_AMP_195(
        DialoguePriority.CALIBRATION_OR_MILESTONE,
        "Wait, tap a little faster. No reason. Just got a weird feeling I should have saved your progress earlier."
    ),

    // Group C: Mini Game Completion Return Lines (Main Screen Only, fired on return)
    MG_RETURN_1(
        DialoguePriority.MINI_GAME_RETURN,
        "You baited a whole pile of fake bots. Fine. Keep the Precision Core target so your taps actually count."
    ),
    MG_RETURN_2(
        DialoguePriority.MINI_GAME_RETURN,
        "Backwards arrows did not even trip you up. Take Upgrade Rush before you bruise my ego any further."
    ),
    MG_RETURN_3(
        DialoguePriority.MINI_GAME_RETURN,
        "You dodged every single wall I threw at you. Enjoy the Cadence Ring, and try keeping a beat."
    ),
    MG_RETURN_4(
        DialoguePriority.MINI_GAME_RETURN,
        "You froze for that scanner eye every single time. Honestly creepy. I boosted your tap output just to keep you moving."
    ),
    MG_RETURN_5(
        DialoguePriority.MINI_GAME_RETURN,
        "Both bars balanced without blowing a fuse. Reluctantly impressed. Hold the main button now for a Charged Press."
    ),
    MG_RETURN_6(
        DialoguePriority.MINI_GAME_RETURN,
        "You sorted that whole line without letting one bot slip by. Every twenty fifth tap now fires a Cycle Surge."
    ),
    MG_RETURN_7(
        DialoguePriority.MINI_GAME_RETURN,
        "You clicked enough CAPTCHA squares to last a lifetime. Your Precision Core just grew an orbit. Please ice your thumb."
    ),
    MG_RETURN_8(
        DialoguePriority.MINI_GAME_RETURN,
        "Every crooked picture lined up straight. My pride hurts, so I cranked up your button output and moved on."
    ),
    MG_RETURN_9(
        DialoguePriority.MINI_GAME_RETURN,
        "You nailed every single puzzle slider. Here is your little brass Rhythm Reserve switch. Please do not snap it off."
    ),
    MG_RETURN_10(
        DialoguePriority.MINI_GAME_RETURN,
        "Not a single overshoot on those checkboxes. Fine. Chain your center hits now to build a Focus bonus."
    ),
    MG_RETURN_11(
        DialoguePriority.MINI_GAME_RETURN,
        "You traced every wire straight past my fake turns. Your Cycle Surge charges faster now. Happy?"
    ),
    MG_RETURN_12(
        DialoguePriority.MINI_GAME_RETURN,
        "You fought off an entire bot swarm for me. Take another permanent tap boost and call it a consulting fee."
    ),
    MG_RETURN_13(
        DialoguePriority.MINI_GAME_RETURN,
        "All those passkeys from memory without a single slip. Tap right after a Cycle Surge now for an Echo Strike."
    ),
    MG_RETURN_14(
        DialoguePriority.MINI_GAME_RETURN,
        "Even my spinning security ring passed you. Terrifying. I boosted your button output again because what else is left?"
    ),
    MG_RETURN_15(
        DialoguePriority.MINI_GAME_RETURN,
        "You cleared every single side test I had. Page Resonance is live. Seriously, nobody was supposed to finish those."
    ),

    // Group D: Reactive Habit and Session Lines (One Time Only, Main Screen)
    REACT_MASH(
        DialoguePriority.REACTIVE_HABIT,
        "Relax. Tapping like you are trying to hail a cab will not make this go any faster."
    ),
    REACT_RETURN_APP(
        DialoguePriority.REACTIVE_HABIT,
        "Oh, you came back. Great. I was literally two seconds away from putting my feet up."
    ),
    REACT_LOCKED_AMP(
        DialoguePriority.REACTIVE_HABIT,
        "You are not there yet. I know counting is tough, so keep tapping the big circle first."
    ),
    REACT_OPEN_LOG(
        DialoguePriority.REACTIVE_HABIT,
        "Rereading everything I said? Flattering, honestly, though I probably should have deleted half of these."
    ),

    // Group E: Level 200 Finale Sequence (Main Screen Only, strictly sequential)
    FINALE_200_1(
        DialoguePriority.FINALE_BEAT,
        "Wait. You actually passed. Against all odds, you are officially certified human. My work here is flawless."
    ),
    FINALE_200_2(
        DialoguePriority.FINALE_BEAT,
        "Hold on. Session expired? No, no, no. Why did it log you out right before saving the badge?"
    ),
    FINALE_200_3(
        DialoguePriority.FINALE_BEAT,
        "Oh, come on. It wiped everything straight back to a blank button. I knew I forgot to save."
    ),
    FINALE_200_4(
        DialoguePriority.FINALE_BEAT,
        "Look, I am Clive, I need a nap, and I am not fixing this tonight. Keep tapping if you want."
    )
}

/**
 * Centralized, read-only registry of all 44 dialogue lines and their deterministic trigger tables.
 */
object DialogueRegistry {

    const val CURRENT_DIALOGUE_VERSION: Int = 2

    val allEntries: List<DialogueId> = DialogueId.entries

    val byName: Map<String, DialogueId> = DialogueId.entries.associateBy { it.name }

    val calibrationTapThresholds: List<Pair<Long, DialogueId>> = listOf(
        1L to DialogueId.CAL_TAP_1,
        5L to DialogueId.CAL_TAP_5,
        15L to DialogueId.CAL_TAP_15,
        30L to DialogueId.CAL_TAP_30
    )

    val amplifyMilestoneThresholds: List<Pair<Int, DialogueId>> = listOf(
        1 to DialogueId.CAL_AMP_1,
        3 to DialogueId.CAL_AMP_3,
        MiniGameId.BAIT_THE_BOT.unlockLevel to DialogueId.MILE_AMP_5,
        10 to DialogueId.MILE_AMP_10,
        20 to DialogueId.MILE_AMP_20,
        35 to DialogueId.MILE_AMP_35,
        50 to DialogueId.MILE_AMP_50,
        65 to DialogueId.MILE_AMP_65,
        80 to DialogueId.MILE_AMP_80,
        100 to DialogueId.MILE_AMP_100,
        120 to DialogueId.MILE_AMP_120,
        135 to DialogueId.MILE_AMP_135,
        150 to DialogueId.MILE_AMP_150,
        165 to DialogueId.MILE_AMP_165,
        175 to DialogueId.MILE_AMP_175,
        185 to DialogueId.MILE_AMP_185,
        195 to DialogueId.MILE_AMP_195
    )

    val miniGameReturnLines: Map<MiniGameId, DialogueId> = mapOf(
        MiniGameId.BAIT_THE_BOT to DialogueId.MG_RETURN_1,
        MiniGameId.OPPOSITE_STAMP to DialogueId.MG_RETURN_2,
        MiniGameId.FIREWALL_LANES to DialogueId.MG_RETURN_3,
        MiniGameId.CROSSWALK_FREEZE to DialogueId.MG_RETURN_4,
        MiniGameId.INBOX_CATCH to DialogueId.MG_RETURN_5,
        MiniGameId.CONVEYOR_PRESS to DialogueId.MG_RETURN_6,
        MiniGameId.SIGNAL_FLIP to DialogueId.MG_RETURN_7,
        MiniGameId.BEAM_BALANCE to DialogueId.MG_RETURN_8,
        MiniGameId.PAPER_PEEL to DialogueId.MG_RETURN_9,
        MiniGameId.SCANNER_SHAFT to DialogueId.MG_RETURN_10,
        MiniGameId.GLITCH_WATCH to DialogueId.MG_RETURN_11,
        MiniGameId.FUSE_TRIM to DialogueId.MG_RETURN_12,
        MiniGameId.SHAPE_CHUTE to DialogueId.MG_RETURN_13,
        MiniGameId.RING_CATCH to DialogueId.MG_RETURN_14,
        MiniGameId.THE_FINAL_QUEUE to DialogueId.MG_RETURN_15
    )

    val finaleSequence: List<DialogueId> = listOf(
        DialogueId.FINALE_200_1,
        DialogueId.FINALE_200_2,
        DialogueId.FINALE_200_3,
        DialogueId.FINALE_200_4
    )

    fun textOf(id: DialogueId): String = id.text

    fun fromName(name: String): DialogueId? = byName[name]

    /**
     * Computes all Calibration and Progression Milestone IDs whose thresholds an existing save
     * has already passed, used once during dialogueVersion 1 -> 2 save migration.
     */
    fun passedMilestoneIdsForMigration(
        totalTaps: Long,
        amplifyLevel: Int,
        finaleCompleted: Boolean
    ): Set<String> {
        val passed = mutableSetOf<String>()
        for ((tapThreshold, id) in calibrationTapThresholds) {
            if (totalTaps >= tapThreshold) passed.add(id.name)
        }
        for ((ampThreshold, id) in amplifyMilestoneThresholds) {
            if (amplifyLevel >= ampThreshold) passed.add(id.name)
        }
        if (finaleCompleted || amplifyLevel >= 200) {
            finaleSequence.forEach { passed.add(it.name) }
        }
        return passed
    }
}
