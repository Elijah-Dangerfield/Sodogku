package com.sodogku.features.game.impl

import com.sodogku.libraries.ads.AdGate
import com.sodogku.libraries.ads.AdPlacement
import com.sodogku.libraries.ads.RewardOutcome
import com.sodogku.libraries.billing.Entitlements
import com.sodogku.libraries.billing.StoreBilling
import com.sodogku.libraries.billing.StoreOwnership
import com.sodogku.libraries.billing.StorePurchaseOutcome
import com.sodogku.libraries.billing.StorePurchaseResult
import com.sodogku.libraries.billing.PurchaseOutcome
import com.sodogku.libraries.billing.RestoreOutcome
import com.sodogku.libraries.config.AppConfigMap
import com.sodogku.libraries.config.values.BoostersProSniffsPerAttempt
import com.sodogku.libraries.config.values.BoostersProTreatsPerAttempt
import com.sodogku.libraries.config.values.AdsEnabled
import com.sodogku.libraries.config.values.PaywallTriggers
import com.sodogku.libraries.config.values.BoostersRefillTo
import com.sodogku.libraries.config.values.BoostersStartingSniffs
import com.sodogku.libraries.config.values.BoostersStartingTreats
import com.sodogku.libraries.config.values.BoostersTreatSchedule
import com.sodogku.libraries.config.values.TreatBand
import com.sodogku.libraries.config.values.asFallbackConfig
import com.sodogku.libraries.config.values.FeatureAchievements
import com.sodogku.libraries.config.values.FeatureBoosters
import com.sodogku.libraries.config.values.ProgressionSkipAfterFailedAttempts
import com.sodogku.libraries.config.values.ProgressionStarterDogLevelsPerBand
import com.sodogku.libraries.config.values.ProgressionStarterDogOpeningLevels
import com.sodogku.libraries.config.values.ScoringBasePerPlacement
import com.sodogku.libraries.config.values.ScoringBoosterPenaltyRate
import com.sodogku.libraries.config.values.ScoringComboMax
import com.sodogku.libraries.config.values.ScoringComboStep
import com.sodogku.libraries.config.values.ScoringCompletionPerCell
import com.sodogku.libraries.config.values.ScoringDifficultyBonusRate
import com.sodogku.libraries.config.values.ScoringExcellentPraiseAt
import com.sodogku.libraries.config.values.ScoringGreatPraiseAt
import com.sodogku.libraries.config.values.ScoringLivesBonusRate
import com.sodogku.libraries.config.values.ScoringNicePraiseAt
import com.sodogku.libraries.config.values.ScoringPerfectPraiseAt
import com.sodogku.libraries.config.values.ScoringSpeedMaxMultiplier
import com.sodogku.libraries.config.values.ScoringSpeedWindowMs
import com.sodogku.libraries.config.values.ScoringFivePawFraction
import com.sodogku.libraries.config.values.ScoringFourPawFraction
import com.sodogku.libraries.config.values.ScoringThreePawFraction
import com.sodogku.libraries.config.values.ScoringTwoPawFraction
import com.sodogku.libraries.flowroutines.testing.CoroutineTest
import com.sodogku.libraries.flowroutines.testing.recordingEvents
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.sodogku.libraries.levels.LevelDefinition
import com.sodogku.libraries.levels.LevelPacks
import com.sodogku.libraries.progress.LevelRecord
import com.sodogku.libraries.progress.LevelState
import com.sodogku.libraries.progress.ProgressRepository
import com.sodogku.libraries.progress.ScoreLedger
import com.sodogku.libraries.progress.SkipRepository
import com.sodogku.libraries.progress.SkipResult
import com.sodogku.libraries.progress.daily.DailyOutcome
import com.sodogku.libraries.progress.daily.DailyRepository
import com.sodogku.libraries.progress.daily.DailyResult
import com.sodogku.libraries.progress.daily.DailyStatus
import com.sodogku.libraries.progress.daily.FreezeOffer
import com.sodogku.libraries.progress.daily.FreezeResult
import com.sodogku.libraries.progress.daily.RestoreOffer
import com.sodogku.libraries.progress.daily.RestoreResult
import com.sodogku.libraries.achievements.Achievement
import com.sodogku.libraries.achievements.AchievementId
import com.sodogku.libraries.achievements.AchievementState
import com.sodogku.libraries.achievements.AchievementsRepository
import com.sodogku.libraries.achievements.LevelResult
import com.sodogku.libraries.achievements.PlayMode
import com.sodogku.libraries.achievements.Stat
import com.sodogku.libraries.achievements.Unlock
import com.sodogku.libraries.leaderboards.Leaderboard
import com.sodogku.libraries.leaderboards.Leaderboards
import com.sodogku.libraries.leaderboards.NoLeaderboards
import com.sodogku.libraries.leaderboards.WindowedScore
import com.sodogku.libraries.puzzle.Board
import com.sodogku.libraries.puzzle.HintFinder
import com.sodogku.libraries.puzzle.autoMarkedCells
import com.sodogku.libraries.scoring.Scoring
import com.sodogku.libraries.scoring.Standing
import com.sodogku.libraries.scoring.ScoringConfig
import com.sodogku.libraries.scoring.standingFor
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import com.sodogku.libraries.sodogku.AppCache
import com.sodogku.libraries.sodogku.AppData
import com.sodogku.libraries.sodogku.AppEvent
import com.sodogku.libraries.sodogku.AppEventBus
import com.sodogku.libraries.sodogku.AppEvents
import com.sodogku.libraries.sodogku.ConsumableRefillTo
import kotlin.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import com.sodogku.libraries.progress.streak.StreakPrompt
import com.sodogku.libraries.progress.streak.StreakRepository
import com.sodogku.libraries.progress.streak.StreakSummary

/**
 * The playing loop, driven through the view model the screen actually binds to.
 *
 * Everything a player can do to a board arrives here as a `GameAction`, so this
 * is the one place the rules meet each other: a tap that costs a bone, a bone
 * that reaches disk, a disk write that survives a kill, a clear that pays a
 * streak, an ad that refills what the clear did not. Most of the file is those
 * intersections rather than any single rule, which is why it is the size it is.
 * The section banners inside carry the requirement each run of tests came from.
 *
 * The fixture is a real `LevelPacks.campaign` level past [StarterDogLevel], a
 * real `Board`, a real `Scoring`, and a hand-rolled fake per repository. The
 * only things held still are the two clocks, because time of day is an input to
 * the badges and a test that read the wall clock would pass or fail by when it
 * ran.
 *
 * ### Not here
 *
 * Any decision that could be pulled out of the loop has been, and it is tested
 * where it was pulled out to, not again from this end. `lossFacts` and
 * `lossStats` are in `LossFactsTest`, the stuck detector in
 * `StruggleDetectorTest`, the rule chip in `BrokenRuleTest`, the hint sentence
 * in `HintSentenceTest`, the clock label in `ElapsedLabelTest`, the pace target
 * in `PaceAgainstTest`, the ad badge in `AdBadgeTest`, the empty-board note in
 * `EmptyBoardNoteTest` and the tutorial script in `TutorialBoardTest`. Which
 * dialog a state asks for is `GameDialogsTest`. A test here that only wants to
 * know what one of those returns is in the wrong file, and slower for it.
 *
 * Scoring arithmetic belongs to `:libraries:scoring` and the solver to
 * `:libraries:puzzle`. What this file asserts about either is the wiring: that
 * the configured rate is the one the board spends, and that the engine the hint
 * consults is the engine the board was built from.
 *
 * Events are asserted through `recordingEvents`, which plants a `LogTree` and
 * reads back what the board emitted. Name-level agreement between an event and
 * a dashboard is somebody else's guard, in `:libraries:telemetry:impl`.
 */
class GameViewModelTest : CoroutineTest() {

    /**
     * The default test level. Deliberately past [StarterDogLevel]: the early
     * levels open with a dog already placed and its auto-marks spread, which
     * makes them a bad fixture for testing the loop itself.
     */
    private val level: LevelDefinition = assertNotNull(LevelPacks.campaign.byId(PlainLevel))

    @Test
    fun loadsTheRequestedLevelAndStartsPlaying() = runUnitTest {
        val vm = viewModel()

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(PlainLevel, vm.state.level?.id)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
    }

    @Test
    fun aCorrectGuessPlacesADogAndScores() = runUnitTest {
        val vm = viewModel()

        vm.commit(cellFor(row = 0))

        assertEquals(1, vm.state.dogsPlaced)
        assertTrue(vm.state.score.total > 0)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
    }

    @Test
    fun aCorrectGuessAutoMarksTheRowColumnRegionAndNeighbours() = runUnitTest {
        val vm = viewModel()
        val cell = cellFor(row = 0)

        vm.commit(cell)

        val board = level.board
        val row = board.rowOf(cell)
        val col = board.colOf(cell)
        val marks = vm.state.autoMarks
        assertTrue((0 until board.size).filter { it != col }.all { board.cellAt(row, it) in marks })
        assertTrue((0 until board.size).filter { it != row }.all { board.cellAt(it, col) in marks })
        assertTrue(board.neighborsOf(cell).all { it in marks })
    }

    // ---- R8: what the game knows vs what the player is shown. ---------------
    //
    // The setting is presentation only. Every test below asserts one half of
    // that sentence: the board stops drawing the cascade, and nothing that
    // reasons about the puzzle notices.

    @Test
    fun withAutoMarkOffNothingIsDrawnAndTheDeductionIsUntouched() = runUnitTest {
        val vm = viewModel(cache = puristCache())
        val cell = cellFor(row = 0)

        vm.commit(cell)

        // The exact set the difficulty engine rated this level against. Asserted
        // by equality rather than by "not empty", because the claim is that the
        // setting cannot move a baked difficulty — and the deduction the engine
        // walks is this function's answer.
        val ruledOut = level.board.autoMarkedCells(vm.state.placed)
        assertTrue(ruledOut.isNotEmpty(), "a placement that rules nothing out is not a fixture")
        assertEquals(ruledOut, vm.state.autoMarks, "the game stopped deducting, not just drawing")
        assertTrue(vm.state.visibleAutoMarks.isEmpty(), "squares were crossed off anyway")
    }

    @Test
    fun withAutoMarkOnTheDrawnSetIsTheDeduction() = runUnitTest {
        // The companion to the test above, and the reason it is not vacuous:
        // both sets are non-empty here, so `visibleAutoMarks` emptying there is
        // the setting and not an empty board.
        val vm = viewModel(cache = assistedCache())

        vm.commit(cellFor(row = 0))

        assertTrue(vm.state.autoMarks.isNotEmpty())
        assertEquals(vm.state.autoMarks, vm.state.visibleAutoMarks)
    }

    @Test
    fun aCacheThatCannotBeReadStillOpensTheBoardWithTheCrossesOff() = runUnitTest {
        // The fallback, which is the one line here that no other test reaches:
        // `settings` is null and the read has to land on the same answer a
        // fresh install gets. Written `== true` rather than `!= false` for
        // exactly this, and the two are indistinguishable everywhere else.
        //
        // Getting it backwards would hand a player the assisted board only when
        // something had gone wrong, which is the sort of bug that gets reported
        // as "it sometimes plays itself".
        val vm = viewModel(cache = UnreadableAppCache())

        vm.commit(cellFor(row = 0))

        assertTrue(vm.state.autoMarks.isNotEmpty(), "a placement that rules nothing out is not a fixture")
        assertTrue(vm.state.visibleAutoMarks.isEmpty(), "a broken cache turned the crosses on")
    }

    @Test
    fun aBoardIsStillWinnableTheWayAPuristActuallyPlaysIt() = runUnitTest {
        // Played the way the setting asks for: place a dog, cross its
        // eliminations off by hand, carry on. `solve` alone would not exercise
        // this — the answer squares are never in the cascade, so a board can be
        // solved without ever touching one of these squares and the manual
        // marking path would go unchecked on the winning route.
        val vm = viewModel(cache = puristCache())
        vm.commit(cellFor(row = 0))
        val byHand = vm.state.autoMarks.filter { it !in vm.state.placedCells }.take(3)
        assertEquals(3, byHand.size, "the placement ruled out too little to mark")
        byHand.forEach { vm.note(it) }
        assertTrue(byHand.all { it in vm.state.manualMarks }, "the crosses were never made")

        (1 until level.size).forEach { row -> vm.commit(cellFor(row)) }

        assertEquals(GamePhase.Won, vm.state.phase)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "a clean solve cost a bone")
    }

    @Test
    fun theSettingSurvivesStartingTheBoardOver() = runUnitTest {
        // `startAttempt` builds a whole fresh `GameState`, so every display
        // setting has to be carried across by hand. The board that opens with
        // the ViewModel is covered by the settings flow landing a moment later;
        // a retry, the next level and a jump from the pane all happen long after
        // that flow has settled and `distinctUntilChanged` will not re-emit, so
        // a setting dropped here comes back on and nothing else notices.
        //
        // The assisted cache, and it has to be. `GameState.autoMarkVisible`
        // defaults to false, so a purist fixture asserting the crosses are off
        // after a retry cannot tell the setting being carried from the field
        // going missing altogether — which is the failure this is here for, and
        // the one it could not see for as long as it took the purist.
        val vm = viewModel(cache = assistedCache())

        vm.takeAction(GameAction.Retry)
        settle()
        vm.commit(cellFor(row = 0))

        assertTrue(vm.state.autoMarks.isNotEmpty(), "the fresh board deduced nothing")
        assertEquals(
            vm.state.autoMarks,
            vm.state.visibleAutoMarks,
            "starting over turned the crosses back off",
        )
    }

    @Test
    fun aSniffGivesTheSameAdviceWhicheverWayTheSettingIsSet() = runUnitTest {
        // The failure this exists to catch is silent. If the hint reasoned from
        // what is *drawn* rather than from what is *true*, turning the setting
        // off would quietly buy worse advice — worse advice for asking for less
        // help, which is the one trade this feature must not make.
        val shown = viewModel()
        val hidden = viewModel(cache = puristCache())
        listOf(shown, hidden).forEach { vm ->
            vm.commit(cellFor(row = 0))
            vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
            vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        }

        assertTrue(shown.state.hintCells.isNotEmpty(), "the sniff showed nothing to compare")
        assertEquals(shown.state.hintCells, hidden.state.hintCells)
        assertEquals(shown.state.sniffs, hidden.state.sniffs, "one of them paid a different price")
    }

    @Test
    fun withAutoMarkOffATapOnARuledOutSquareWritesThePlayersOwnCross() = runUnitTest {
        // With the crosses drawn, a tap on one of these clears it. With them
        // hidden the square reads as empty, so a tap has to do what a tap on an
        // empty square does — otherwise a whole swathe of the board silently
        // refuses the only free gesture in the game.
        val vm = viewModel(cache = puristCache())
        vm.commit(cellFor(row = 0))
        val ruledOut = vm.state.autoMarks.first { it !in vm.state.placedCells }

        vm.note(ruledOut)

        assertTrue(ruledOut in vm.state.manualMarks, "the tap did nothing")
        assertTrue(ruledOut !in vm.state.clearedMarks, "it cleared a cross that was never drawn")
    }

    @Test
    fun flippingTheSettingMidBoardChangesWhatIsDrawnAndNothingElse() = runUnitTest {
        // Observed rather than read once when the board opens: the gear opens a
        // real screen, so a player flips this and comes straight back.
        //
        // Starts off, which is where a fresh install starts, and runs the round
        // trip from there. Both edges are asserted, so neither direction can be
        // the one that silently does nothing.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        vm.commit(cellFor(row = 0))
        val deduced = vm.state.autoMarks
        assertTrue(deduced.isNotEmpty(), "a placement that rules nothing out is not a fixture")
        assertTrue(vm.state.visibleAutoMarks.isEmpty(), "the board crossed squares off unasked")

        cache.set(cache.get().copy(autoMarkEnabled = true))
        settle()

        assertEquals(deduced, vm.state.visibleAutoMarks, "turning it on drew nothing")

        cache.set(cache.get().copy(autoMarkEnabled = false))
        settle()

        assertTrue(vm.state.visibleAutoMarks.isEmpty(), "the crosses stayed on screen")
        assertEquals(deduced, vm.state.autoMarks, "the deduction moved with the setting")
    }

    // ---- S26: one gesture, a run of crosses. --------------------------------
    //
    // A drag is the marking gesture in bulk and nothing else. Every test that
    // asserts what a stroke *did* is paired with one asserting what it could not
    // do, because the whole reason this gesture is allowed to be loose — no
    // confirmation, no window, no aim — is that there is no version of it that
    // costs the player anything.

    @Test
    fun aDragCrossesOffEverySquareItTouches() = runUnitTest {
        val vm = viewModel(cache = puristCache())
        val squares = emptyCells(vm, 3)

        vm.drag(squares)

        assertEquals(squares.toSet(), vm.state.manualMarks)
    }

    @Test
    fun aDragThatStartsOnACrossClearsInsteadOfMarking() = runUnitTest {
        val vm = viewModel(cache = puristCache())
        val squares = emptyCells(vm, 3)
        vm.note(squares.first())

        vm.drag(squares)

        assertTrue(vm.state.manualMarks.isEmpty(), "a stroke off a cross has to rub out, not fill in")
    }

    /**
     * The one that makes the gesture aimable.
     *
     * A stroke that toggled each square as it reached it would erase its own
     * path the moment a thumb wandered back along it — and a thumb travelling
     * across a board wanders. The mode is decided once and then held, so going
     * back over a square that is already how the stroke wants it does nothing.
     */
    @Test
    fun aDragOverItsOwnPathDoesNotRubItOut() = runUnitTest {
        val vm = viewModel(cache = puristCache())
        val (first, second) = emptyCells(vm, 2)

        vm.drag(listOf(first, second, first))

        assertEquals(setOf(first, second), vm.state.manualMarks, "the stroke undid itself")
    }

    @Test
    fun aDragNeverPlacesADogAndNeverSpendsABone() = runUnitTest {
        // Straight over the square the dog actually goes on, which is the one
        // that would place if a stroke could commit, and over a square that
        // would cost a bone if it could.
        val vm = viewModel(cache = puristCache())
        val answer = cellFor(row = 0)
        val wrong = tappableWrongCell(vm)

        vm.drag(listOf(answer, wrong))

        assertEquals(0, vm.state.dogsPlaced, "a drag placed a dog")
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "a drag spent a bone")
        assertTrue(vm.state.wrongGuesses.isEmpty(), "a drag left a square red")
        assertEquals(setOf(answer, wrong), vm.state.manualMarks, "and it did not mark either")
    }

    @Test
    fun aDragLeavesPlacedDogsAndTheBoardsOwnCrossesAlone() = runUnitTest {
        // The crosses on, because with them off there is nothing here to skip:
        // this is the case where a stroke could wipe out a board's worth of
        // deduction in one swipe.
        val vm = viewModel(cache = assistedCache())
        val dog = cellFor(row = 0)
        vm.commit(dog)
        val drawn = vm.state.visibleAutoMarks.first { it !in vm.state.placedCells }
        val (mine, alsoMine) = emptyCells(vm, 2)

        vm.drag(listOf(mine, dog, drawn, alsoMine))

        assertEquals(1, vm.state.dogsPlaced, "the stroke moved a dog")
        assertTrue(dog !in vm.state.manualMarks, "it crossed off a square with a dog on it")
        assertTrue(drawn in vm.state.visibleAutoMarks, "it rubbed out the board's own cross")
        assertEquals(setOf(mine, alsoMine), vm.state.manualMarks, "and it skipped the squares it should have marked")
    }

    @Test
    fun aDragOverASquareThatCostABoneLeavesItExactlyAsItIs() = runUnitTest {
        // A red square is inert to a tap, so it is inert to a stroke: marking it
        // says nothing it does not already say, clearing it is refused
        // everywhere else in the game, and nudging it — which is what a tap does
        // — would fire a shake and a haptic for every red square a stroke
        // crossed, on a gesture that is meant to be free.
        val vm = viewModel(cache = puristCache())
        val red = tappableWrongCell(vm)
        vm.commit(red)
        val bones = vm.state.livesRemaining
        val shakes = vm.state.shakeNonce
        val ahead = emptyCells(vm, 1).first()

        // Straight off the red square, which is the start that decides both
        // halves of this: a red square is crossed off, so one allowed to set the
        // mode would turn the whole stroke into a clearing one and everything
        // after it would go untouched.
        vm.drag(listOf(red, ahead))

        assertTrue(red in vm.state.wrongGuesses, "the square stopped being red")
        assertTrue(red in vm.state.manualMarks, "the cross a bone paid for was rubbed out")
        assertTrue(ahead in vm.state.manualMarks, "the stroke never got going")
        assertEquals(bones, vm.state.livesRemaining, "crossing a red square cost another bone")
        assertEquals(shakes, vm.state.shakeNonce, "the stroke shook the board on its way past")
    }

    /**
     * A stroke that begins on a square it cannot touch has been told nothing
     * about what the player wants, so it waits.
     *
     * The crosses are on and the stroke starts on one of them: read as "the
     * first square is already crossed off", the whole gesture would be a
     * clearing stroke and every empty square after it would go untouched.
     */
    @Test
    fun theModeComesFromTheFirstSquareTheStrokeCanActOn() = runUnitTest {
        val vm = viewModel(cache = assistedCache())
        vm.commit(cellFor(row = 0))
        val drawn = vm.state.visibleAutoMarks.first { it !in vm.state.placedCells }
        val squares = emptyCells(vm, 2)

        vm.drag(listOf(drawn) + squares)

        assertEquals(squares.toSet(), vm.state.manualMarks, "the stroke started clearing and marked nothing")
    }

    @Test
    fun aTapRightAfterADragIsAFirstTapAndNotACommit() = runUnitTest {
        // The failure this exists to catch costs a bone. A tap arms the commit;
        // if a drag from that same square leaves it armed, the next tap inside
        // the double-tap window converts a gesture the player made with their
        // whole hand into a deliberate placement they never asked for.
        val vm = viewModel(cache = puristCache())
        val wrong = tappableWrongCell(vm)
        val neighbour = emptyCells(vm, 3).first { it != wrong }
        vm.takeAction(GameAction.CellTapped(wrong))
        settle()

        vm.drag(listOf(wrong, neighbour))
        vm.takeAction(GameAction.CellTapped(wrong))
        settle()

        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "the tap after the drag committed")
        assertTrue(wrong !in vm.state.wrongGuesses)
        assertTrue(wrong in vm.state.manualMarks, "and it should have written an ordinary cross")
    }

    @Test
    fun aDragOnAFinishedBoardChangesNothing() = runUnitTest {
        val vm = viewModel(cache = puristCache())
        solve(vm)
        assertEquals(GamePhase.Won, vm.state.phase)

        vm.drag(listOf(0, 1, 2))

        assertTrue(vm.state.manualMarks.isEmpty(), "a finished board took notes")
    }

    @Test
    fun aStrokeIsReportedOnceWithTheSquaresItActuallyChanged() = recordingEvents { events ->
        runUnitTest {
            // One event per gesture, not per square: the question this feature
            // was built to answer is whether anybody drags at all, and a
            // per-square event cannot tell four squares in one stroke from four
            // separate taps. The count is what reached the board, so the dog the
            // stroke crossed on its way past is not in it.
            val vm = viewModel(cache = puristCache())
            vm.commit(cellFor(row = 0))
            val squares = emptyCells(vm, 3)

            vm.drag(listOf(vm.state.placedCells.first()) + squares)

            assertEquals(3, events.single("game.drag")["squares"])
            assertEquals(true, events.single("game.drag")["marking"])
        }
    }

    @Test
    fun aDeliberatePlacementOnACrossedOffSquareStillCosts() = runUnitTest {
        // Reported from a device: "I tried to place a dog illegally and it
        // wouldn't let me fail, the double click did nothing." It did nothing,
        // silently, because `commit` returned early on any auto-marked square —
        // and a placed dog auto-marks its own row, column, region and
        // neighbours, which is exactly where an illegal placement lives.
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val marked = vm.state.autoMarks.first { it !in vm.state.placedCells }
        val livesBefore = vm.state.livesRemaining

        vm.commit(marked)

        assertEquals(livesBefore - 1, vm.state.livesRemaining, "a deliberate illegal placement has to cost")
        assertTrue(marked in vm.state.wrongGuesses, "and leave the square red")
    }

    @Test
    fun aSingleTapOnACrossedOffSquareStillCostsNothing() = runUnitTest {
        // The companion. Only the *deliberate* second tap is allowed to spend a
        // bone; a stray single tap must stay free, or the board becomes a
        // minefield.
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val marked = vm.state.autoMarks.first { it !in vm.state.placedCells }
        val livesBefore = vm.state.livesRemaining

        vm.note(marked)

        assertEquals(livesBefore, vm.state.livesRemaining)
        assertTrue(marked !in vm.state.wrongGuesses)
    }

    @Test
    fun aWrongGuessCostsALifeAndResetsTheCombo() = runUnitTest {
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val earned = vm.state.score.total

        vm.commit(tappableWrongCell(vm))

        assertEquals(ScoringConfig.MAX_LIVES - 1, vm.state.livesRemaining)
        assertEquals(0, vm.state.score.combo)
        assertEquals(earned, vm.state.score.total, "a strike must not take back points")
    }

    @Test
    fun theStrikeNonceChangesSoASecondWrongGuessShakesToo() = runUnitTest {
        // Two different squares, because a square that already cost a bone is
        // now inert — see `aSecondCommitOnASquareThatAlreadyCostABoneCostsNothing`.
        // This used to re-commit the same one, which was the behaviour rather
        // than the intent: what the nonce is for is making a *consecutive*
        // strike re-fire the shake, and consecutive strikes land on different
        // squares.
        val vm = viewModel()

        vm.commit(wrongCellIn(row = 0))
        val first = vm.state.strikeNonce
        vm.commit(wrongCellIn(row = 1))

        assertTrue(vm.state.strikeNonce != first, "a second wrong guess has to re-fire the shake")
    }

    @Test
    fun threeStrikesEndTheAttempt() = runUnitTest {
        val vm = viewModel()

        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }

        assertEquals(GamePhase.Lost, vm.state.phase)
        assertEquals(0, vm.state.livesRemaining)
    }

    @Test
    fun aWrongGuessSpendsAPersistedBone() = runUnitTest {
        // The count on disk is the count, so a strike has to reach it. Without
        // this write nothing else in R15 holds: a relaunch, a second board or a
        // process death would all hand the bone straight back.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        assertEquals(ConsumableRefillTo, cache.get().bones)

        vm.commit(wrongCellIn(row = 0))

        assertEquals(ConsumableRefillTo - 1, vm.state.livesRemaining)
        assertEquals(ConsumableRefillTo - 1, cache.get().bones)
    }

    @Test
    fun bonesDoNotComeBackByStartingALevel() = runUnitTest {
        // R15's headline. `startAttempt` set `livesRemaining` to `MAX_LIVES`
        // every time it ran, so the next level, a retry, a jump from the pane
        // and the daily each handed out a free set of three.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        repeat(2) { vm.commit(wrongCellIn(row = it)) }
        val left = vm.state.livesRemaining
        assertEquals(ConsumableRefillTo - 2, left, "the fixture has to actually cost bones")

        // Backwards, because the frontier is wherever this board is and a jump
        // forward would be refused before `startAttempt` ever ran.
        vm.takeAction(GameAction.GoToLevel(PlainLevel - 1))

        assertEquals(PlainLevel - 1, vm.state.level?.id, "and the level has to actually change")
        assertEquals(left, vm.state.livesRemaining, "a fresh board is not a refill")
        assertEquals(left, cache.get().bones)
    }

    @Test
    fun aFreshBoardOpensWithWhateverIsOnDisk() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 1))

        val vm = viewModel(cache = cache)

        assertEquals(1, vm.state.livesRemaining)
    }

    @Test
    fun aBoardOpenedAtZeroSaysNothingUntilThePlayerDoesSomething() = runUnitTest {
        // This used to open the bones dialog here, on the door, and SD-120 is
        // that line reported twice: a board nobody had touched, every time. The
        // offer did not go away, it moved — see the two tests below.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))

        val vm = viewModel(cache = cache)

        assertEquals(GamePhase.Playing, vm.state.phase, "the board is still markable")
        assertNull(vm.state.boosterPrompt, "the offer met the player at the door again")
    }

    @Test
    fun theFirstWrongGuessOnABoardOpenedAtZeroOffersBonesInsteadOfEndingIt() = runUnitTest {
        // The other half of SD-120, and the promise the door prompt was keeping:
        // a player still has to find out about bones *before* an attempt ends
        // because of them. A board opened at zero ends on its first wrong guess,
        // so this is the last moment the offer is worth anything.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(cache = cache)

        vm.commit(wrongCellIn(row = 0))

        assertEquals(Consumable.Bone, vm.state.boosterPrompt, "the wrong guess said nothing")
        assertEquals(GamePhase.Playing, vm.state.phase, "the attempt ended before the offer landed")
    }

    @Test
    fun turningDownTheOutOfBonesOfferEndsTheAttempt() = runUnitTest {
        // The loss is deferred by the offer, never cancelled by it. "Not now"
        // has to reach exactly the ending the strike would have.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(cache = cache)
        vm.commit(wrongCellIn(row = 0))

        vm.takeAction(GameAction.DismissBoosterPrompt)
        settle()

        assertEquals(GamePhase.Lost, vm.state.phase, "declining the offer left the board in limbo")
        assertEquals(0, vm.state.livesRemaining)
        assertEquals(0, cache.get().bones, "a negative holding would refill up to itself")
    }

    @Test
    fun takingTheOutOfBonesOfferKeepsTheAttemptAliveWithNoFailureRecorded() = recordingEvents { events ->
        runUnitTest {
            // Why the loss is deferred rather than taken and then revived. The
            // lose sheet's revive already restores the board, but it arrives
            // after `game.level_failed` and a `LevelResult` are on the record,
            // so a player who bought their way out of a board they never got to
            // play would still be carrying the failure.
            val cache = InMemoryAppCache()
            cache.set(AppData(bones = 0))
            val vm = viewModel(cache = cache)
            vm.commit(wrongCellIn(row = 0))

            vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Bone))
            settle()

            assertEquals(GamePhase.Playing, vm.state.phase, "the refill did not put the board back")
            assertEquals(ConsumableRefillTo, vm.state.livesRemaining)
            assertTrue(
                events.attributesOf("game.level_failed").isEmpty(),
                "an attempt the player bought out of was still recorded as failed",
            )
        }
    }

    @Test
    fun theOutOfBonesOfferIsMadeOncePerAttempt() = runUnitTest {
        // After a refill the player is in the ordinary three-strike game, where
        // the ending is the lose sheet and its revive. A second deferral here
        // would be an offer the player has already answered.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(cache = cache)
        vm.commit(wrongCellIn(row = 0))
        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Bone))
        settle()

        repeat(ConsumableRefillTo) { vm.commit(tappableWrongCell(vm)) }

        assertEquals(GamePhase.Lost, vm.state.phase, "the offer was made twice on one attempt")
    }

    @Test
    fun theBonesOfferReportsItselfAtBothEnds() = recordingEvents { events ->
        runUnitTest {
            // SD-120 could not be measured at all: the prompt emitted nothing,
            // so "how often does this fire and does anyone take it" was a
            // question only the owner playing the game could answer.
            val cache = InMemoryAppCache()
            cache.set(AppData(bones = 0))
            val vm = viewModel(cache = cache)

            vm.commit(wrongCellIn(row = 0))
            settle()
            vm.takeAction(GameAction.DismissBoosterPrompt)
            settle()

            assertEquals(
                listOf("out_of_bones"),
                events.attributesOf("game.booster_prompt_shown").map { it["trigger"] },
            )
            assertEquals(
                listOf("out_of_bones" to "dismissed"),
                events.attributesOf("game.booster_prompt_closed")
                    .map { it["trigger"] to it["outcome"] },
            )
        }
    }

    @Test
    fun aBoardFollowsTheCountAnotherBoardSpent() = runUnitTest {
        // The daily opens on its own route, so the campaign board sits on the
        // backstack while it is played. Two live ViewModels, one economy: the
        // one underneath has to follow, or its next strike writes a stale count
        // back over what the daily spent.
        val cache = InMemoryAppCache()
        val campaign = viewModel(cache = cache)
        val onTop = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), cache = cache)

        loseCurrent(onTop)

        assertEquals(0, onTop.state.livesRemaining)
        assertEquals(0, campaign.state.livesRemaining, "the board underneath has to follow")
    }

    @Test
    fun clearingALevelHandsTheScreenToAWaitingCeremony() = runUnitTest {
        val vm = viewModel(streak = SilentStreak(StreakPrompt.Intention))
        val events = eventsOf(vm)

        solveCurrent(vm)

        assertTrue(
            events.any { it is GameEvent.OpenStreakIntention },
            "the streak was owed a moment and never got it: $events",
        )
    }

    @Test
    fun aMilestoneCarriesTheRunItIsCelebrating() = runUnitTest {
        val vm = viewModel(streak = SilentStreak(StreakPrompt.Celebrate(streak = SEVEN_DAYS)))
        val events = eventsOf(vm)

        solveCurrent(vm)

        assertEquals(
            SEVEN_DAYS,
            events.filterIsInstance<GameEvent.OpenStreak>().single().streak,
            "the celebration was opened without the number it is about",
        )
    }

    @Test
    fun aBrokenRunCarriesTheRunThatEndedRatherThanTheOneLeft() = runUnitTest {
        // SD-127. The number the page has to print is the twelve that ended,
        // and it is the only one the streak page could not have worked out for
        // itself: the run it can see is the 1 standing today.
        val vm = viewModel(streak = SilentStreak(StreakPrompt.Lost(broken = TWELVE_DAYS)))
        val events = eventsOf(vm)

        solveCurrent(vm)

        assertEquals(
            TWELVE_DAYS,
            events.filterIsInstance<GameEvent.OpenLostStreak>().single().broken,
            "the player was never told what broke",
        )
        assertTrue(
            events.none { it is GameEvent.OpenStreak },
            "a lost run opened the celebration as well, so the player got two pages: $events",
        )
    }

    @Test
    fun openingTheStreakFromThePaneCarriesNothingToCelebrate() = runUnitTest {
        // The number is what the streak page animates on, so a tap that carried
        // one would make the page perform at a player who only went to look at
        // it. The tap happens *after* a clear on purpose: that is when the run
        // is sitting on state, ready to be picked up by a plausible-looking
        // `streak = state.dailyStreak`, and it is the only moment the mistake is
        // reachable at all.
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel, streak = SEVEN_DAYS),
            streak = SilentStreak(StreakPrompt.Celebrate(streak = SEVEN_DAYS)),
        )
        val events = eventsOf(vm)

        solveCurrent(vm)
        vm.takeAction(GameAction.OpenStreak)

        val opened = events.filterIsInstance<GameEvent.OpenStreak>()
        assertEquals(
            SEVEN_DAYS,
            opened.first().streak,
            "the clear opened no ceremony, so the tap below proves nothing",
        )
        assertEquals(
            0,
            opened.last().streak,
            "the level pane opened the streak page as a ceremony",
        )
    }

    @Test
    fun aQuietStreakNeverInterruptsAWin() = runUnitTest {
        // The overwhelmingly common case, and the one that would be most
        // annoying to get wrong: a full-screen page after every clear.
        val vm = viewModel(streak = SilentStreak(StreakPrompt.None))
        val events = eventsOf(vm)

        solveCurrent(vm)

        assertTrue(events.any { it == GameEvent.Won }, "the level was never won, so this proves nothing")
        assertTrue(
            events.none {
                it is GameEvent.OpenStreak ||
                    it is GameEvent.OpenStreakIntention ||
                    it is GameEvent.OpenLostStreak
            },
            "a streak with nothing to say still took the screen: $events",
        )
    }

    @Test
    fun clearingTheDailyCelebratesTheStreakLikeAnyOtherBoard() = runUnitTest {
        // It used to be excluded, back when the streak *was* the daily and a
        // celebration over the daily's own recap was two pages about one board.
        // Now that any board feeds the streak, excluding the daily would make
        // the one board a player came back specifically to do the only one that
        // never acknowledged their run.
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel),
            streak = SilentStreak(StreakPrompt.Celebrate(streak = SEVEN_DAYS)),
        )
        val events = eventsOf(vm)

        solveCurrent(vm)

        assertTrue(events.any { it == GameEvent.Won }, "the daily was never won, so this proves nothing")
        assertTrue(
            events.any { it is GameEvent.OpenStreak },
            "the daily did not celebrate the streak it just fed: $events",
        )
    }

    @Test
    fun everyClearedBoardMarksTheDayWhicheverBoardItWas() = runUnitTest {
        // The write the streak is folded from. It has to happen for a campaign
        // board too, which is the whole point of the decoupling: six campaign
        // clears on a Tuesday used to do nothing for a streak.
        val recording = SilentStreak(StreakPrompt.None)

        solveCurrent(viewModel(streak = recording))

        assertEquals(1, recording.boardsRecorded, "a campaign clear did not count as turning up")
    }

    @Test
    fun aSniffProposesCrossesRatherThanApplyingThem() = runUnitTest {
        // The charge buys a proposal. Applying it without asking would take the
        // decision away, and the player would have no way to see what changed.
        val vm = viewModel()

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()

        assertTrue(vm.state.hintCells.isNotEmpty(), "the sniff proposed nothing, so this proves nothing")
        assertTrue(
            vm.state.hintCells.none { it in vm.state.manualMarks },
            "the sniff crossed squares off without being asked",
        )
    }

    @Test
    fun aSniffSaysWhatProvedIt() = runUnitTest {
        // The crosses without the sentence are the game saying trust me, which
        // is the one thing a deduction puzzle cannot afford to say.
        val vm = viewModel(levelId = MixedReasonLevel)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()

        assertTrue(vm.state.hintCells.isNotEmpty(), "the sniff proposed nothing, so this proves nothing")
        val reason = assertNotNull(vm.state.hintReason, "the sniff crossed squares off and said nothing")
        // Not a mirror of the ViewModel's own arithmetic. This asks the engine
        // the question the sheet is about to answer for the player: is every
        // square it lit one this reasoning actually shut? A reveal assembled
        // from the whole batch and labelled with one technique passes every
        // count-based assertion and fails this one.
        val batch = HintFinder.ruledOutCells(
            assertNotNull(vm.state.level).board,
            vm.state.placed,
            limit = WHOLE_BATCH,
        )
        // The premise, checked rather than assumed. A regenerated pack moves
        // every board under its id, and on a board with one technique in it the
        // assertion below passes whatever the sniff lights.
        assertTrue(
            batch.map { it.technique }.distinct().size > 1,
            "level $MixedReasonLevel has one reason in it now, so this test cannot fail",
        )
        val proved = batch.filter { it.technique == reason }.map { it.cell }.toSet()
        assertEquals(
            emptySet(),
            vm.state.hintCells - proved,
            "$reason did not prove every square the sniff crossed",
        )
    }

    @Test
    fun theSentenceLeavesWithTheSquares() = runUnitTest {
        // Both exits, in one test, because the failure is the same shape either
        // way: a reason outliving its squares is a sentence about a board that
        // has moved on, and the next sniff that finds nothing would show it.
        listOf(GameAction.ApplyHint, GameAction.DiscardHint).forEach { exit ->
            val vm = viewModel()
            vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
            vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
            settle()
            assertNotNull(vm.state.hintReason, "nothing was proposed, so $exit proves nothing")

            vm.takeAction(exit)
            settle()

            assertNull(vm.state.hintReason, "$exit left the reason on screen")
        }
    }

    @Test
    fun keepingTheProposalTurnsItIntoThePlayersOwnCrosses() = runUnitTest {
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        val proposed = vm.state.hintCells
        assertTrue(proposed.isNotEmpty(), "nothing was proposed")

        vm.takeAction(GameAction.ApplyHint)
        settle()

        assertTrue(vm.state.manualMarks.containsAll(proposed), "the accepted squares were not crossed off")
        assertTrue(vm.state.hintCells.isEmpty(), "the proposal stayed on screen after being accepted")
    }

    @Test
    fun leavingTheProposalMarksNothing() = runUnitTest {
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        val marksBefore = vm.state.manualMarks
        assertTrue(vm.state.hintCells.isNotEmpty(), "nothing was proposed")

        vm.takeAction(GameAction.DiscardHint)
        settle()

        assertEquals(marksBefore, vm.state.manualMarks, "declining the hint still crossed squares off")
        assertTrue(vm.state.hintCells.isEmpty())
    }

    @Test
    fun anAcceptedProposalSurvivesBeingForceQuit() = runUnitTest {
        // `applyHint` goes through `updateBoard` for this reason. Losing help
        // the player spent a sniff on and then explicitly accepted would be
        // worse than losing an unaccepted proposal.
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        first.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        first.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        val proposed = first.state.hintCells
        assertTrue(proposed.isNotEmpty(), "nothing was proposed")
        first.takeAction(GameAction.ApplyHint)
        settle()

        val resumed = viewModel(cache = cache)

        assertTrue(
            resumed.state.manualMarks.containsAll(proposed),
            "the crosses the player accepted were gone after a relaunch",
        )
    }

    @Test
    fun tappingADogThatIsAlreadyThereShakesInsteadOfDoingNothing() = runUnitTest {
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val placedCell = vm.state.placedCells.first()
        val before = vm.state.shakeNonce

        vm.note(placedCell)

        assertTrue(vm.state.shakeNonce > before, "the tap was ignored silently")
        assertEquals(placedCell, vm.state.shakeCell)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "a refused tap cost a bone")
        assertTrue(placedCell !in vm.state.manualMarks, "a refused tap wrote a cross")
    }

    @Test
    fun aRefusedTapStopsExplainingTheLastRealMistake() = runUnitTest {
        // `brokenRule` reads `strikeCell`. Leaving it set through a refused tap
        // would keep a rule chip outlined next to a tap that broke no rule.
        val vm = viewModel()
        vm.commit(wrongCellIn(row = 0))
        assertTrue(vm.state.strikeCell != null, "the wrong guess was never diagnosed")
        vm.commit(cellFor(row = 1))
        val placedCell = vm.state.placedCells.first()

        vm.note(placedCell)

        assertEquals(null, vm.state.strikeCell, "a refused tap left a stale rule explanation up")
    }

    @Test
    fun aRealStrikeStillShakesAndStillDiagnoses() = runUnitTest {
        // The other half. Routing every refusal through `nudge` would be easy
        // to over-apply until a genuine wrong guess stopped explaining itself.
        val vm = viewModel()
        val before = vm.state.shakeNonce

        vm.commit(wrongCellIn(row = 0))

        assertTrue(vm.state.shakeNonce > before, "a wrong guess did not shake")
        assertEquals(wrongCellIn(row = 0), vm.state.strikeCell, "a wrong guess did not diagnose")
    }

    @Test
    fun aCorrectPlacementStopsExplainingTheLastWrongGuess() = runUnitTest {
        val vm = viewModel()
        vm.commit(wrongCellIn(row = 0))
        assertNotNull(vm.state.strikeCell, "the wrong guess was never diagnosed")

        vm.commit(cellFor(row = 1))

        assertNull(vm.state.strikeCell, "a dog landed and the board was still explaining a mistake")
    }

    @Test
    fun aCorrectPlacementNextToAnOldWrongGuessLightsNoRuleChip() = runUnitTest {
        // The device report, reproduced. `brokenRule` re-derives its answer from
        // `strikeCell` against the placements *as they stand*, so a strike cell
        // nobody cleared was re-diagnosed against every dog that landed after
        // it. Put the dog next door to it and the adjacency chip lit on the move
        // that was right — which is what "I placed a dog correctly and saw dogs
        // cannot touch highlight red" is.
        val vm = viewModel()
        val nextDog = cellFor(row = 1)
        vm.commit(wrongCellTouching(nextDog, row = 0))
        vm.commit(nextDog)

        assertNull(brokenRule(vm.state), "a correct placement lit a rule chip")
    }

    // ---- S18: knowing when the player is stuck, and saying so once. ---------

    @Test
    fun aWrongGuessAsksTheBoostersForAttention() = runUnitTest {
        val vm = viewModel()
        assertFalse(vm.state.nudgeBoosters, "a board opened already nagging")

        vm.commit(wrongCellIn(row = 0))
        vm.tick()

        assertTrue(vm.state.nudgeBoosters, "a wrong guess went unnoticed")
    }

    @Test
    fun aPlayerHoldingNothingIsExactlyWhoTheOfferIsFor() = runUnitTest {
        // The old gate was `sniffs > 0`, which hid the attractor from everyone
        // who had run out. Tapping an empty booster opens the prompt whose
        // primary button is an ad that refills it, so the empty-handed player is
        // the one with something to gain from being shown it.
        val vm = viewModel(cache = emptyHandedCache())
        assertEquals(0, vm.state.sniffs, "the fixture is meant to be out of everything")

        vm.commit(wrongCellIn(row = 0))
        vm.tick()

        assertTrue(vm.state.nudgeBoosters, "the offer was hidden from the player who needed it")
    }

    @Test
    fun sittingStillOnTheBoardAsksForAttention() = runUnitTest {
        // No mistakes, nothing spent, plenty of bones — invisible to the strike
        // counting this replaced, and the commonest way to be stuck.
        val vm = viewModel()
        vm.note(emptyCells(vm, count = 1).first())

        clock += Staring
        vm.tick()

        assertTrue(vm.state.nudgeBoosters, "ten seconds of nothing went unnoticed")
    }

    @Test
    fun aPlacementStopsTheBoostersAsking() = runUnitTest {
        val vm = viewModel()
        vm.commit(wrongCellIn(row = 0))
        vm.tick()
        assertTrue(vm.state.nudgeBoosters)

        vm.commit(cellFor(row = 1))

        assertFalse(
            vm.state.nudgeBoosters,
            "the button kept beating through the move that unstuck the player",
        )
    }

    @Test
    fun theAttractorGoesQuietWithoutWaitingToBeUnstuck() = runUnitTest {
        // The nag guard. The player is still stuck — no dog since the wrong
        // guess — and the button has to stop anyway.
        val vm = viewModel()
        vm.commit(wrongCellIn(row = 0))
        vm.tick()
        assertTrue(vm.state.nudgeBoosters)

        clock += ABurst
        vm.tick()

        assertFalse(vm.state.nudgeBoosters, "the attractor ran for as long as the player was stuck")
    }

    @Test
    fun aFreshAttemptOpensWithoutTheLastOnesStruggle() = runUnitTest {
        // Three wrong guesses and a lost board, then Start over. The new attempt
        // has been going for no time and has had nothing go wrong on it; opening
        // it with the button already beating would be the old permanent-gate bug
        // with extra steps.
        val vm = viewModel()
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }
        vm.tick()
        vm.takeAction(GameAction.RefillBones)
        settle()

        vm.takeAction(GameAction.Retry)
        settle()
        vm.tick()

        assertFalse(vm.state.nudgeBoosters, "the new board inherited the old board's struggle")
    }

    @Test
    fun aBoardResumedWithTimeOnItDoesNotNagOnTheFirstCross() = runUnitTest {
        // A relaunch onto a board with five minutes on it. The detector reads
        // the attempt clock, which resumes at the saved elapsed, so a detector
        // reset to zero sees the whole pre-resume span as a run with no dog in
        // it and beats the Locate button on the tick after the first cross.
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        first.commit(cellFor(row = 0))
        clock += FiveMinutesIn
        first.note(emptyCells(first, count = 1).first())
        val saved = assertNotNull(cache.get().boardInProgress)
        assertTrue(
            saved.elapsedMs >= FiveMinutesIn.inWholeMilliseconds,
            "the fixture never put five minutes on the saved board",
        )

        val resumed = viewModel(cache = cache)
        resumed.note(emptyCells(resumed, count = 1).first())
        resumed.tick()

        assertFalse(
            resumed.state.nudgeBoosters,
            "a board resumed five minutes in nagged on its first cross",
        )
    }

    @Test
    fun theRehearsalBoardNeverNags() = runUnitTest {
        // The lesson *instructs* a wrong guess, and it is teaching a booster of
        // its own two steps later. A button beating through a coach mark is the
        // tutorial arguing with itself.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
        assertTrue(vm.state.isRehearsal, "the fixture never entered the rehearsal")

        // The wrong guess the lesson asks for. It costs no bone here, but it
        // reaches the detector like any other, so the guard has to be what stops
        // the button — a rehearsal that simply never got stuck would let a
        // missing guard pass.
        val open = assertNotNull(vm.state.level)
        val row = 1
        val col = (0 until open.size).first { it != open.solution[row] }
        vm.commit(open.board.cellAt(row, col))
        vm.tick()

        assertFalse(vm.state.nudgeBoosters, "the tutorial argued with itself")
    }

    // ---- SD-51: the board with no dog on it, explained once. ----------------

    @Test
    fun anEmptyBoardSaysSoOnceThePlayerHasHadTimeToLookAtIt() = runUnitTest {
        // The report this closes: a board that opens with nothing placed reads
        // as a board that failed to load, and nothing on it said otherwise.
        val cache = taughtCache()
        val vm = viewModel(cache = cache)
        assertNull(vm.state.starterDogCell, "the fixture is meant to open empty")

        vm.tick()
        assertNull(vm.state.warning, "the card landed on a board still drawing itself")

        clock += Reading
        vm.tick()

        assertEquals(GameWarning.EmptyBoard, vm.state.warning)
        assertTrue(cache.get().hasSeenEmptyBoardNote, "the showing was not written down")

        vm.takeAction(GameAction.DismissWarning)
        settle()
        assertNull(vm.state.warning, "the card could not be dismissed")

        // And it stays dismissed on this board, which is a different claim from
        // the one the test below makes. That one builds a second ViewModel, so
        // it re-reads the flag from disk and proves the write; the field is what
        // answers the next tick, and `state` lags `updateState` by a dispatch —
        // so with the field write gone the card comes straight back here, every
        // tick, until the player touches the board.
        clock += Reading
        vm.tick()
        assertNull(vm.state.warning, "the same board explained itself twice")
    }

    @Test
    fun theEmptyBoardIsExplainedOnceAndNeverAgain() = runUnitTest {
        val cache = taughtCache()
        val first = viewModel(cache = cache)
        clock += Reading
        first.tick()
        assertEquals(GameWarning.EmptyBoard, first.state.warning)

        // A second board on the same install, which is the shape the flag has to
        // survive: a field alone would come back false on the next launch and a
        // disk read alone would race the write that just happened.
        val second = viewModel(levelId = PlainLevel + 1, cache = cache)
        clock += Reading
        second.tick()

        assertNull(second.state.warning, "the same install was told twice")
    }

    @Test
    fun aBoardThatCameWithADogIsNotToldItIsEmpty() = runUnitTest {
        // On a board that has a starter dog the sentence is a lie, and spending
        // the one showing on it costs the player the board it was written for.
        val cache = taughtCache()
        val vm = viewModel(levelId = StarterDogLevel, cache = cache)
        assertNotNull(vm.state.starterDogCell, "the fixture never got its dog")

        clock += Reading
        vm.tick()

        assertNull(vm.state.warning)
        assertFalse(cache.get().hasSeenEmptyBoardNote, "the one showing was spent on a full board")
    }

    @Test
    fun theRehearsalBoardIsNeverToldItIsEmpty() = runUnitTest {
        // The rehearsal always opens with a dog, so the board check excludes it
        // as well. It is asserted here because the rehearsal is not a campaign
        // board at all: nothing that happens once per install should be spent on
        // a demo the player did not choose to play.
        val cache = untaughtCache()
        val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)
        assertTrue(vm.state.isRehearsal, "the fixture never entered the rehearsal")

        clock += Reading
        vm.tick()

        assertNull(vm.state.warning)
        assertFalse(cache.get().hasSeenEmptyBoardNote, "the one showing was spent on the tutorial")
    }

    @Test
    fun theDailyIsNeverToldItIsEmpty() = runUnitTest {
        // Every daily board is empty — the packs share a number line and the
        // starter dog is a position on the campaign curve — so a daily would
        // always win the race to be the first empty board, and would explain a
        // rule the player has not met yet.
        val cache = taughtCache()
        val vm = viewModel(
            levelId = DailyLevel,
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel),
            cache = cache,
        )
        assertNull(vm.state.starterDogCell, "the daily is meant to open empty")

        clock += Reading
        vm.tick()

        assertNull(vm.state.warning)
        assertFalse(cache.get().hasSeenEmptyBoardNote)
    }

    @Test
    fun aPlayerWhoHasAlreadyStartedIsNotInterrupted() = runUnitTest {
        // Somebody who has crossed a square off has worked out that the board is
        // real. Saying so over the top of that is worse than saying nothing —
        // and it does not count as shown, so the next empty board still can.
        val cache = taughtCache()
        val vm = viewModel(cache = cache)
        vm.note(emptyCells(vm, count = 1).first())

        clock += Reading
        vm.tick()

        assertNull(vm.state.warning)
        assertFalse(
            cache.get().hasSeenEmptyBoardNote,
            "the showing was banked against a card nobody was shown",
        )
    }

    @Test
    fun theFlagIsNotWrittenUntilTheCardIsOnScreen() = runUnitTest {
        // Written on open, the one showing would be spent by every empty board
        // the player passed through before the card ever appeared — including
        // the ones they solved in under four seconds.
        val cache = taughtCache()
        val vm = viewModel(cache = cache)

        vm.tick()

        assertNull(vm.state.warning)
        assertFalse(cache.get().hasSeenEmptyBoardNote, "opening the board spent the showing")
    }

    // ---- S19: the clock under the board. ------------------------------------

    @Test
    fun theClockRunsWhileThePlayerSitsStill() = runUnitTest {
        // The whole point of the label: a player who is not touching anything
        // still watches the seconds go by. Nothing else on this screen moves
        // without an action.
        val vm = viewModel()
        assertEquals(0L, vm.elapsed.value)

        clock += Thinking
        vm.tick()

        assertEquals(Thinking.inWholeMilliseconds, vm.elapsed.value)
    }

    @Test
    fun theClockIsNotOnTheBoardState() = runUnitTest {
        // `GameState` is unstable to Compose, so a clock on it would recompose
        // the whole board — a hundred cells — once a second for a five-character
        // label. Mid-attempt the field stays where `startAttempt` left it.
        val vm = viewModel()

        clock += Thinking
        vm.tick()

        assertEquals(0L, vm.state.elapsedMs, "the tick leaked into the board state")
    }

    @Test
    fun theClockUnderTheBoardStopsWhileTheAppIsAway() = runUnitTest {
        val lifecycle = HandDrivenAppEvents()
        val vm = viewModel(lifecycle = lifecycle)
        clock += Thinking
        vm.tick()
        val onScreen = vm.elapsed.value

        lifecycle.background()
        settle()
        clock += AnHourAway
        vm.tick()

        assertEquals(onScreen, vm.elapsed.value, "an hour in a pocket was charged to the puzzle")
    }

    @Test
    fun aFreshAttemptRestartsTheClock() = runUnitTest {
        val vm = viewModel()
        clock += Thinking
        vm.tick()
        assertTrue(vm.elapsed.value > 0)

        vm.takeAction(GameAction.Retry)
        settle()

        assertEquals(0L, vm.elapsed.value, "the new attempt inherited the last one's clock")
    }

    // ---- SD-17: the time to beat on a replay. -------------------------------

    @Test
    fun reopeningAClearedLevelCarriesItsBestTimeAsTheTarget() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)

        val vm = viewModel(progress = progress)

        assertEquals(PreviousBest, vm.state.targetTimeMs)
    }

    @Test
    fun aLevelNobodyHasClearedShowsNoTargetAtAll() = runUnitTest {
        // A first clear shows nothing rather than an empty state. The record
        // holds zero, and zero on a level record means "never cleared" — a
        // target of 0:00 would be one the player is already past on the first
        // frame.
        val progress = InMemoryProgress()
        progress.onAttemptStarted(PlainLevel)

        val vm = viewModel(progress = progress)

        assertEquals(0L, vm.state.targetTimeMs)
        assertEquals(Pace.None, paceAgainst(vm.elapsed.value, vm.state.targetTimeMs))
    }

    @Test
    fun theDailyHasNoTimeToBeat() = runUnitTest {
        // One attempt per day, so there is no replay for a target to be about,
        // and the two packs share a number line: campaign 200's best time on
        // daily 200's board would be a time set on a different puzzle.
        val progress = InMemoryProgress()
        progress.onCompleted(DailyLevel, score = 900, paws = 3, timeMs = PreviousBest)

        val vm = viewModel(
            levelId = DailyLevel,
            isDaily = true,
            progress = progress,
            daily = FakeDaily(levelId = DailyLevel),
        )

        assertEquals(0L, vm.state.targetTimeMs)
    }

    @Test
    fun movingToALevelWithNoBestTimeDropsTheTarget() = runUnitTest {
        // `startAttempt` builds a fresh state rather than copying one, so this
        // is a test that the new board *names* its target rather than inheriting
        // the last one's. A stale target is the worst failure this feature has:
        // the board would ask a player to beat a time set on another puzzle.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)
        assertEquals(PreviousBest, vm.state.targetTimeMs)

        vm.takeAction(GameAction.GoToLevel(PlainLevel + 1))
        settle()

        assertEquals(PlainLevel + 1, vm.state.level?.id, "the fixture never left the first level")
        assertEquals(0L, vm.state.targetTimeMs, "the target followed the player to a fresh level")
    }

    @Test
    fun theClockCrossesTheTargetOnceAndStaysThere() = runUnitTest {
        // The mark is derived from the clock rather than fired at the crossing,
        // which is what makes "exactly once" a property of the type instead of
        // a flag somebody has to reset. Read at three points across the run.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)
        val target = vm.state.targetTimeMs

        assertEquals(Pace.Inside, paceAgainst(vm.elapsed.value, target))

        clock += Thinking
        vm.tick()
        assertEquals(Pace.Inside, paceAgainst(vm.elapsed.value, target), "$Thinking is inside $target")

        clock += Thinking + Thinking
        vm.tick()
        assertEquals(Pace.Past, paceAgainst(vm.elapsed.value, target))

        clock += Thinking
        vm.tick()
        assertEquals(Pace.Past, paceAgainst(vm.elapsed.value, target), "the mark came back off")
    }

    @Test
    fun anHourInAPocketIsNotChargedAgainstTheTarget() = runUnitTest {
        // The clock the comparison reads is the same one the label draws, and
        // that one stops when the app goes away. Without this a player who took
        // a phone call would come back to a board that had missed a time they
        // were comfortably inside.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val lifecycle = HandDrivenAppEvents()
        val vm = viewModel(progress = progress, lifecycle = lifecycle)

        clock += Thinking
        lifecycle.background()
        settle()
        clock += AnHourAway

        // Read *while the app is away*, which is the half that a fold-on-resume
        // gets right for free. A board left backgrounded is still ticking from
        // the screen's point of view, and the target is what it would be
        // measured against on the way back in.
        vm.tick()
        assertEquals(
            Pace.Inside,
            paceAgainst(vm.elapsed.value, vm.state.targetTimeMs),
            "the hour was charged to the puzzle while the app was in a pocket",
        )

        lifecycle.foreground()
        settle()
        vm.tick()
        assertEquals(Pace.Inside, paceAgainst(vm.elapsed.value, vm.state.targetTimeMs))
    }

    @Test
    fun spendingABoosterDoesNotStopTheClockAgainstTheTarget() = runUnitTest {
        // A decision, not an oversight: the time is what the run took, and the
        // help it leaned on is already priced in the score. A booster that
        // bought seconds would make the fastest route through a level "open the
        // sniff prompt and think in it".
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        settle()
        clock += Thinking + Thinking + Thinking
        vm.takeAction(GameAction.DismissBoosterPrompt)
        settle()
        vm.tick()

        assertEquals(Pace.Past, paceAgainst(vm.elapsed.value, vm.state.targetTimeMs))
    }

    @Test
    fun aWinLeavesTheTargetOnTheTimeItReplaced() = runUnitTest {
        // The win writes this very run to the record, so a target re-read after
        // the write would be the time the player just set — and the sheet would
        // compare the run against itself and never report a new best.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)

        clock += Thinking
        solve(vm)

        assertEquals(PreviousBest, vm.state.targetTimeMs)
        assertTrue(
            vm.state.beatBestTime,
            "a $Thinking run beat a $PreviousBest best and the sheet was not told",
        )
    }

    @Test
    fun aRunThatMissedTheTargetIsNotToldItSetANewBest() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)

        clock += Thinking + Thinking + Thinking + Thinking
        solve(vm)

        assertFalse(vm.state.beatBestTime)
    }

    @Test
    fun aFirstClearClaimsNoRecordItNeverHad() = runUnitTest {
        // Nothing rather than an empty state, at the end of the run as well as
        // during it. There was no time to beat, so "New best" would be the sheet
        // reporting a comparison that never happened.
        val vm = viewModel()

        solve(vm)

        assertEquals(GamePhase.Won, vm.state.phase)
        assertFalse(vm.state.beatBestTime)
    }

    @Test
    fun aBoardStillBeingPlayedHasBeatenNothingYet() = runUnitTest {
        // `elapsedMs` on the state is not the live clock — mid-attempt it holds
        // whatever the board was resumed from — so the comparison is only
        // meaningful once the run is over.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 900, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)

        clock += Thinking
        vm.tick()

        assertFalse(vm.state.beatBestTime, "an unfinished run was reported as a new best")
    }

    @Test
    fun aSlowerReplayKeepsTheScoreItAlreadyBanked() = runUnitTest {
        // What a beating replay does to `best_score`: nothing. Each metric on
        // the record is judged on its own, so chasing the clock can lower the
        // time without costing the player the score, the paws, or the slice of
        // their lifetime total this board pays.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = HighScore, paws = 3, timeMs = PreviousBest)
        val vm = viewModel(progress = progress)

        clock += Thinking
        solve(vm)

        val record = progress.record(PlainLevel)
        assertTrue(
            vm.state.attemptScore < HighScore,
            "the fixture has to bank less than the record, or there is nothing to protect",
        )
        assertEquals(HighScore, record.bestScore)
        assertEquals(vm.state.elapsedMs, record.bestTimeMs, "the faster run should still take the clock")
    }

    @Test
    fun aSecondCommitOnASquareThatAlreadyCostABoneCostsNothing() = runUnitTest {
        // The mirror of the bug that started this review. That one was `commit`
        // refusing too much; this is `commit` refusing too little, in the one
        // place the refusal was load-bearing.
        //
        // The first tap on a red square did nothing, which is exactly what makes
        // a player tap again, and the second tap reached `commit` and spent
        // another bone on a square they had already been told was wrong.
        val vm = viewModel()
        val wrong = wrongCellIn(row = 0)
        vm.commit(wrong)
        val afterFirst = vm.state.livesRemaining
        assertTrue(afterFirst < ConsumableRefillTo, "the first wrong guess did not cost a bone")

        vm.commit(wrong)

        assertEquals(afterFirst, vm.state.livesRemaining, "committing a red square again cost another bone")
        assertEquals(GamePhase.Playing, vm.state.phase)
    }

    @Test
    fun aRedSquareIsInertToASingleTapToo() = runUnitTest {
        // The other half. Guarding only the commit would leave the single tap
        // writing a manual cross over a square that already carries a red one.
        val vm = viewModel()
        val wrong = wrongCellIn(row = 0)
        vm.commit(wrong)
        // The commit is itself two taps, and the first of them already wrote a
        // manual cross, so the interesting assertion is that nothing *changes*
        // rather than that the set is empty.
        val before = vm.state.manualMarks

        vm.note(wrong)

        assertEquals(before, vm.state.manualMarks, "a tap on a red square changed the marks")
    }

    @Test
    fun onMarkedSaysWhetherTheSquareWasCrossedOffBeforeThePlayerStarted() = recordingEvents { events ->
        runUnitTest {
            // `on_marked` asks whether the crosses are reading as "ruled out".
            // It was read at the commit site, which runs on the *second* tap,
            // so it reported what the first tap had just done: true on a plain
            // empty square, false on a crossed-off one. Exactly inverted, and
            // pinned at nearly 100% either way.
            val vm = viewModel()

            vm.commit(wrongCellIn(row = 0))

            assertEquals(
                false,
                events.single("game.commit")["on_marked"],
                "a plain empty square was reported as already crossed off",
            )
        }
    }

    @Test
    fun onMarkedIsTrueWhenThePlayerCommitsOnASquareTheBoardCrossedOff() = recordingEvents { events ->
        runUnitTest {
            // The companion, and the one that makes the assertion above mean
            // something: a test that only ever saw `false` would pass against a
            // hardcoded `false`. Needs the crosses on, since the board does not
            // draw any by default and `on_marked` is about a square the player
            // could see was ruled out.
            val vm = viewModel(cache = assistedCache())
            vm.commit(cellFor(row = 0))
            val autoMarked = vm.state.visibleAutoMarks.first { it !in vm.state.placedCells }

            vm.commit(autoMarked)

            assertEquals(
                true,
                events.attributesOf("game.commit").last()["on_marked"],
                "a square the board had crossed off was reported as clean",
            )
        }
    }

    @Test
    fun theFirstDailyVisitExplainsItselfAndTheSecondDoesNot() = runUnitTest {
        // The explainer answers the question players actually ask about the
        // daily: whether today's board costs them anything in the campaign. It
        // is worth showing once and actively annoying to show twice.
        val cache = InMemoryAppCache()

        val first = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), cache = cache)
        assertTrue(first.state.showDailyIntro, "a player who has never seen the daily was told nothing")
        first.takeAction(GameAction.DailyIntroDismissed)
        assertFalse(first.state.showDailyIntro, "closing it left it open")

        val second = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), cache = cache)
        assertFalse(second.state.showDailyIntro, "the explainer came back on the next visit")
    }

    @Test
    fun theCampaignNeverExplainsTheDaily() = runUnitTest {
        // The other half. A flag that opened the dialog on every board would
        // pass the test above on its first two assertions.
        val vm = viewModel(cache = InMemoryAppCache())

        assertFalse(vm.state.showDailyIntro, "a campaign level explained the daily")
    }

    @Test
    fun theExplainerSurvivesAFailedWrite() = runUnitTest {
        // Persisting is the only thing dismissal does, so a cache that refuses
        // must still close the dialog. Showing it forever because a write failed
        // would turn a storage hiccup into an unplayable daily.
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel),
            cache = ThrowingAppCache(),
        )
        assertTrue(vm.state.showDailyIntro)

        vm.takeAction(GameAction.DailyIntroDismissed)

        assertFalse(vm.state.showDailyIntro, "a failed write left the player stuck behind the dialog")
    }

    @Test
    fun aDailyAndACampaignStrikeSpendTheSamePool() = runUnitTest {
        val cache = InMemoryAppCache()
        val campaign = viewModel(cache = cache)
        campaign.commit(wrongCellIn(row = 0))

        val today = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), cache = cache)

        assertEquals(
            ConsumableRefillTo - 1,
            today.state.livesRemaining,
            "the daily used to open with three of its own",
        )
        val board = assertNotNull(today.state.level)
        val wrongCol = (0 until board.size).first { it != board.solution[0] }
        today.commit(board.board.cellAt(0, wrongCol))

        assertEquals(ConsumableRefillTo - 2, cache.get().bones)
    }

    @Test
    fun theCompletionBonusIsPricedOnThisAttemptRatherThanTheStash() = runUnitTest {
        // With one global count, `MAX_LIVES - livesRemaining` stops being "how
        // cleanly did this go". A player who refills mid-board would finish
        // reading as a clean sheet, worth a bigger completion bonus and a badge
        // they did not earn.
        //
        // Two runs that strike once and then solve the same board, differing
        // only by the refill between, so the completion bonus is the whole of
        // any gap between the totals. On the score rather than on a count,
        // because a `win` that priced the bonus off the held count would leave
        // every count on the state right and still overpay.
        //
        // No speed bonus, because the refill resets `lastPlacementAt` — an ad
        // is not meant to cost the player their pace — and that alone puts the
        // two runs two points apart on placements.
        val unhurried = configOf("scoring.speedMaxMultiplier" to 1.0)
        val onTheStash = Scoring.completionBonus(level.size, level.difficulty, ConsumableRefillTo)
        val onTheAttempt =
            Scoring.completionBonus(level.size, level.difficulty, ConsumableRefillTo - 1)
        assertNotEquals(onTheStash, onTheAttempt, "the fixture cannot tell the two prices apart")

        val badges = RecordingAchievements()
        val refilled = viewModel(achievements = badges, config = unhurried)
        refilled.commit(tappableWrongCell(refilled))
        refilled.takeAction(GameAction.RefillBones)
        assertEquals(ConsumableRefillTo, refilled.state.livesRemaining, "the refill has to land")
        solve(refilled)

        val kept = viewModel(config = unhurried)
        kept.commit(tappableWrongCell(kept))
        solve(kept)

        assertEquals(GamePhase.Won, refilled.state.phase)
        assertEquals(GamePhase.Won, kept.state.phase)
        assertEquals(1, badges.recorded.single().strikes, "the wrong guess still happened")
        assertEquals(1, refilled.state.strikesThisAttempt)
        assertEquals(
            kept.state.score.total,
            refilled.state.score.total,
            "the refill bought a bigger completion bonus",
        )
    }

    @Test
    fun aResumedAttemptRemembersTheStrikesItTook() = runUnitTest {
        // The snapshot used to carry `livesRemaining`, which now lives on disk
        // as a global. Without a per-attempt count in its place, a board
        // finished after a relaunch scores as a clean sheet.
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        first.commit(wrongCellIn(row = 0))
        assertEquals(1, first.state.strikesThisAttempt)

        val resumed = viewModel(cache = cache)

        assertEquals(1, resumed.state.strikesThisAttempt)
    }

    @Test
    fun placingEveryDogWinsAndAwardsPaws() = runUnitTest {
        val vm = viewModel()

        solve(vm)

        assertEquals(GamePhase.Won, vm.state.phase)
        assertTrue(vm.state.paws >= 1, "finishing at all is worth a paw")
        assertTrue(vm.state.score.total > 0)
    }

    /**
     * SD-116, stated as the run the owner actually played: a small early board,
     * no mistakes, a few seconds end to end, and the top of the ladder for it.
     *
     * Driven through the screen rather than through `Scoring`, because that is
     * the half the report lived in. `Scoring.paws` defaults `placements` to the
     * grid size, and `LevelCurve.opensWithStarterDog` hands the first levels of
     * every band a dog the player never places — so a `win` that lets that
     * argument default rates the run against a par it was never offered the
     * placements for, and the highest-combo one at that. On the tester's build
     * that was about a tenth of par, which put a flawless five-second 4x4 at
     * 84.9% and one thousandth under the top rung.
     *
     * `ScoringTest.aStarterDogIsNotChargedToTheRunThatDidNotPlaceIt` pins the
     * arithmetic and cannot see the call site, so every scoring test stays green
     * while the wiring loses the argument again. Both board shapes, because the
     * starter-dog one is the only one that can tell the two apart and a test on
     * the plain board alone would pass either way.
     */
    @Test
    fun aFastFlawlessSolveEarnsEveryPaw() = runUnitTest {
        val plain = viewModel()
        solve(plain)

        assertEquals(Scoring.MAX_PAWS, plain.state.paws, "a flawless quick solve of ${level.size}x${level.size}")
        assertEquals(Standing.Flawless, plain.state.standing)

        val starterDog = viewModel(levelId = StarterDogLevel, cache = taughtCache())
        solveCurrent(starterDog)

        assertEquals(
            Scoring.MAX_PAWS,
            starterDog.state.paws,
            "a flawless quick solve of a board that opened with a dog already down",
        )
        assertEquals(Standing.Flawless, starterDog.state.standing)
    }

    /**
     * SD-122, the same claim in the other direction, replayed from the run the
     * owner reported: level 16, a 5x5 that opened with a dog, no mistakes, and
     * eighty-six seconds on the clock. It came back with all five paws and he
     * said so.
     *
     * The pauses are the ones in the session log rather than a steady pace, and
     * that is the whole point of replaying them. Sixty-three seconds before the
     * first dog, twenty-two before the second, then two placed a second apart —
     * which are the two highest combo multipliers of the run arriving at nearly
     * the full speed bonus. Every sweep that placed the ladder played a board at
     * one pace end to end, so the shape of a real run, where the thinking is
     * concentrated and the last moves are the cascade falling out, was never
     * measured. A uniform pace cannot reproduce this: at the average of these
     * four gaps the run scores 0.74 of par and rates three.
     *
     * `Standing.Flawless` still, and deliberately asserted. The run had no
     * mistakes in it and the verdict reads lives rather than pace, so taking a
     * paw off must not also take the word away — that pairing has been wrong
     * once already, which is what `Standing`'s KDoc is about.
     */
    @Test
    fun aFlawlessSolveThatTookAWhileDoesNotEarnEveryPaw() = runUnitTest {
        val vm = viewModel(levelId = ReportedSlowSolveLevel, cache = taughtCache())

        solveCurrent(vm, pauses = ReportedSlowSolvePauses)

        assertEquals(GamePhase.Won, vm.state.phase)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "the run took no strikes")
        assertTrue(
            vm.state.paws < Scoring.MAX_PAWS,
            "a flawless 5x5 that took ${ReportedSlowSolvePauses.sumOf { it.inWholeSeconds }}s " +
                "should not reach the top rung, but earned ${vm.state.paws}",
        )
        assertTrue(vm.state.paws >= Scoring.FOUR_PAWS, "a clean run at this pace is still worth four")
        assertEquals(Standing.Flawless, vm.state.standing, "no bones were spent")
    }

    @Test
    fun tappingAnAutoMarkedCellDoesNothing() = runUnitTest {
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val marked = vm.state.autoMarks.first()

        vm.takeAction(GameAction.CellTapped(marked))

        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
        assertEquals(1, vm.state.dogsPlaced)
    }

    @Test
    fun aSingleTapOnlyEverWritesTheNote() = runUnitTest {
        // The safety property of the whole interaction model: one tap can never
        // cost a life, however wrong the cell is.
        val vm = viewModel()
        val cell = wrongCellIn(row = 0)

        vm.note(cell)

        assertTrue(cell in vm.state.manualMarks)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
        assertEquals(0, vm.state.dogsPlaced)
    }

    @Test
    fun tappingANotedCellAgainErasesIt() = runUnitTest {
        val vm = viewModel()
        val cell = wrongCellIn(row = 0)
        vm.note(cell)

        vm.note(cell)

        assertTrue(cell !in vm.state.manualMarks)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
    }

    @Test
    fun twoTapsOutsideTheWindowAreTwoNotesRatherThanACommit() = runUnitTest {
        // The failure this guards: a slow tap-tap on a wrong cell costing a life
        // the player never meant to spend.
        val vm = viewModel()
        val cell = wrongCellIn(row = 0)

        vm.takeAction(GameAction.CellTapped(cell))
        clock += LateGap
        vm.takeAction(GameAction.CellTapped(cell))

        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
        assertTrue(cell !in vm.state.manualMarks, "the second tap erased the note")
    }

    @Test
    fun tapsOnTwoDifferentCellsNeverCommit() = runUnitTest {
        val vm = viewModel()

        vm.takeAction(GameAction.CellTapped(wrongCellIn(row = 0)))
        vm.takeAction(GameAction.CellTapped(wrongCellIn(row = 1)))

        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
        assertEquals(2, vm.state.manualMarks.size)
    }

    @Test
    fun aWrongGuessLeavesTheCellMarked() = runUnitTest {
        // The player just proved no dog goes there. Clearing it would make the
        // strike cost information as well as a life.
        val vm = viewModel()
        val cell = wrongCellIn(row = 0)

        vm.commit(cell)

        assertTrue(cell in vm.state.manualMarks)
    }

    @Test
    fun theFirstTapOfABoosterExplainsItRatherThanSpendingIt() = runUnitTest {
        // Spending a consumable cannot be undone, so an unfamiliar button has to
        // say what it costs before it costs anything.
        val vm = viewModel()
        val before = vm.state.sniffs

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))

        assertEquals(Consumable.Sniff, vm.state.boosterPrompt)
        assertEquals(before, vm.state.sniffs, "the explainer must not spend anything")
    }

    @Test
    fun aLaterTapSpendsWithoutExplaining() = runUnitTest {
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        val after = vm.state.sniffs

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))

        assertEquals(null, vm.state.boosterPrompt)
        assertEquals(after - 1, vm.state.sniffs)
    }

    @Test
    fun anEmptyBoosterAlwaysOffersTheRefill() = runUnitTest {
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        repeat(vm.state.sniffs) { vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff)) }
        assertEquals(0, vm.state.sniffs)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))

        assertEquals(Consumable.Sniff, vm.state.boosterPrompt)
    }

    @Test
    fun aSniffRulesSquaresOutButNeverPlacesADog() = runUnitTest {
        // The whole point of the hint: it shows where a dog cannot go. One that
        // hands over the answer ends the puzzle.
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))

        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))

        assertEquals(0, vm.state.dogsPlaced)
        assertTrue(vm.state.hintCells.isNotEmpty())
        assertTrue(
            vm.state.hintCells.none { it in level.solution.cells().toSet() },
            "a hint must never rule out a square the answer occupies",
        )
    }

    @Test
    fun aSniffWithNothingToShowKeepsItsCharge() = runUnitTest {
        // Spending a booster for no visible effect is worse than refusing it.
        // On a nearly-solved board deduction has nothing left to rule out.
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }
        val before = vm.state.sniffs

        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))

        assertEquals(before, vm.state.sniffs)
        assertTrue(vm.state.hintCells.isEmpty())
    }

    @Test
    fun aTreatPlacesACorrectDogForFree() = runUnitTest {
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Treat))
        val before = vm.state.treats

        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Treat))

        assertEquals(before - 1, vm.state.treats)
        assertEquals(1, vm.state.dogsPlaced)
        assertTrue(vm.state.placedCells.all { it in level.solution.cells().toSet() })
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "a treat risks no bone")
    }

    @Test
    fun aTreatAlwaysFindsADogToPlace() = recordingEvents { events ->
        runUnitTest {
            // The board end of SD-60, and the reason `useTreat` emits no
            // `game.booster_no_op`. A sniff can genuinely run dry and reports it;
            // a treat cannot, because an unfinished board always has another dog
            // to hand over. Every row of a real board is spent on here, so the
            // branch that closes the prompt in silence is shown to be
            // unreachable rather than assumed to be.
            val cache = InMemoryAppCache()
            cache.set(AppData(treats = level.size))
            val vm = viewModel(cache = cache)

            repeat(level.size) { spent ->
                vm.takeAction(GameAction.BoosterConfirmed(Consumable.Treat))
                settle()
                assertEquals(spent + 1, vm.state.dogsPlaced, "treat ${spent + 1} placed nothing")
            }

            assertEquals(
                level.size,
                events.attributesOf("game.booster_used").count { it["booster"] == "treat" },
                "a treat came back without spending itself",
            )
            assertEquals(
                emptyList(),
                events.attributesOf("game.booster_no_op"),
                "a treat reported a no-op, so the registry's one-booster claim is wrong",
            )
        }
    }

    @Test
    fun aRefillToppedUpByAnAdNeverReducesAHolding() = runUnitTest {
        // Someone who earned five treats from level rewards and then watches an
        // ad must not be punished back down to three.
        val cache = InMemoryAppCache()
        cache.set(AppData(treats = 5))
        val vm = viewModel(cache = cache)
        assertEquals(5, vm.state.treats)

        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Treat))

        assertEquals(5, vm.state.treats)
    }

    @Test
    fun aRefillTopsAnEmptyBoosterBackToThree() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0))
        val vm = viewModel(cache = cache)

        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Sniff))

        assertEquals(ConsumableRefillTo, vm.state.sniffs)
        assertEquals(ConsumableRefillTo, cache.get().sniffs)
    }

    @Test
    fun dismissingTheRefillAdLeavesTheHoldingAlone() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0))
        val vm = viewModel(adGate = FixedAdGate(RewardOutcome.Dismissed), cache = cache)

        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Sniff))

        assertEquals(0, vm.state.sniffs)
        assertEquals(null, vm.state.boosterPrompt)
    }

    @Test
    fun theReviveRestoresEveryBoneAndKeepsTheBoard() = runUnitTest {
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        repeat(ScoringConfig.MAX_LIVES) {
            vm.commit(tappableWrongCell(vm))
        }
        assertEquals(GamePhase.Lost, vm.state.phase)

        vm.takeAction(GameAction.RefillBones)

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(
            ConsumableRefillTo,
            vm.state.livesRemaining,
            "one bone would put the player straight back on this sheet",
        )
        assertEquals(1, vm.state.dogsPlaced, "the board the player earned must survive")
    }

    @Test
    fun aRefillNamesItsPlacementTheWayTheAdEventsDo() = recordingEvents { events ->
        runUnitTest {
            // The literals, not `AdPlacement.x.configId`, because what is under
            // test is the string on the wire. `ads.result` writes these same two
            // and the obvious question after a bad fill day, of the
            // `continue_level` ads that were rewarded, how many actually
            // refilled the board, is one joined to the other on `placement`.
            // It used to answer "all of the ads, none of the refills".
            val vm = viewModel()
            vm.commit(cellFor(row = 0))
            repeat(ScoringConfig.MAX_LIVES) { vm.commit(tappableWrongCell(vm)) }
            assertEquals(GamePhase.Lost, vm.state.phase)

            vm.takeAction(GameAction.RefillBones)
            settle()
            vm.takeAction(GameAction.RefillBones)
            settle()

            assertEquals(
                listOf("continue_level", "booster_grant"),
                events.attributesOf("game.bones_refilled").map { it["placement"] },
                "the revive and the standing offer must name their placements the way the ad does",
            )
        }
    }

    @Test
    fun theBonesPillRefillsUnderTheSameEventAsTheStandingOffer() = recordingEvents { events ->
        runUnitTest {
            // Two ways to trade an ad for bones reported under two names. The
            // pill sends `BoosterTapped(Bone)`, which always opens the prompt,
            // and for a bone the prompt's only button is the ad — so the pill
            // landed in `refill` and emitted `game.booster_refilled` with no
            // placement, while the standing offer emitted `game.bones_refilled`
            // with one. `app-events.md` describes an `ads.result` join on
            // `placement`, and every refill taken through the pill was missing
            // from it.
            val cache = InMemoryAppCache()
            cache.set(AppData(bones = 0))
            val vm = viewModel(cache = cache)

            vm.takeAction(GameAction.BoosterTapped(Consumable.Bone))
            settle()
            assertEquals(Consumable.Bone, vm.state.boosterPrompt, "the pill did not open its prompt")
            vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Bone))
            settle()

            assertEquals(
                listOf("booster_grant"),
                events.attributesOf("game.bones_refilled").map { it["placement"] },
                "the pill's refill is absent from the event the ad join reads",
            )
            assertTrue(
                events.attributesOf("game.booster_refilled").none { it["booster"] == "bone" },
                "a bone was reported as a booster refill: ${events.attributesOf("game.booster_refilled")}",
            )
            assertEquals(ConsumableRefillTo, vm.state.livesRemaining, "the pill stopped refilling")
            assertEquals(null, vm.state.boosterPrompt, "the prompt stayed up over the refilled board")
        }
    }

    @Test
    fun aBonePromptTheAdWasClosedOnGoesAway() = runUnitTest {
        // The pill is the only bone path that arrives with a prompt open, and
        // `refillBones` is now where it lands. Leaving the prompt up would
        // re-offer the ad the player just closed.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(adGate = FixedAdGate(RewardOutcome.Dismissed), cache = cache)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Bone))
        settle()
        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Bone))
        settle()

        assertEquals(0, vm.state.livesRemaining, "a closed ad still paid out")
        assertEquals(null, vm.state.boosterPrompt, "the prompt re-offered the ad that was just closed")
    }

    @Test
    fun aPlayerAtZeroWithNoNetworkIsNeverStuck() = runUnitTest {
        // The load-bearing rule of the whole ad layer, and since bones went
        // global it is the only thing standing between a player at zero and a
        // wall across the entire game. Only a deliberate dismissal withholds;
        // no fill, no route to the network and an SDK that threw all pay.
        listOf(
            RewardOutcome.NoFill,
            RewardOutcome.Offline,
            RewardOutcome.Failed("boom"),
        ).forEach { outcome ->
            val cache = InMemoryAppCache()
            cache.set(AppData(bones = 0))
            val vm = viewModel(adGate = FixedAdGate(outcome), cache = cache)
            assertEquals(0, vm.state.livesRemaining, "the fixture has to open at zero")

            vm.takeAction(GameAction.RefillBones)

            assertEquals(
                ConsumableRefillTo,
                vm.state.livesRemaining,
                "outcome $outcome left the player with nothing to spend",
            )
            assertEquals(
                ConsumableRefillTo,
                cache.get().bones,
                "and the refill has to reach disk, or the next board opens at zero again",
            )
        }
    }

    @Test
    fun dismissingTheAdWithholdsTheRevive() = runUnitTest {
        val vm = viewModel(adGate = FixedAdGate(RewardOutcome.Dismissed))
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }

        vm.takeAction(GameAction.RefillBones)

        assertEquals(GamePhase.Lost, vm.state.phase)
        assertEquals(0, vm.state.livesRemaining)
    }

    @Test
    fun bonesThatArriveWithNoAdSaySo() = runUnitTest {
        // The player pressed a button that says "Watch an ad for 3" and no ad
        // played. Before this the bones simply appeared, which reads as a bug or
        // as nothing at all. Every outcome here already grants — that is the
        // fail-open rule and this changes none of it — so the only thing under
        // test is whether the game acknowledges what it just did.
        listOf(
            RewardOutcome.NoFill,
            RewardOutcome.Offline,
            RewardOutcome.Failed("boom"),
            RewardOutcome.GrantedWithoutAd("new_user_grace"),
        ).forEach { outcome ->
            val cache = InMemoryAppCache()
            cache.set(AppData(bones = 0))
            val vm = viewModel(adGate = FixedAdGate(outcome), cache = cache)

            vm.takeAction(GameAction.RefillBones)
            settle()

            assertEquals(ConsumableRefillTo, vm.state.livesRemaining, "$outcome withheld bones")
            assertTrue(vm.state.freeBonesGrant, "$outcome was a free grant and went unremarked")
        }
    }

    @Test
    fun anAdThatActuallyPlayedIsNotAFavour() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(adGate = FixedAdGate(RewardOutcome.Rewarded), cache = cache)

        vm.takeAction(GameAction.RefillBones)
        settle()

        assertEquals(ConsumableRefillTo, vm.state.livesRemaining)
        assertFalse(vm.state.freeBonesGrant, "the player watched the ad they were offered")
    }

    @Test
    fun proIsNotToldItIsBeingDoneAFavour() = runUnitTest {
        // Pro bought the absence of ads. Thanking them for it every refill turns
        // the thing they paid for into a recurring notification.
        val cache = InMemoryAppCache()
        cache.set(AppData(bones = 0))
        val vm = viewModel(entitlements = ProEntitlements(), cache = cache)

        vm.takeAction(GameAction.RefillBones)
        settle()

        assertEquals(ConsumableRefillTo, vm.state.livesRemaining)
        assertFalse(vm.state.freeBonesGrant)
    }

    @Test
    fun proSkipsTheAdEntirely() = runUnitTest {
        val gate = FixedAdGate(RewardOutcome.Dismissed)
        val vm = viewModel(adGate = gate, entitlements = ProEntitlements())
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }

        vm.takeAction(GameAction.RefillBones)

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(0, gate.rewardedShown, "Pro must not be asked to watch anything")
    }

    @Test
    fun retryClearsTheBoardAndDoesNotHandBackABone() = runUnitTest {
        // Half of R15 in one assertion. Start over used to run through
        // `startAttempt`, which reset the count to three, so the cheapest refill
        // in the game was the button that costs nothing.
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        repeat(ScoringConfig.MAX_LIVES) {
            vm.commit(tappableWrongCell(vm))
        }

        vm.takeAction(GameAction.Retry)

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(0, vm.state.livesRemaining, "a retry is not a refill")
        assertEquals(0, vm.state.score.total)
        assertEquals(0, vm.state.dogsPlaced)
    }

    @Test
    fun earlyLevelsOpenWithOneDogAlreadyPlaced() = runUnitTest {
        // A teaching aid more than a leg-up: the free dog fires the auto-mark
        // cascade straight away, so the rules are visible before anyone has to
        // reason about them.
        val early = assertNotNull(LevelPacks.campaign.byId(StarterDogLevel))
        // Taught, explicitly. A default cache is a fresh install, and since R3 a
        // fresh install opening level 1 gets the rehearsal board instead — which
        // has a starter dog of its own and would pass this test for the wrong
        // board.
        val vm = viewModel(levelId = StarterDogLevel, cache = taughtCache())

        assertEquals(1, vm.state.dogsPlaced)
        assertTrue(vm.state.starterDogCell in early.solution.cells().toSet())
        assertEquals(0, vm.state.score.total, "a gift must not inflate an early best score")
        assertTrue(vm.state.autoMarks.isNotEmpty())
    }

    @Test
    fun laterLevelsOpenEmpty() = runUnitTest {
        val vm = viewModel(levelId = PlainLevel)

        assertEquals(0, vm.state.dogsPlaced)
        assertEquals(null, vm.state.starterDogCell)
    }

    @Test
    fun theFirstLevelsOfEveryGridSizeOpenWithADogPlaced() = runUnitTest {
        // The point of the change: the dog used to run out at level 25, inside
        // the 5x5s, so a player's first 7x7 and first 10x10 — the boards where
        // the auto-mark cascade is worth the most — never opened with one.
        BandFirstLevels.forEach { levelId ->
            val vm = viewModel(levelId = levelId, cache = taughtCache())

            assertEquals(1, vm.state.dogsPlaced, "level $levelId opens a band")
            assertNotNull(vm.state.starterDogCell, "level $levelId opens a band")
        }
    }

    @Test
    fun theDogIsGoneOnceABandIsUnderway() = runUnitTest {
        // Only the bands that start past the opening run. Inside it the answer
        // is the run's, not the band window's, and
        // `theOpeningRunOutlastsTheFirstBandsWindow` below is the test for that.
        BandFirstLevels.filter { it > DefaultStarterDogOpeningLevels }.forEach { levelId ->
            val past = levelId + DefaultStarterDogLevelsPerBand
            val vm = viewModel(levelId = past, cache = taughtCache())

            assertEquals(0, vm.state.dogsPlaced, "level $past is past the window")
            assertEquals(null, vm.state.starterDogCell, "level $past is past the window")
        }
    }

    @Test
    fun theOpeningRunOutlastsTheFirstBandsWindow() = runUnitTest {
        // SD-113: the report was that the empty boards arrive too quickly. The
        // band window alone ran out at level 4. These are the levels the run
        // covers that no band window would.
        listOf(4, 14, DefaultStarterDogOpeningLevels).forEach { levelId ->
            val vm = viewModel(levelId = levelId, cache = taughtCache())

            assertEquals(1, vm.state.dogsPlaced, "level $levelId is inside the opening run")
            assertNotNull(vm.state.starterDogCell, "level $levelId is inside the opening run")
        }
    }

    @Test
    fun theFirstBoardAPlayerOpensEmptyIsTheOneAfterTheRun() = runUnitTest {
        val vm = viewModel(levelId = FirstEmptyBoard, cache = taughtCache())

        assertEquals(0, vm.state.dogsPlaced)
        assertEquals(null, vm.state.starterDogCell)
    }

    @Test
    fun theOpeningRunIsRemoteConfig() = runUnitTest {
        // The owner was not sure the threshold was right, which is the argument
        // for a key rather than a constant.
        val widened = configOf("progression.starterDogOpeningLevels" to FirstEmptyBoard)
        assertNotNull(
            viewModel(levelId = FirstEmptyBoard, cache = taughtCache(), config = widened).state.starterDogCell,
        )
        assertEquals(
            null,
            viewModel(
                levelId = 4,
                cache = taughtCache(),
                config = configOf("progression.starterDogOpeningLevels" to 0),
            ).state.starterDogCell,
            "zero leaves the band window as the only source, and level 4 is past it",
        )
    }

    @Test
    fun theBandWindowIsRemoteConfig() = runUnitTest {
        val narrowed = configOf("progression.starterDogLevelsPerBand" to 1)

        assertNotNull(
            viewModel(levelId = FirstSevenBySeven, cache = taughtCache(), config = narrowed).state.starterDogCell,
        )
        assertEquals(
            null,
            viewModel(levelId = FirstSevenBySeven + 1, cache = taughtCache(), config = narrowed).state.starterDogCell,
            "one level per band means one, not two",
        )
        assertEquals(
            null,
            viewModel(
                levelId = FirstSevenBySeven,
                cache = taughtCache(),
                config = configOf("progression.starterDogLevelsPerBand" to 0),
            ).state.starterDogCell,
            "zero switches the head start off entirely",
        )
    }

    @Test
    fun theBandWindowIsRereadOnEveryBoard() = runUnitTest {
        // A retry is a fresh board open, so a value read once at construction
        // would keep handing out a dog the console has already withdrawn.
        val config = SwitchableStarterDog(levelsPerBand = DefaultStarterDogLevelsPerBand)
        val vm = viewModel(levelId = FirstSevenBySeven, cache = taughtCache(), config = config)
        assertNotNull(vm.state.starterDogCell)

        config.levelsPerBand = 0
        vm.takeAction(GameAction.Retry)
        settle()

        assertEquals(null, vm.state.starterDogCell, "the next board reads the config again")
    }

    @Test
    fun theDailyNeverOpensWithAFreeDog() = runUnitTest {
        // The packs share a number line. Daily 2 is a shuffled 6x6 that happens
        // to carry a low id, not the second level of the 4x4 band.
        val vm = viewModel(
            levelId = LowDailyLevel,
            isDaily = true,
            daily = FakeDaily(levelId = LowDailyLevel),
            cache = taughtCache(),
        )

        assertEquals(0, vm.state.dogsPlaced)
        assertEquals(null, vm.state.starterDogCell)
    }

    @Test
    fun theFreeDogIsWorthNoPoints() = runUnitTest {
        val vm = viewModel(levelId = FirstTenByTen, cache = taughtCache())

        assertEquals(1, vm.state.dogsPlaced)
        assertEquals(0, vm.state.score.total, "a gift must not inflate an early best score")
        assertEquals(0, vm.state.score.placements, "and it must not count toward the combo either")
        assertEquals(0, vm.state.score.combo)
    }

    @Test
    fun aFreeDogCannotBeatTheSameClearWithoutOne() = runUnitTest {
        // The property the widening had to preserve. Two players clear a
        // player's first 10x10 the same way; the one who was given a dog must
        // not post the better number for it.
        val assisted = InMemoryProgress()
        val withDog = viewModel(levelId = FirstTenByTen, cache = taughtCache(), progress = assisted)
        assertEquals(1, withDog.state.dogsPlaced, "the fixture never got its free dog")
        solveCurrent(withDog)

        val unassisted = InMemoryProgress()
        val withoutDog = viewModel(
            levelId = FirstTenByTen,
            cache = taughtCache(),
            progress = unassisted,
            config = configOf("progression.starterDogLevelsPerBand" to 0),
        )
        assertEquals(0, withoutDog.state.dogsPlaced, "the fixture was given a dog it should not have")
        solveCurrent(withoutDog)

        assertTrue(
            withDog.state.score.total < withoutDog.state.score.total,
            "the assisted run scored ${withDog.state.score.total} against " +
                "${withoutDog.state.score.total}, so the free dog was worth points",
        )
        assertTrue(
            assisted.record(FirstTenByTen).bestScore < unassisted.record(FirstTenByTen).bestScore,
            "the assisted run banked the better best score",
        )
    }

    @Test
    fun theLastBoneWarningFiresOnceOnTheEdgeIntoOneLife() = runUnitTest {
        // On the edge, not whenever one life happens to be showing. A warning
        // that reappears on every redraw stops being read.
        val vm = viewModel()
        assertEquals(null, vm.state.warning)

        vm.commit(tappableWrongCell(vm))
        assertEquals(null, vm.state.warning, "two lives left is not a warning")

        vm.commit(tappableWrongCell(vm))
        assertEquals(GameWarning.LastBone, vm.state.warning)

        vm.takeAction(GameAction.DismissWarning)
        assertEquals(null, vm.state.warning)
    }

    @Test
    fun theLastBoneWarningIsNotRepeatedAfterAnotherBoardTopsTheCountUp() = runUnitTest {
        // The "once" the test above is named for cannot be reached from inside
        // one attempt: both routes back above one bone, `refillBones` and the
        // booster refill, clear `warnedAboutLastBone` on the way through. The
        // case the flag is actually for is the other board. The daily opens on
        // its own route over a campaign board, so two live ViewModels share one
        // count, and a refill over there arrives here as a `BonesChanged` echo
        // that raises the number without going near the flag.
        //
        // Answered deliberately rather than left as decoration: the sentence
        // has already been read on this board, and a card that comes back a
        // second time is the thing this warning must not become.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        repeat(2) { vm.commit(tappableWrongCell(vm)) }
        assertEquals(GameWarning.LastBone, vm.state.warning)
        vm.takeAction(GameAction.DismissWarning)
        settle()

        cache.update { it.copy(bones = ConsumableRefillTo) }
        settle()
        assertEquals(ConsumableRefillTo, vm.state.livesRemaining, "the echo never reached the board")

        repeat(2) { vm.commit(tappableWrongCell(vm)) }

        assertEquals(1, vm.state.livesRemaining, "the fixture has to come back down to one bone")
        assertNull(vm.state.warning, "the same board said it twice")
    }

    @Test
    fun refillingBonesFromAnAdRestoresEveryLife() = runUnitTest {
        val vm = viewModel()
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(tappableWrongCell(vm)) }
        assertEquals(GamePhase.Lost, vm.state.phase)

        vm.takeAction(GameAction.RefillBones)

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(
            ScoringConfig.MAX_LIVES,
            vm.state.livesRemaining,
            "a single bone would put the player straight back here",
        )
    }

    @Test
    fun guessesDoNothingOnceTheAttemptIsOver() = runUnitTest {
        val vm = viewModel()
        solve(vm)

        vm.commit(wrongCellIn(row = 0))

        assertEquals(GamePhase.Won, vm.state.phase)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
    }

    @Test
    fun openingALevelRecordsTheAttempt() = runUnitTest {
        // Counted when the level opens, not when it is cleared: an attempt the
        // player walked away from still happened.
        val progress = InMemoryProgress()

        viewModel(progress = progress)

        assertEquals(1, progress.record(PlainLevel).attempts)
    }

    @Test
    fun everyRestartCountsAsAnotherAttempt() = recordingEvents { events ->
        runUnitTest {
            // Two counters, and only the repository's was checked. The
            // ViewModel keeps its own `attemptNumber`, and that is the one on
            // the wire: `attempt_number` rides `game.level_started`,
            // `game.level_completed`, `game.level_failed` and
            // `game.level_skipped`, so with the increment in `restart` gone
            // every retry in the funnel reports as a first attempt while the
            // repository count kept this test green.
            val progress = InMemoryProgress()
            val vm = viewModel(progress = progress)

            vm.takeAction(GameAction.Retry)
            settle()

            assertEquals(2, progress.record(PlainLevel).attempts)
            assertEquals(
                listOf(1, 2),
                events.attributesOf("game.level_started").map { it["attempt_number"] },
                "the retry was reported as another first attempt",
            )
        }
    }

    @Test
    fun aWinRecordsTheScorePawsAndTime() = runUnitTest {
        val progress = InMemoryProgress()
        val vm = viewModel(progress = progress)

        solve(vm)

        val record = progress.record(PlainLevel)
        assertEquals(LevelState.Completed, record.state)
        assertEquals(vm.state.score.total, record.bestScore)
        assertEquals(vm.state.paws, record.bestPaws)
        assertEquals(vm.state.elapsedMs, record.bestTimeMs)
        assertTrue(record.bestTimeMs > 0, "a clear has to carry a duration to beat later")
    }

    // ---- S3: the clock is the player's, and only runs while they can see it. --

    @Test
    fun anHourInTheBackgroundCostsThePlayerNothing() = runUnitTest {
        // The control run is the load-bearing half. Asserting only that the
        // interrupted run came in under an hour would pass with the clock
        // stopped for good on the first background, and asserting only that it
        // came in over zero would pass with the fix reverted entirely.
        val straight = viewModel()
        clock += Thinking
        solve(straight)

        val lifecycle = HandDrivenAppEvents()
        val interrupted = viewModel(lifecycle = lifecycle)
        clock += Thinking
        lifecycle.background()
        settle()
        clock += AnHourAway
        lifecycle.foreground()
        settle()
        solve(interrupted)

        assertTrue(
            straight.state.elapsedMs > Thinking.inWholeMilliseconds,
            "the fixture has to spend real time on the board, before and after the pause",
        )
        assertEquals(
            straight.state.elapsedMs,
            interrupted.state.elapsedMs,
            "the same play, with an hour of not playing in the middle of it",
        )
    }

    @Test
    fun aSecondBackgroundWithoutAForegroundIsNotChargedTwice() = runUnitTest {
        // Android dispatches a foreground on the way *into* the first one, so
        // the edges are not guaranteed to alternate. Folding the same span in
        // twice would run the clock backwards from the player's point of view.
        val lifecycle = HandDrivenAppEvents()
        val vm = viewModel(lifecycle = lifecycle)
        clock += Thinking
        lifecycle.background()
        settle()
        clock += AnHourAway
        lifecycle.background()
        settle()
        lifecycle.foreground()
        settle()
        solve(vm)

        val straight = viewModel()
        clock += Thinking
        solve(straight)

        assertEquals(straight.state.elapsedMs, vm.state.elapsedMs)
    }

    @Test
    fun aLockedCampaignRouteFallsBackWithoutWideningProgress() = runUnitTest {
        val progress = InMemoryProgress()
        val vm = viewModel(
            progress = progress,
            unlockRequestedLevel = false,
            cache = InMemoryAppCache().apply { set(AppData(hasCompletedTutorial = true)) },
        )
        val events = eventsOf(vm)
        settle()

        assertEquals(1, vm.state.level?.id)
        assertEquals(1, progress.unlockedThrough())
        assertEquals(0, progress.record(PlainLevel).attempts)
        assertFalse(GameEvent.NavigateBack in events)
    }

    @Test
    fun aLockedCampaignRouteUsesTheExistingFrontier() = runUnitTest {
        val progress = InMemoryProgress().apply { grantAccess(PlainLevel - 2) }
        val vm = viewModel(progress = progress, unlockRequestedLevel = false)
        settle()

        assertEquals(PlainLevel - 2, vm.state.level?.id)
        assertEquals(PlainLevel - 2, progress.unlockedThrough())
        assertEquals(0, progress.record(PlainLevel).attempts)
    }

    @Test
    fun tutorialFromALockedRouteReturnsToTheAllowedLevel() = runUnitTest {
        val progress = InMemoryProgress()
        val vm = viewModel(progress = progress, unlockRequestedLevel = false)
        settle()
        assertEquals(TutorialBoard.level.id, vm.state.level?.id)
        vm.takeAction(GameAction.SkipTutorial)
        settle()

        assertEquals(1, vm.state.level?.id)
        assertEquals(1, progress.unlockedThrough())
        assertEquals(0, progress.record(PlainLevel).attempts)
    }

    @Test
    fun aProCampaignRouteCanOpenAnUnreachedLevel() = runUnitTest {
        val progress = InMemoryProgress()
        val vm = viewModel(progress = progress, unlockRequestedLevel = false, entitlements = ProEntitlements())
        settle()

        assertEquals(PlainLevel, vm.state.level?.id)
        assertEquals(1, progress.record(PlainLevel).attempts)
    }

    @Test
    fun anUnlockedCampaignRouteCanOpenWithoutCompletingItAgain() = runUnitTest {
        val progress = InMemoryProgress().apply { grantAccess(PlainLevel) }
        val vm = viewModel(progress = progress, unlockRequestedLevel = false)
        settle()

        assertEquals(PlainLevel, vm.state.level?.id)
        assertEquals(1, progress.record(PlainLevel).attempts)
    }

    @Test
    fun consecutiveNextActionsDoNotSkipTheNewBoard() = runUnitTest {
        val progress = InMemoryProgress()
        val gate = FixedAdGate(RewardOutcome.Rewarded)
        val vm = viewModel(progress = progress, adGate = gate)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(PlainLevel + 1, vm.state.level?.id)
        assertEquals(PlainLevel + 1, progress.unlockedThrough())
        assertEquals(0, progress.record(PlainLevel + 2).attempts)
        assertEquals(1, gate.interstitialsAsked)
        solveCurrent(vm)
        vm.takeAction(GameAction.NextLevel)
        settle()
        assertEquals(PlainLevel + 2, vm.state.level?.id)
    }

    @Test
    fun nextQueuedDuringAnInterstitialDoesNotSkipTheNewBoard() = runUnitTest {
        val dismissed = kotlinx.coroutines.CompletableDeferred<Unit>()
        var interstitials = 0
        val gate = object : AdGate by FixedAdGate(RewardOutcome.Rewarded) {
            override suspend fun showInterstitial(placement: AdPlacement): Boolean {
                interstitials++
                dismissed.await()
                return true
            }
        }
        val vm = viewModel(adGate = gate)
        solveCurrent(vm)
        vm.takeAction(GameAction.NextLevel)
        assertEquals(1, interstitials)
        vm.takeAction(GameAction.NextLevel)
        dismissed.complete(Unit)
        settle()

        assertEquals(PlainLevel + 1, vm.state.level?.id)
        assertEquals(1, interstitials)
    }

    @Test
    fun anEarnedSkipAdvancesOnlyOnceEvenWithANextActionQueued() = runUnitTest {
        val skips = FakeSkips()
        val vm = viewModel(skips = skips, config = configOf("progression.skipAfterFailedAttempts" to 1))
        loseCurrent(vm)
        assertNotNull(vm.state.skip)
        vm.takeAction(GameAction.SkipLevel)
        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(listOf(PlainLevel), skips.skipped)
        assertEquals(PlainLevel + 1, vm.state.level?.id)
        assertEquals(GamePhase.Playing, vm.state.phase)
    }

    @Test
    fun nextOnAnUnfinishedBoardDoesNothingEvenForPro() = runUnitTest {
        val vm = viewModel(entitlements = ProEntitlements())
        vm.takeAction(GameAction.NextLevel)
        settle()
        assertEquals(PlainLevel, vm.state.level?.id)
        assertEquals(GamePhase.Playing, vm.state.phase)
    }

    @Test
    fun aWinOpensTheNextLevel() = runUnitTest {
        val vm = viewModel()

        solve(vm)

        assertEquals(PlainLevel + 1, vm.state.unlockedThrough)
    }

    @Test
    fun theDrawerUnlocksFromProgressAlone() = runUnitTest {
        // Progress is the only thing that says how far the player got. The
        // AppData stopgap this replaced is gone, and a second source would drift.
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 10, paws = 1, timeMs = 100)

        val vm = viewModel(levelId = StarterDogLevel, progress = progress)

        assertEquals(StarterDogLevel + 1, vm.state.unlockedThrough)
    }

    @Test
    fun unlockedThroughStopsAtTheEndOfThePack() = runUnitTest {
        // Clearing the last level unlocks `id + 1` in the repository, which is
        // one past everything that shipped.
        val lastLevel = LevelPacks.campaign.size
        val progress = InMemoryProgress()
        progress.onCompleted(lastLevel, score = 1, paws = 3, timeMs = 1)
        assertEquals(lastLevel + 1, progress.unlockedThrough(), "the fake has to reproduce the bug")

        val vm = viewModel(levelId = lastLevel, progress = progress)

        assertEquals(lastLevel, vm.state.unlockedThrough)
    }

    /**
     * The defect this whole branch exists for. `NavigateBack` pops the start
     * destination, and on the campaign the start destination is the board, so
     * the Next level button on the last level closed the app on the one player
     * who had cleared everything in it.
     */
    @Test
    fun clearingTheLastLevelEndsTheCampaignInsteadOfTheApp() = runUnitTest {
        val vm = viewModel(levelId = LevelPacks.lastCampaignLevelId)
        val events = eventsOf(vm)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertTrue(vm.state.campaignComplete, "the last level did not end the campaign")
        assertEquals(GamePhase.Won, vm.state.phase, "the sheet has to stay up to say so")
        assertTrue(
            events.none { it == GameEvent.NavigateBack },
            "the last level still walked the player out of the app",
        )
    }

    // ------------------------------------------------------------------
    // The between-levels ad (SD-148)
    // ------------------------------------------------------------------

    @Test
    fun aClearedBoardMovesTheInterstitialFloorAlong() = runUnitTest {
        val gate = FixedAdGate(RewardOutcome.Rewarded)
        val vm = viewModel(adGate = gate)
        solveCurrent(vm)
        settle()

        assertEquals(1, gate.levelsCleared, "the gate was not told a board was finished")
    }

    @Test
    fun nextLevelAsksTheGateForAnInterstitialOnTheCampaign() = runUnitTest {
        val gate = FixedAdGate(RewardOutcome.Rewarded)
        val vm = viewModel(adGate = gate)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(1, gate.interstitialsAsked, "Next level did not ask the gate")
        assertEquals(PlainLevel + 1, vm.state.level?.id, "the next board did not open")
    }

    @Test
    fun aProPlayerIsNeverAskedForAnInterstitial() = runUnitTest {
        val gate = FixedAdGate(RewardOutcome.Rewarded)
        val vm = viewModel(adGate = gate, entitlements = ProEntitlements())
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(0, gate.interstitialsAsked, "Pro reached the ad gate")
    }

    @Test
    fun theDailyNeverAsksForAnInterstitial() = runUnitTest {
        val gate = FixedAdGate(RewardOutcome.Rewarded)
        val vm = viewModel(isDaily = true, adGate = gate)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(0, gate.interstitialsAsked, "the daily's Next asked for an ad")
        assertEquals(1, gate.levelsCleared, "a daily is still a finished board for the floor")
    }

    @Test
    fun theLevelBeforeTheLastStillOpensTheNextOne() = runUnitTest {
        // The other half of the boundary. An ending one level early is a player
        // told the campaign is over with a board still in it.
        val vm = viewModel(levelId = LevelPacks.lastCampaignLevelId - 1)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertFalse(vm.state.campaignComplete, "the ending fired a level early")
        assertEquals(LevelPacks.lastCampaignLevelId, vm.state.level?.id)
    }

    @Test
    fun theEndingReportsWhatTheCampaignAddedUpTo() = runUnitTest {
        val last = LevelPacks.lastCampaignLevelId
        val progress = InMemoryProgress()
        progress.onCompleted(1, score = 100, paws = 3, timeMs = 1_000)
        progress.onCompleted(2, score = 250, paws = 5, timeMs = 1_000)
        // Skipped rather than cleared, so the levels pill has something to be
        // honest about: it counts clears, not levels reached.
        progress.onSkipped(3)
        val vm = viewModel(levelId = last, progress = progress)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        val finale = progress.record(last)
        val totals = assertNotNull(vm.state.campaignTotals)
        assertEquals(LevelPacks.campaign.size, totals.levelsTotal)
        assertEquals(3, totals.levelsCleared, "levels 1, 2 and the last one — the skip is not a clear")
        assertEquals(350 + finale.bestScore, totals.score)
        assertEquals(8 + finale.bestPaws, totals.paws)
    }

    @Test
    fun theEndingStillArrivesWhenTheRecordsWillNotRead() = runUnitTest {
        // The totals are a disk read and the ending is not. A row of noughts
        // would be worse than no row, and dropping back to `NavigateBack`
        // because a query failed would be worse than either.
        val vm = viewModel(levelId = LevelPacks.lastCampaignLevelId, progress = BrokenProgress())
        val events = eventsOf(vm)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertTrue(vm.state.campaignComplete)
        assertNull(vm.state.campaignTotals, "unreadable records must not become zeroes")
        assertTrue(events.none { it == GameEvent.NavigateBack })
    }

    @Test
    fun hammeringTheWinningSquareReportsOneClear() = recordingEvents { events ->
        runUnitTest {
            // The clear is the other terminal event on this screen, and unlike
            // the campaign ending it needs no flag of its own, which is worth
            // pinning rather than leaving somebody to re-derive when they meet
            // the next SD-87-shaped item.
            //
            // Four taps on the last square is two commits, not one: `tap` clears
            // `lastTappedCell` when it commits, so taps three and four arm and
            // fire a second one. Two independent guards stop the second
            // reaching `win`, and either alone is enough: deleting them one at
            // a time leaves this green and deleting both turns it red. The dog
            // is on that square by then, so `tap` nudges instead of committing;
            // and the phase is `Won` by then, so `tap` returns at the top.
            //
            // `game.level_completed` feeds every clear-rate panel and
            // `daily.completed` is the streak's own funnel.
            val vm = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel))
            val open = assertNotNull(vm.state.level)
            val lastRow = open.size - 1
            (0 until lastRow).forEach { row ->
                vm.commit(open.board.cellAt(row, open.solution[row]))
            }

            val winner = open.board.cellAt(lastRow, open.solution[lastRow])
            repeat(4) { vm.takeAction(GameAction.CellTapped(winner)) }
            settle()

            assertEquals(1, events.attributesOf("game.level_completed").size)
            assertEquals(1, events.attributesOf("daily.completed").size)
        }
    }

    @Test
    fun aSecondNextDoesNotReportASecondCampaignEnding() = recordingEvents { events ->
        runUnitTest {
            // Both taps can arrive before the win sheet has left the screen.
            val vm = viewModel(levelId = LevelPacks.lastCampaignLevelId)
            solveCurrent(vm)

            vm.takeAction(GameAction.NextLevel)
            vm.takeAction(GameAction.NextLevel)
            settle()

            assertEquals(
                1,
                events.attributesOf("game.campaign_completed").size,
                "the second Next reported its own ending",
            )
            assertTrue(vm.state.campaignComplete, "the guard swallowed the ending itself")
        }
    }

    @Test
    fun replayingTheLastLevelReportsTheEndingAgain() = recordingEvents { events ->
        runUnitTest {
            // The other side of the guard, and the reason it is not a plain
            // once-per-ViewModel flag. The drawer draws over the ending sheet,
            // so picking the last level again is a second genuine finish.
            // `app-events.md` says this event fires per arrival and that
            // distinct installs are what you count.
            val vm = viewModel(levelId = LevelPacks.lastCampaignLevelId)
            solveCurrent(vm)
            vm.takeAction(GameAction.NextLevel)
            settle()

            vm.takeAction(GameAction.GoToLevel(LevelPacks.lastCampaignLevelId))
            settle()
            solveCurrent(vm)
            vm.takeAction(GameAction.NextLevel)
            settle()

            assertEquals(
                2,
                events.attributesOf("game.campaign_completed").size,
                "a replayed finish went unreported",
            )
        }
    }

    @Test
    fun openingTheDrawerLoadsEveryLevelRecord() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 900, paws = 3, timeMs = 4_000)
        val vm = viewModel(progress = progress)
        assertTrue(vm.state.records.isEmpty(), "records cost a query, so nothing loads them early")

        vm.takeAction(GameAction.LevelsOpened)

        assertEquals(3, vm.state.records[StarterDogLevel]?.bestPaws)
        assertEquals(LevelState.Completed, vm.state.records[StarterDogLevel]?.state)
        assertEquals(null, vm.state.records[300], "an untouched level has no record at all")
    }

    @Test
    fun theDrawerOpensWithItsRecordsAndNotBefore() = runUnitTest {
        // The flag and the rows it draws move in one update. Held apart — the
        // flag in the screen's `remember`, the records here — the pane could show
        // a full list of locked levels for however long the query took.
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 900, paws = 3, timeMs = 4_000)
        val vm = viewModel(progress = progress)
        assertFalse(vm.state.drawerOpen)

        vm.takeAction(GameAction.LevelsOpened)

        assertTrue(vm.state.drawerOpen)
        assertTrue(vm.state.records.isNotEmpty(), "open with nothing to show is the bug")

        vm.takeAction(GameAction.LevelsClosed)
        assertFalse(vm.state.drawerOpen)
    }

    @Test
    fun aSettingChangedElsewhereReachesTheBoardWithoutARelaunch() = runUnitTest {
        // The gear opens a real settings screen, so a player flips a switch and
        // comes straight back. Reading AppData once at load meant the switch
        // moved and the board did not: measured on a device, zero pixels changed
        // until the next launch.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        assertFalse(vm.state.colorblind)
        assertFalse(vm.state.reduceAnimations)

        cache.update { it.copy(colorblindMode = true, reduceAnimations = true, hapticsEnabled = false) }

        assertTrue(vm.state.colorblind, "the board has to pick the change up")
        assertTrue(vm.state.reduceAnimations)
        assertFalse(vm.state.haptics)
    }

    @Test
    fun theBoardDoesNotEchoItsOwnConsumableWrites() = runUnitTest {
        // The counts are deliberately not observed. This ViewModel is their
        // writer, and feeding its own writes back in would fight the spend it
        // just made — so a spend has to stick.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        val before = vm.state.treats

        vm.takeAction(GameAction.BoosterTapped(Consumable.Treat))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Treat))

        assertEquals(before - 1, vm.state.treats)
        assertEquals(before - 1, cache.get().treats, "and reach disk")
    }

    @Test
    fun leavingALevelAndComingBackKeepsIt() = runUnitTest {
        // The half a process-death test misses: switching boards inside one
        // ViewModel never went through `load`, so the snapshot was written and
        // then never read. The player's board came back after a force-quit and
        // not after a trip through the level pane, which is the more common one.
        // PlainLevel, because `cellFor` is computed against the shared test
        // level — on any other board its cells are wrong and the commit becomes
        // a strike, which is how the first version of this test passed against
        // the bug it was written for.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 1, paws = 1, timeMs = 1)
        val vm = viewModel(levelId = PlainLevel, progress = progress)
        vm.commit(cellFor(row = 1))
        val placed = vm.state.placedCells
        assertEquals(1, placed.size, "one placement, and it has to be a placement not a strike")

        vm.takeAction(GameAction.GoToLevel(PlainLevel + 1))
        assertEquals(PlainLevel + 1, vm.state.level?.id, "the fixture has to actually move")
        assertTrue(vm.state.placedCells.isEmpty(), "and the new board starts empty")

        vm.takeAction(GameAction.GoToLevel(PlainLevel))

        assertEquals(placed, vm.state.placedCells, "the board has to be waiting where it was left")
    }

    @Test
    fun retryStillThrowsTheBoardAway() = runUnitTest {
        // The exception. Retry is the one path that means it, and handing the
        // board back would make the button appear to do nothing.
        val vm = viewModel()
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }
        assertEquals(GamePhase.Lost, vm.state.phase)

        vm.takeAction(GameAction.Retry)

        assertTrue(vm.state.wrongGuesses.isEmpty(), "a retry starts clean")
        assertEquals(0, vm.state.strikesThisAttempt, "and the attempt is priced fresh")
        assertEquals(0, vm.state.livesRemaining, "but the bones it cost are gone for good")
    }

    @Test
    fun anAttemptSurvivesTheProcessBeingKilled() = runUnitTest {
        // The bug this exists for: booster spends were written to disk the moment
        // they happened and the board they paid for was not, so a force-quit
        // mid-puzzle kept the charge and lost the reasoning.
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        val level = assertNotNull(first.state.level)
        first.commit(cellFor(row = 1))
        val marked = wrongCellIn(row = 3)
        first.note(marked)
        val placed = first.state.placedCells
        val score = first.state.score.total
        assertTrue(placed.isNotEmpty(), "the fixture needs a placement to lose")

        // A new ViewModel over the same cache is what a relaunch looks like.
        val resumed = viewModel(cache = cache)

        assertEquals(level.id, resumed.state.level?.id)
        assertEquals(placed, resumed.state.placedCells, "the placements have to come back")
        assertTrue(marked in resumed.state.manualMarks, "and the player's own crosses")
        assertEquals(score, resumed.state.score.total, "and the score they earned")
        assertEquals(GamePhase.Playing, resumed.state.phase)
    }

    /**
     * The piece of the player's own bookkeeping the snapshot used to drop.
     *
     * Auto-marks are recomputed from the placements on restore, which is right,
     * and a cross the player tapped off is an exclusion from that rather than an
     * absence in it. Carrying the placements and not the exclusions handed back a
     * board with every cleared cross drawn on again, so the one gesture that
     * undoes the game's help was also the only one a relaunch reversed.
     */
    @Test
    fun aClearedAutoMarkSurvivesTheProcessBeingKilled() = runUnitTest {
        val cache = assistedCache()
        val first = viewModel(cache = cache)
        first.commit(cellFor(row = 0))
        val cleared = first.state.visibleAutoMarks.first { it !in first.state.placedCells }

        first.note(cleared)
        assertTrue(cleared in first.state.clearedMarks, "the fixture cleared nothing")
        assertTrue(cleared !in first.state.visibleAutoMarks, "the cross is still drawn")

        val resumed = viewModel(cache = cache)

        assertTrue(cleared in resumed.state.autoMarks, "the deduction has to come back")
        assertTrue(
            cleared in resumed.state.clearedMarks,
            "the resumed board forgot that the player tapped this cross off",
        )
        assertTrue(cleared !in resumed.state.visibleAutoMarks, "and so it redrew it")
    }

    @Test
    fun aResumedBoardKeepsTheBonesItAlreadySpent() = runUnitTest {
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        first.commit(wrongCellIn(row = 0))
        val remaining = first.state.livesRemaining
        val red = first.state.wrongGuesses
        assertTrue(remaining < ScoringConfig.MAX_LIVES && red.isNotEmpty())

        val resumed = viewModel(cache = cache)

        assertEquals(remaining, resumed.state.livesRemaining, "a strike survives a relaunch")
        assertEquals(red, resumed.state.wrongGuesses, "and so does the red square it left")
    }

    @Test
    fun aFinishedAttemptIsNotOfferedBack() = runUnitTest {
        // Nothing to resume once the board is done, and offering it would put a
        // won board back on screen as if it were still in play.
        val cache = InMemoryAppCache()
        val first = viewModel(cache = cache)
        val level = assertNotNull(first.state.level)
        (0 until level.size).forEach { row -> first.commit(cellFor(row)) }
        assertEquals(GamePhase.Won, first.state.phase)
        assertEquals(null, cache.get().boardInProgress, "a finished board clears the slot")

        val resumed = viewModel(cache = cache)

        assertTrue(resumed.state.placedCells.size <= 1, "only the starter dog, if any")
    }

    @Test
    fun anUntouchedBoardIsNotWorthResuming() = runUnitTest {
        // A player who glanced at a level and left should not be offered it
        // forever. Restoring an untouched board is indistinguishable from
        // starting one anyway.
        val cache = InMemoryAppCache()
        viewModel(levelId = PlainLevel, cache = cache)

        assertEquals(null, cache.get().boardInProgress)
    }

    @Test
    fun aSnapshotOfADifferentLevelIsLeftAlone() = runUnitTest {
        // Opening level 2 must not restore level 1's board onto it, and must not
        // throw level 1's board away either — the player may well go back.
        val cache = taughtCache()
        val onLevelOne = viewModel(levelId = StarterDogLevel, cache = cache)
        onLevelOne.commit(cellFor(row = 1))
        val saved = assertNotNull(cache.get().boardInProgress)

        val other = viewModel(levelId = PlainLevel, cache = cache)

        assertTrue(other.state.manualMarks.isEmpty(), "a fresh board, not the other one")
        assertEquals(saved.levelId, cache.get().boardInProgress?.levelId, "the other board is kept")
    }

    @Test
    fun pickingTheLevelYouAreAlreadyOnKeepsTheBoard() = runUnitTest {
        // Reported from a device: open the pane mid-puzzle, tap the row you are
        // on, and every mark and placement is gone. Tapping your own row is a
        // way of closing the pane, not a request to start over.
        val vm = viewModel()
        val level = assertNotNull(vm.state.level)
        vm.commit(cellFor(row = 0))
        // `tappableWrongCellOn`, not `wrongCellIn`: the latter picks the first
        // column that is not the answer without checking whether the board has
        // already crossed that square off, so on a board where it has, `note`
        // clears the cross instead of drawing one and the fixture ends up with
        // nothing to lose. Re-curving the campaign moved level 200 onto exactly
        // such a board.
        vm.note(tappableWrongCellOn(vm))
        val placed = vm.state.placedCells
        val marks = vm.state.manualMarks
        assertTrue(placed.isNotEmpty() && marks.isNotEmpty(), "the fixture needs something to lose")

        vm.takeAction(GameAction.LevelsOpened)
        vm.takeAction(GameAction.GoToLevel(level.id))

        assertEquals(placed, vm.state.placedCells, "the placements have to survive")
        assertEquals(marks, vm.state.manualMarks, "and so do the player's own crosses")
        assertFalse(vm.state.drawerOpen, "but the pane still closes")
    }

    @Test
    fun pickingTheLevelYouAreOnAfterLosingDoesRestart() = runUnitTest {
        // The other half. Once the attempt is over there is nothing to protect,
        // and refusing to restart would strand the player on a dead board.
        val vm = viewModel()
        val level = assertNotNull(vm.state.level)
        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }
        assertEquals(GamePhase.Lost, vm.state.phase)

        vm.takeAction(GameAction.GoToLevel(level.id))

        assertEquals(GamePhase.Playing, vm.state.phase)
        assertEquals(0, vm.state.strikesThisAttempt)
        assertEquals(0, vm.state.livesRemaining, "restarting is not a way to buy bones")
    }

    @Test
    fun pickingALevelClosesTheDrawer() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 1, paws = 1, timeMs = 1)
        val vm = viewModel(levelId = StarterDogLevel, progress = progress)
        vm.takeAction(GameAction.LevelsOpened)

        vm.takeAction(GameAction.GoToLevel(StarterDogLevel + 1))

        assertEquals(StarterDogLevel + 1, vm.state.level?.id)
        assertFalse(vm.state.drawerOpen, "the pane must not survive the level it launched")
    }

    @Test
    fun theStandingAdOfferRefillsBonesWithoutEverReducingThem() = runUnitTest {
        // A holding *above* the floor, because that is the only one the two
        // readings of this disagree about. This used to top up at three with a
        // floor of three, where `maxOf(held, refillTo())` and a plain
        // assignment give the same answer — so the half of the name after the
        // "without" was never tested at all, on the one path where a stash from
        // level rewards is the normal state.
        val cache = InMemoryAppCache().apply { set(AppData(bones = Stash)) }
        val vm = viewModel(cache = cache)
        assertEquals(Stash, vm.state.livesRemaining, "the fixture has to open above the floor")

        vm.takeAction(GameAction.RefillBones)
        settle()
        assertEquals(Stash, vm.state.livesRemaining, "watching an ad cost the player bones")
        assertEquals(Stash, cache.get().bones, "and the smaller number reached disk")

        // The other half: from below the floor it still fills.
        repeat(Stash - 1) { vm.commit(wrongCellIn(row = it)) }
        assertEquals(1, vm.state.livesRemaining, "the fixture has to actually cost lives")

        vm.takeAction(GameAction.RefillBones)
        settle()
        assertEquals(ConsumableRefillTo, vm.state.livesRemaining)
    }

    @Test
    fun aClearIsHandedToTheAchievementLogWithTheFactsTheFoldNeeds() = runUnitTest {
        val badges = RecordingAchievements()
        val vm = viewModel(achievements = badges)
        val level = assertNotNull(vm.state.level)

        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }
        assertEquals(GamePhase.Won, vm.state.phase, "the fixture has to actually finish")

        val recorded = badges.recorded.single()
        assertEquals(level.id, recorded.levelId)
        assertEquals(PlayMode.Campaign, recorded.mode)
        assertEquals(level.size, recorded.size)
        assertTrue(recorded.completed)
        assertEquals(vm.state.attemptScore, recorded.score)
        assertEquals(vm.state.paws, recorded.paws)
        assertEquals(0, recorded.strikes, "a clean run has no strikes")
        assertEquals(level.size, recorded.bestCombo, "an unbroken run is the whole board")
        assertEquals(0, recorded.sniffsUsed)
        assertEquals(0, recorded.treatsUsed)
        assertTrue(recorded.isFirstClear, "nothing had cleared this level before")
        assertEquals(0, recorded.previousBestPaws)
        assertEquals(FixedHour, recorded.localHour)
    }

    @Test
    fun aReplayIsNotAFirstClear() = runUnitTest {
        // The reason this matters: "levels cleared" counts levels. If a replay
        // read as a first clear, one level replayed a hundred times would earn
        // the hundred-level badge.
        val badges = RecordingAchievements()
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 5_000, paws = 2, timeMs = 9_000)
        val vm = viewModel(progress = progress, achievements = badges)
        val level = assertNotNull(vm.state.level)

        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }

        val recorded = badges.recorded.single()
        assertFalse(recorded.isFirstClear)
        assertEquals(2, recorded.previousBestPaws, "the fold needs the bar this attempt had to beat")
    }

    @Test
    fun aFailedAttemptIsRecordedToo() = runUnitTest {
        // Losses are evidence about how someone plays. Recording only wins would
        // make the log a record of successes, which is a different thing.
        val badges = RecordingAchievements()
        val vm = viewModel(achievements = badges)

        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }
        assertEquals(GamePhase.Lost, vm.state.phase)

        val recorded = badges.recorded.single()
        assertFalse(recorded.completed)
        assertEquals(0, recorded.paws)
        assertEquals(ScoringConfig.MAX_LIVES, recorded.strikes)
        assertFalse(recorded.isFirstClear)
    }

    @Test
    fun spentBoostersAreCountedPerAttemptAndResetOnRetry() = runUnitTest {
        val badges = RecordingAchievements()
        val vm = viewModel(achievements = badges)
        val level = assertNotNull(vm.state.level)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Treat))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Treat))
        assertEquals(ConsumableRefillTo - 1, vm.state.treats, "the fixture has to actually spend one")

        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }
        assertEquals(1, badges.recorded.single().treatsUsed)

        // A retry starts a new attempt, and "cleared without help" is a question
        // about this attempt, not about the session.
        vm.takeAction(GameAction.Retry)
        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }
        assertEquals(0, badges.recorded.last().treatsUsed, "spends must not carry across attempts")
    }

    @Test
    fun aDailyResolvesAgainstTheDailyPackAndIgnoresTheRoutesId() = runUnitTest {
        // The two packs share a number line, so an id alone does not name a
        // board. The route's id is only a hint; the status is what decides,
        // because the board and the date it will be recorded against have to
        // come from one snapshot.
        val vm = viewModel(levelId = 1, isDaily = true, daily = FakeDaily(levelId = DailyLevel))

        val opened = assertNotNull(vm.state.level)
        assertEquals(DailyLevel, opened.id)
        assertEquals(LevelPacks.daily.byId(DailyLevel), opened)
        assertTrue(
            opened != LevelPacks.campaign.byId(DailyLevel),
            "daily $DailyLevel and campaign $DailyLevel are different boards",
        )
        assertTrue(vm.state.isDaily)
        assertEquals(GamePhase.Playing, vm.state.phase)
    }

    @Test
    fun aSpentDayCannotBePlayedAgain() = runUnitTest {
        // One attempt per day still holds — the board opens on its result rather
        // than in play, and nothing on it can reach the repository. What changed
        // is that it opens at all: refusing outright is what left a player
        // dumped into the campaign with no way back to the daily.
        val daily = FakeDaily(result = completedToday())

        val vm = viewModel(isDaily = true, daily = daily)

        assertEquals(GamePhase.Recap, vm.state.phase)
        assertTrue(daily.writes.isEmpty())

        vm.commit(cellFor(row = 0))
        vm.takeAction(GameAction.Retry)
        vm.takeAction(GameAction.RefillBones)

        assertEquals(GamePhase.Recap, vm.state.phase, "nothing on a spent day is a control")
        assertEquals(0, vm.state.dogsPlaced)
        assertTrue(daily.writes.isEmpty())
    }

    @Test
    fun aDailyClearIsWrittenToTheDailyAndNotToCampaignProgress() = runUnitTest {
        val daily = FakeDaily(levelId = DailyLevel)
        val progress = InMemoryProgress()
        val vm = viewModel(isDaily = true, daily = daily, progress = progress)

        solveCurrent(vm)

        assertEquals(GamePhase.Won, vm.state.phase)
        val written = daily.writes.single()
        assertEquals(DailyDate, written.date)
        assertEquals(DailyOutcome.Completed, written.outcome)
        assertEquals(vm.state.attemptScore, written.score)
        assertEquals(vm.state.paws, written.paws)

        assertTrue(
            progress.all().isEmpty(),
            "a daily may not touch campaign progress — not even an attempt row",
        )
        assertEquals(LevelRecord.FIRST_LEVEL_ID, progress.unlockedThrough())
        assertEquals(
            LevelRecord.FIRST_LEVEL_ID,
            vm.state.unlockedThrough,
            "daily $DailyLevel must not unlock campaign $DailyLevel",
        )
    }

    @Test
    fun aDailyOpeningDoesNotWidenTheCampaignFrontier() = runUnitTest {
        // The drawer unlocks against `unlockedThrough`, and the level on screen
        // is normally proof the player reached it. It is no such proof here.
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 1, paws = 1, timeMs = 1)
        val vm = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), progress = progress)

        vm.takeAction(GameAction.LevelsOpened)

        assertEquals(StarterDogLevel + 1, vm.state.unlockedThrough)
    }

    @Test
    fun aDailyClearReachesTheAchievementLogWithTheStreakItProduced() = runUnitTest {
        // The streak *after* the write, which is the whole point: reading it
        // before recording the clear reports the number the player had
        // yesterday, and the log has no way to notice.
        val badges = RecordingAchievements()
        val vm = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel), achievements = badges)

        solveCurrent(vm)

        val recorded = badges.recorded.single()
        assertEquals(PlayMode.Daily, recorded.mode)
        assertEquals(DailyLevel, recorded.levelId)
        assertTrue(recorded.completed)
        assertEquals(OpeningStreak + 1, recorded.dailyStreakDays)
        assertEquals(OpeningStreak + 1, vm.state.dailyStreak, "the win sheet shows the same number")
    }

    @Test
    fun aCampaignClearIsStillCampaignAndCarriesNoStreak() = runUnitTest {
        val badges = RecordingAchievements()
        val vm = viewModel(achievements = badges)

        solve(vm)

        val recorded = badges.recorded.single()
        assertEquals(PlayMode.Campaign, recorded.mode)
        assertEquals(0, recorded.dailyStreakDays)
    }

    @Test
    fun leavingALostDailyDoesNotSpendTheDay() = runUnitTest {
        // R16, and the whole of it. Tapping Levels on a lost daily wrote
        // `onFailed`, which spends the day — so the player landed in the
        // campaign with today closed behind them and nothing said about it.
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily)

        loseCurrent(vm)
        assertEquals(GamePhase.Lost, vm.state.phase)
        assertTrue(daily.writes.isEmpty(), "the revive is still on the table")

        vm.takeAction(GameAction.LevelsOpened)

        assertTrue(daily.writes.isEmpty(), "walking away is not a forfeit")
        assertEquals(null, daily.status().result, "and the day is still open")
    }

    /**
     * SD-49. There is no longer *any* sequence a lost daily offers that spends
     * the day: the one control that did — Give up on today — is gone, and every
     * one that replaced it writes nothing. Only a clear ends a day now.
     */
    @Test
    fun nothingOnALostDailySheetSpendsTheDay() = runUnitTest {
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily)
        loseCurrent(vm)

        vm.takeAction(GameAction.LevelsOpened)
        vm.takeAction(GameAction.LevelsClosed)
        vm.takeAction(GameAction.Retry)
        loseCurrent(vm)
        vm.takeAction(GameAction.RefillBones)

        assertTrue(daily.writes.isEmpty(), "a day is spent by finishing it and by nothing else")
        assertEquals(null, daily.status().result)
        assertTrue(vm.state.daily?.playable == true, "and the card still offers it")
    }

    /**
     * The lose sheet's only exit is the level pane, and it has to be drawn
     * *over* the sheet rather than instead of it. `NavigateBack` pops the start
     * destination, and on the campaign the start destination is the board, so
     * the one control offered to a player who had just lost closed the app.
     */
    @Test
    fun losingAndTappingLevelsOpensTheDrawerRatherThanTheDoor() = runUnitTest {
        val vm = viewModel()
        val events = eventsOf(vm)
        loseCurrent(vm)

        vm.takeAction(GameAction.LevelsOpened)

        assertTrue(vm.state.drawerOpen, "the pane is the whole way off this sheet")
        assertEquals(GamePhase.Lost, vm.state.phase, "and the sheet stays up behind it")
        assertTrue(
            events.none { it == GameEvent.NavigateBack },
            "losing still walked the player out of the app",
        )
    }

    /**
     * SD-115, on the sheet it was reported from. The recap has exactly one
     * control, so it is the sheet where a dead Levels button leaves a player
     * with nothing at all to press.
     *
     * It used to send the `Leave` action, which is `NavigateBack`. The daily
     * carries a deep link of its own, so its route is sometimes the start
     * destination, and popping the start destination moves nothing on screen —
     * which is the whole of "I just clicked on Level levels, but it did
     * nothing". The pane is drawn over the recap instead, and the recap stays
     * where it is behind it.
     */
    @Test
    fun theRecapsOnlyControlOpensThePaneRatherThanPoppingTheRoute() = runUnitTest {
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel, result = completedToday()),
        )
        val events = eventsOf(vm)
        assertEquals(GamePhase.Recap, vm.state.phase)

        vm.takeAction(GameAction.LevelsOpened)

        assertTrue(vm.state.drawerOpen, "the recap's one way out has to lead somewhere")
        assertEquals(GamePhase.Recap, vm.state.phase, "and the sheet stays up behind it")
        assertTrue(
            events.none { it == GameEvent.NavigateBack },
            "the one control on a spent day popped the route instead of opening the pane",
        )
    }

    @Test
    fun aLostDailyComesBackWhereItWasLeft() = runUnitTest {
        // The other half of leaving without forfeiting: the day stays open, so
        // reopening it has to hand back the *position*. A blank board would be
        // the fresh run one-attempt-per-day exists to refuse.
        val cache = InMemoryAppCache()
        val daily = FakeDaily(levelId = DailyLevel)
        val first = viewModel(isDaily = true, daily = daily, cache = cache)
        val board = assertNotNull(first.state.level)
        first.commit(board.board.cellAt(0, board.solution[0]))
        loseCurrent(first)
        val red = first.state.wrongGuesses
        val placed = first.state.placedCells
        first.takeAction(GameAction.LevelsOpened)

        val reopened = viewModel(isDaily = true, daily = daily, cache = cache)

        assertEquals(GamePhase.Playing, reopened.state.phase)
        assertEquals(placed, reopened.state.placedCells, "the dogs have to come back")
        assertEquals(red, reopened.state.wrongGuesses, "and the squares that cost bones")
        assertEquals(0, reopened.state.livesRemaining, "but not the bones they cost")
    }

    @Test
    fun aRevivedDailyCanStillBeCleared() = runUnitTest {
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily)
        loseCurrent(vm)

        vm.takeAction(GameAction.RefillBones)
        assertEquals(GamePhase.Playing, vm.state.phase)
        solveCurrent(vm)

        assertEquals(DailyOutcome.Completed, daily.writes.single().outcome)
    }

    @Test
    fun aSpentDailyOpensOnItsResultRatherThanBouncingTheRoute() = runUnitTest {
        // The symptom the player actually reported: "I couldn't open back up the
        // daily board." `todaysBoard()` returned null once the day had a result,
        // so the route popped itself and dropped them into the campaign.
        val done = DailyResult(
            date = DailyDate,
            levelIndex = DailyLevel - 1,
            outcome = DailyOutcome.Completed,
            score = 4_200,
            paws = 3,
            timeMs = 90_000,
        )
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel, result = done),
        )

        assertEquals(GamePhase.Recap, vm.state.phase)
        assertEquals(done, vm.state.dailyRecap)
        assertEquals(DailyLevel, vm.state.level?.id, "the day's own board, not a placeholder")
        assertEquals(3, vm.state.paws)
    }

    @Test
    fun theCardStillOffersASpentDay() = runUnitTest {
        // The drawer's half. `playDaily` refused once the day was over, so the
        // card went inert and there was no route back in at all.
        val vm = viewModel(
            daily = FakeDaily(levelId = DailyLevel, result = completedToday()),
        )
        val events = eventsOf(vm)
        vm.takeAction(GameAction.LevelsOpened)

        vm.takeAction(GameAction.PlayDaily)

        assertEquals(GameEvent.OpenDaily(DailyLevel), events.lastOrNull())
        assertFalse(vm.state.drawerOpen, "the pane still closes")
    }

    @Test
    fun twoTapsOnTheDailyCardStartOneDaily() = recordingEvents { appEvents ->
        runUnitTest {
            // The pane slides out rather than vanishing, so the card is still
            // drawn and still hittable while it goes, and `drawerOpen` could
            // not have gated this anyway: `state` lags `updateState` by a
            // dispatch, so both taps are in the channel before the close
            // renders. Two `OpenDaily` a frame apart push the route twice, and
            // replayed navigation events are what crashed NavController in
            // production. `daily.started` is the denominator of the daily
            // funnel, so the second one also inflates every conversion on it.
            val vm = viewModel(daily = FakeDaily(levelId = DailyLevel))
            val events = eventsOf(vm)
            vm.takeAction(GameAction.LevelsOpened)

            vm.takeAction(GameAction.PlayDaily)
            vm.takeAction(GameAction.PlayDaily)
            settle()

            assertEquals(
                1,
                events.count { it is GameEvent.OpenDaily },
                "the second tap pushed the daily route again",
            )
            assertEquals(
                1,
                appEvents.attributesOf("daily.started").size,
                "the second tap reported its own start",
            )
        }
    }

    @Test
    fun hammeringTheDailyCardStillStartsOneDaily() = runUnitTest {
        // A tap that is refused re-marks the route as open, so a card being
        // hammered cannot walk past the window one tap at a time. Three taps
        // 400ms apart are each inside it and together are not, which is what
        // the same card being held down through the pane's slide-out looks
        // like.
        val vm = viewModel(daily = FakeDaily(levelId = DailyLevel))
        val events = eventsOf(vm)
        vm.takeAction(GameAction.LevelsOpened)

        repeat(3) {
            vm.takeAction(GameAction.PlayDaily)
            settle()
            clock += AHammerGap
        }

        assertEquals(
            1,
            events.count { it is GameEvent.OpenDaily },
            "a tap the guard refused let the window lapse under it",
        )
    }

    @Test
    fun comingBackFromTheDailyAndTappingAgainStartsItAgain() = recordingEvents { appEvents ->
        runUnitTest {
            // The other direction, and the one a guard is most likely to break.
            // Playing the daily twice in a session is ordinary — the card is in
            // the drawer of every board — so the question is "is the daily
            // already what is in front", never "has it been started before". A
            // flag that never cleared would answer the second one and leave the
            // card dead for the rest of the session.
            val vm = viewModel(daily = FakeDaily(levelId = DailyLevel))
            val events = eventsOf(vm)
            vm.takeAction(GameAction.LevelsOpened)
            vm.takeAction(GameAction.PlayDaily)
            settle()

            clock += ARoundTrip
            vm.takeAction(GameAction.LevelsOpened)
            vm.takeAction(GameAction.PlayDaily)
            settle()

            assertEquals(
                2,
                events.count { it is GameEvent.OpenDaily },
                "the player could not get back into the daily",
            )
            assertEquals(2, appEvents.attributesOf("daily.started").size)
        }
    }

    @Test
    fun theDailyCardDoesNotReopenTheDailyItIsAlreadyOn() = runUnitTest {
        // The card knows this already — it draws Current instead of Play, and
        // withholds Review when the recap on screen is the one it would open —
        // but the card is not the only caller. The campaign ending sheet offers
        // the daily too, and the accessibility path and the deep link both
        // reach a view model rather than a button.
        val vm = viewModel(isDaily = true, daily = FakeDaily(levelId = DailyLevel))
        val events = eventsOf(vm)
        vm.takeAction(GameAction.LevelsOpened)

        vm.takeAction(GameAction.PlayDaily)
        settle()

        assertTrue(
            events.none { it is GameEvent.OpenDaily },
            "the daily pushed a second copy of its own route",
        )
        assertFalse(vm.state.drawerOpen, "the pane still closes, as it does for the level you are on")
    }

    @Test
    fun aDailyRouteOpenedWhileTheSwitchIsOffStartsNoAttempt() = runUnitTest {
        // The card honoured the switch and the route did not, and the card is
        // not the only way in: `sodogku://game?daily=true` is a home-screen
        // shortcut that lands on this route directly, as does a back stack
        // restored after somebody threw the switch. A killed daily was still
        // playable, still wrote a result and still fed the streak.
        val daily = FakeDaily(levelId = DailyLevel, enabled = false)
        val vm = viewModel(isDaily = true, daily = daily)
        val events = eventsOf(vm)
        settle()

        assertNull(vm.state.level, "a daily switched off still put a board on screen")
        assertTrue(vm.state.phase != GamePhase.Playing, "a daily switched off still started an attempt")
        assertTrue(events.any { it == GameEvent.NavigateBack }, "the route sat on an empty board")
    }

    @Test
    fun aSpentDayStillOpensOnItsResultAfterTheSwitchIsThrown() = runUnitTest {
        // The deliberate limit on the line above. The lever stops the day being
        // played; a score already written is the player's, and refusing to show
        // it back to them is not what the lever is for.
        val done = completedToday()
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel, enabled = false, result = done),
        )

        assertEquals(GamePhase.Recap, vm.state.phase, "a spent day was hidden by the kill switch")
        assertEquals(done, vm.state.dailyRecap)
    }

    @Test
    fun aDailyThatIsSwitchedOffOpensNothing() = runUnitTest {
        val vm = viewModel(daily = FakeDaily(levelId = DailyLevel, enabled = false))
        val events = eventsOf(vm)
        vm.takeAction(GameAction.LevelsOpened)

        vm.takeAction(GameAction.PlayDaily)

        assertTrue(events.none { it is GameEvent.OpenDaily }, "the kill switch still kills")
        assertTrue(vm.state.drawerOpen, "and the pane stays put rather than closing on nothing")
    }

    /**
     * SD-49, and the reversal it rests on. Start over used to be the one control
     * the daily withheld, on the grounds that a second run would be a run at a
     * board whose score was committed to a date. It never was: a lost daily has
     * written nothing, and a day that *has* written something opens on its recap
     * instead of its board.
     */
    @Test
    fun aLostDailyCanBeStartedFromTheBeginning() = runUnitTest {
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily)
        val board = assertNotNull(vm.state.level)
        vm.commit(board.board.cellAt(0, board.solution[0]))
        loseCurrent(vm)
        assertTrue(vm.state.placedCells.isNotEmpty(), "there is a position to throw away")

        vm.takeAction(GameAction.Retry)

        assertEquals(GamePhase.Playing, vm.state.phase, "the board has to come back")
        assertEquals(DailyLevel, vm.state.level?.id, "and it is still today's board")
        assertTrue(vm.state.placedCells.isEmpty(), "from the beginning means from nothing")
        assertTrue(vm.state.wrongGuesses.isEmpty())
    }

    @Test
    fun restartingTheDailyWritesNoResultAndTheClearStillWritesOne() = runUnitTest {
        // The trap worth checking. `daily_result` is insert-only with the date
        // as its key, so a restart that wrote anything would lock the day
        // against the clear the restart exists to make possible.
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily)
        loseCurrent(vm)

        vm.takeAction(GameAction.Retry)
        assertTrue(daily.writes.isEmpty(), "starting over is not a result")

        solveCurrent(vm)

        val written = daily.writes.single()
        assertEquals(DailyOutcome.Completed, written.outcome, "one attempt per day, and it counted")
        assertEquals(DailyDate, written.date)
    }

    @Test
    fun restartingTheDailyMovesNeitherStreak() = runUnitTest {
        // The streak folds over `play_day` and counts any finished board, so a
        // restart is no longer the question it was when the daily fed it. It
        // writes to neither table, and both numbers have to hold still.
        val streak = SilentStreak(current = 6)
        val daily = FakeDaily(levelId = DailyLevel, streak = OpeningStreak)
        val vm = viewModel(isDaily = true, daily = daily, streak = streak)
        loseCurrent(vm)

        vm.takeAction(GameAction.Retry)

        assertEquals(6, vm.state.playStreak, "turning up today already counted")
        assertEquals(0, streak.boardsRecorded, "and a restart is not a finished board")
        assertEquals(OpeningStreak, daily.status().streak, "the daily's own run is untouched")
    }

    /**
     * Found by the test above. `startAttempt` builds a fresh `GameState` rather
     * than copying one, so a field it does not name is silently reset — and
     * nothing puts this one back, because `streak.observe()` is
     * `distinctUntilChanged` over a repository that only re-emits on a finished
     * board or at midnight. Every Start over, every Next level and every jump
     * from the pane blanked the flame for the rest of the session.
     */
    @Test
    fun startingABoardOverKeepsTheFlameInThePane() = runUnitTest {
        val vm = viewModel(streak = SilentStreak(current = 9))
        assertEquals(9, vm.state.playStreak)
        loseCurrent(vm)

        vm.takeAction(GameAction.Retry)

        assertEquals(9, vm.state.playStreak, "a new attempt is not a new day")
    }

    /**
     * The generalisation of the test above, and the reason it exists at all.
     *
     * `playStreak` was found by hand, one field at a time, and the eight the
     * same sweep turned up next — `autoMarkVisible`, `colorblind`, `haptics`,
     * `reduceAnimations`, `showAchievements`, `refillTo`, `isPro`,
     * `explainedBoosters` — could each be deleted from `startAttempt` with the
     * whole suite green. A test per field would have covered those eight and
     * gone stale on the ninth, which is exactly how this happened.
     *
     * So the assertion is a projection: everything that is not about *this
     * attempt at this board*, either side of a Start over. A field added to
     * [GameState] tomorrow is in the comparison the day it lands.
     *
     * A campaign board, so a field only a daily ever sets — `showDailyIntro` is
     * the one today — is equal here for the wrong reason and needs its own
     * fixture. Everything else `load` reads is moved off its default below.
     */
    @Test
    fun startingABoardOverCarriesEverythingThatIsNotAboutTheBoard() = runUnitTest {
        val raisedRefillTo = 4
        val heldSniffs = 7
        val heldTreats = 9
        val cache = InMemoryAppCache().apply {
            set(
                AppData(
                    hasCompletedTutorial = true,
                    autoMarkEnabled = true,
                    colorblindMode = true,
                    hapticsEnabled = false,
                    reduceAnimations = true,
                    achievementsVisible = false,
                    explainedBoosters = setOf(Consumable.Sniff.name),
                    bones = Stash,
                    sniffs = heldSniffs,
                    treats = heldTreats,
                ),
            )
        }
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 900, paws = 3, timeMs = 4_000)
        val vm = viewModel(
            cache = cache,
            progress = progress,
            entitlements = ProEntitlements(),
            streak = SilentStreak(current = 9),
            achievements = RecordingAchievements(
                unlocked = mapOf(AchievementId.FirstSteps to Unlock(FreshUnlockAt)),
            ),
            config = configOf(
                "boosters.refillTo" to raisedRefillTo,
                "boosters.treatSchedule" to everyN(SEVEN),
                "features.achievements" to false,
                "features.boosters" to false,
                "ads.enabled" to false,
            ),
        )
        // The pane's rows are carried too, and they are the one field here that
        // is never loaded until something asks for them.
        vm.takeAction(GameAction.LevelsOpened)
        settle()
        // A board with play on it, so the fields the projection drops genuinely
        // differ across the retry. Without this the exclusion list would be
        // decoration and nobody adding a field would be made to think about it.
        vm.commit(cellFor(row = 0))
        vm.note(freeCell(vm))
        vm.commit(wrongCellIn(row = 1))
        val before = vm.state

        // The fixture's own inventory, not the assertion. Every settings read
        // in `load` has to land somewhere off its default, or the comparison
        // below would hold just as well for a board that never had any of them.
        assertTrue(before.autoMarkVisible)
        assertTrue(before.colorblind)
        assertFalse(before.haptics)
        assertTrue(before.reduceAnimations)
        assertFalse(before.showAchievements)
        assertFalse(before.achievementsEnabled)
        assertFalse(before.boostersEnabled)
        assertFalse(before.adsEnabled)
        assertEquals(raisedRefillTo, before.refillTo)
        assertTrue(before.isPro)
        assertEquals(setOf(Consumable.Sniff), before.explainedBoosters)
        assertTrue(before.records.isNotEmpty())
        assertEquals(9, before.playStreak)
        assertEquals(heldSniffs, before.sniffs)
        assertEquals(heldTreats, before.treats)
        assertTrue(before.treatBands.isNotEmpty())
        assertEquals(1, before.newBadgeCount)

        vm.takeAction(GameAction.Retry)
        settle()

        assertEquals(before.withoutTheBoard(), vm.state.withoutTheBoard())
    }

    @Test
    fun aSpentDailyHasNothingToStartOver() = runUnitTest {
        // The recap draws the day's board as a backdrop. Restarting from there
        // would put a playable board under a result that is already written.
        val vm = viewModel(
            isDaily = true,
            daily = FakeDaily(levelId = DailyLevel, result = completedToday()),
        )
        assertEquals(GamePhase.Recap, vm.state.phase)

        vm.takeAction(GameAction.Retry)

        assertEquals(GamePhase.Recap, vm.state.phase, "a finished day is not an attempt")
    }

    @Test
    fun aLostCampaignLevelWritesNothingToTheDaily() = runUnitTest {
        val daily = FakeDaily()
        val vm = viewModel(daily = daily)

        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }
        vm.takeAction(GameAction.LevelsOpened)

        assertTrue(daily.writes.isEmpty())
    }

    @Test
    fun theCardFollowsTheObservedStatus() = runUnitTest {
        // Observed rather than fetched, because the repository re-emits at local
        // midnight and a drawer left open has to pick the new board up.
        val vm = viewModel(daily = FakeDaily(levelId = DailyLevel))

        val status = assertNotNull(vm.state.daily)
        assertEquals(DailyDate, status.date)
        assertEquals(DailyLevel, status.levelId)
        assertEquals(OpeningStreak, status.streak)
        assertTrue(status.playable)
    }

    @Test
    fun playingTheDailyFromTheDrawerClosesIt() = runUnitTest {
        val vm = viewModel(daily = FakeDaily(levelId = DailyLevel))
        vm.takeAction(GameAction.LevelsOpened)

        vm.takeAction(GameAction.PlayDaily)

        assertFalse(vm.state.drawerOpen)
        assertEquals(PlainLevel, vm.state.level?.id, "the daily opens on its own route, not in place")
    }

    @Test
    fun everyFreezeOutcomeSaysSomething() = runUnitTest {
        // A freeze that resolves silently is indistinguishable from a crash, and
        // Declined — the player closing the ad early — is the branch most likely
        // to be read as one.
        val cases = listOf(
            FreezeResult.Applied(DailyDate, streak = 9) to FreezeMessage.Applied(9),
            FreezeResult.Declined to FreezeMessage.Declined,
            FreezeResult.NoneLeft to FreezeMessage.NoneLeft,
            FreezeResult.NothingToFreeze to FreezeMessage.NothingToFreeze,
        )
        cases.forEach { (result, expected) ->
            val daily = FakeDaily(freezeResult = result)
            val vm = viewModel(daily = daily)

            vm.takeAction(GameAction.UseFreeze)

            assertEquals(expected, vm.state.freezeMessage, "$result was not reported")
            assertEquals(1, daily.freezesRequested)

            vm.takeAction(GameAction.DismissFreezeMessage)
            assertEquals(null, vm.state.freezeMessage)
        }
    }

    @Test
    fun everyRestoreOutcomeSaysSomething() = runUnitTest {
        val cases = listOf(
            RestoreResult.Applied(days = 3, streak = 41) to FreezeMessage.Restored(3, 41),
            RestoreResult.Declined to FreezeMessage.Declined,
            RestoreResult.NoneLeft to FreezeMessage.RestoreNoneLeft,
            RestoreResult.OutOfReach to FreezeMessage.RestoreOutOfReach,
            RestoreResult.NothingToRestore to FreezeMessage.NothingToFreeze,
        )
        cases.forEach { (result, expected) ->
            val daily = FakeDaily(restoreResult = result)
            val vm = viewModel(daily = daily)

            vm.takeAction(GameAction.RestoreStreak)

            assertEquals(expected, vm.state.freezeMessage, "$result was not reported")
            assertEquals(1, daily.restoresRequested)
            assertEquals(0, daily.freezesRequested, "the restore does not quietly spend a freeze")

            vm.takeAction(GameAction.DismissFreezeMessage)
            assertEquals(null, vm.state.freezeMessage)
        }
    }

    @Test
    fun aFreezeThatBlowsUpIsStillAnswered() = runUnitTest {
        val vm = viewModel(daily = FakeDaily(freezeThrows = true))

        vm.takeAction(GameAction.UseFreeze)

        assertEquals(FreezeMessage.Unavailable, vm.state.freezeMessage)
    }

    @Test
    fun theTutorialTeachesOnItsOwnBoardAndNotOnLevelOne() = runUnitTest {
        // R3. The lesson used to run over campaign levels 1 to 3, so a player's
        // first three real boards were spent under a scrim and every highlight
        // landed wherever the generator happened to put it.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())

        assertEquals(TutorialBoard.LEVEL_ID, vm.state.level?.id)
        assertEquals(TutorialBoard.level.board, vm.state.level?.board)
        assertTrue(vm.state.isRehearsal)
        assertEquals(TutorialStep.StarterDog, vm.state.tutorial)
        assertEquals(GamePhase.Playing, vm.state.phase)
    }

    @Test
    fun theRehearsalTouchesNothingThatCounts() = runUnitTest {
        // "It is a rehearsal" is only true if none of it is written down. Each
        // of these was a real write before the demo board existed, because the
        // tutorial was running on a level the game was recording.
        val cache = untaughtCache()
        cache.set(cache.get().copy(hasCompletedTutorial = false, bones = ScoringConfig.MAX_LIVES))
        val progress = InMemoryProgress()
        val achievements = RecordingAchievements()
        val vm = viewModel(
            levelId = FirstGuidedLevel,
            cache = cache,
            progress = progress,
            achievements = achievements,
        )

        // Stopped on the last step, so the board under test is still the demo
        // one. Running to the end would hand over to level 1, and level 1
        // recording its own attempt is correct rather than a leak.
        vm.driveTo(TutorialStep.Graduation)

        assertTrue(vm.state.isRehearsal, "the lesson left the demo board early")
        assertEquals(0, progress.record(TutorialBoard.LEVEL_ID).attempts, "the demo board was recorded")
        assertEquals(0, progress.record(FirstGuidedLevel).attempts, "level 1 was recorded early")
        assertEquals(FirstGuidedLevel, progress.unlockedThrough(), "the rehearsal moved the frontier")
        assertTrue(achievements.recorded.isEmpty(), "the rehearsal reached the achievement log")
        assertEquals(ScoringConfig.MAX_LIVES, cache.get().bones, "the lesson spent a bone")
        assertEquals(null, cache.get().boardInProgress, "the demo board took the in-progress slot")
    }

    @Test
    fun theRehearsalEmitsNothingUnderGame() = recordingEvents { events ->
        runUnitTest {
            // The registry promises the practice board emits no `game.*` at
            // all, and until this test the promise was kept by three separate
            // `rehearsing` guards that nothing checked: `game.level_started`,
            // `game.commit` and `game.drag` could all be un-guarded without a
            // single game test moving. What that costs is not an empty panel
            // but a plausible one. Every install's first `game.level_started`
            // would be the demo board, at a level id nobody can play and
            // difficulty 0, inside the campaign funnel.
            val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
            assertTrue(vm.state.isRehearsal, "the fixture never entered the rehearsal")

            // On the last step, where the script is done asking for gestures:
            // a drag is not part of the curriculum, so `endStroke` is the one
            // guard the script cannot reach on its own.
            vm.driveTo(TutorialStep.Graduation)
            vm.takeAction(GameAction.DragStarted(freeCell(vm)))
            vm.takeAction(GameAction.DragEnded)
            settle()
            vm.runScript()

            // Everything up to the graduation, because `tutorial.completed` is
            // immediately followed by level 1 opening, and level 1 emitting
            // `game.level_started` is the handover working, not a leak.
            val duringRehearsal = events.all.takeWhile { it.first != "tutorial.completed" }
            assertTrue(
                events.all.any { it.first == "tutorial.completed" },
                "the script never finished, so the window below proves nothing: ${events.all.map { it.first }}",
            )
            assertTrue(
                duringRehearsal.none { it.first.startsWith("game.") },
                "the rehearsal reached the play funnels: ${duringRehearsal.map { it.first }}",
            )
        }
    }

    @Test
    fun aWrongGuessOnTheRehearsalBoardCostsNothing() = runUnitTest {
        // `features.md#onboarding-and-the-tutorial` asks the player to get one
        // wrong on purpose. Charging for following instructions is the failure;
        // charging for the *second* one used to be the rule, and a whole board
        // that costs nothing cannot get out of step with itself the way a
        // one-shot flag could.
        val cache = untaughtCache()
        val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)
        vm.driveTo(TutorialStep.TryAWrongOne)

        vm.commit(vm.state.tutorialCells.first())

        assertEquals(TutorialStep.WrongExplained, vm.state.tutorial)
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining, "the taught mistake cost a bone")
        assertEquals(0, vm.state.strikesThisAttempt)
    }

    @Test
    fun theBonesPillKeepsOpeningItsExplainer() = runUnitTest {
        // Sniff and Treat stop explaining once the player knows them, because a
        // later tap genuinely spends one. A bone is only ever spent by guessing
        // wrong, so there is nothing for its tap to fall through to: it fell
        // through to a branch that clears a prompt nobody opened, and the pill
        // went dead for the rest of the install while keeping its press
        // animation and its label.
        val vm = viewModel()

        vm.takeAction(GameAction.BoosterTapped(Consumable.Bone))
        assertEquals(Consumable.Bone, vm.state.boosterPrompt)
        // Confirming, not dismissing. `markExplained` runs in `spend`, so only
        // this path puts Bone in `explainedBoosters` — and being explained is
        // the precondition for the fall-through that broke the pill. A first
        // draft of this test dismissed instead, never marked it explained, and
        // passed against the bug.
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Bone))
        settle()
        assertEquals(null, vm.state.boosterPrompt, "the prompt did not close")
        assertTrue(Consumable.Bone in vm.state.explainedBoosters, "the bone was never marked explained")

        vm.takeAction(GameAction.BoosterTapped(Consumable.Bone))

        assertEquals(Consumable.Bone, vm.state.boosterPrompt, "the bones pill stopped responding")
    }

    @Test
    fun aKnownSniffIsSpentRatherThanExplainedAgain() = runUnitTest {
        // The other half: making every booster always prompt would put a dialog
        // in front of every hint forever.
        val vm = viewModel()
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        val afterFirst = vm.state.sniffs

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        settle()

        assertEquals(null, vm.state.boosterPrompt, "a known sniff explained itself again")
        assertEquals(afterFirst - 1, vm.state.sniffs, "the second tap did not spend a sniff")
    }

    @Test
    fun aPlayerWithNoBonesLeftCanStillBeTaught() = recordingEvents { events ->
        runUnitTest {
            // The rehearsal is free, so `livesRemaining` is simply whatever the
            // player walked in holding. At zero, the strike path fell through to
            // `lose()` on the very step that instructs a wrong guess, writing a
            // level-0 result into the achievement log and a `game.level_failed`
            // for a board nobody chose to play.
            //
            // Reachable: Settings has a "Replay the tutorial" row, and a player
            // out of bones who declined the ad is exactly who goes looking at
            // Settings.
            val achievements = RecordingAchievements()
            val cache = InMemoryAppCache().apply {
                set(AppData(hasCompletedTutorial = false, bones = 0))
            }
            val vm = viewModel(levelId = FirstGuidedLevel, cache = cache, achievements = achievements)
            // The rehearsal costs nothing, so it has nothing to sell. `BoosterPrompt`
            // composes above `TutorialCoachMark`, so the zero-bones offer a real
            // board opens with would sit on top of "This is your starter dog".
            assertNull(vm.state.boosterPrompt, "the tutorial opened behind an ad prompt")
            vm.driveTo(TutorialStep.TryAWrongOne)

            vm.commit(vm.state.tutorialCells.first())

            assertEquals(TutorialStep.WrongExplained, vm.state.tutorial, "the lesson did not continue")
            assertTrue(vm.state.phase != GamePhase.Lost, "the tutorial ended the attempt")
            assertTrue(achievements.recorded.isEmpty(), "the rehearsal reached the achievement log")
            assertTrue(
                events.attributesOf("game.level_failed").isEmpty(),
                "the rehearsal emitted a level failure: ${events.all.map { it.first }}",
            )
        }
    }

    @Test
    fun aRealBoardStillLosesWhenTheBonesRunOut() = runUnitTest {
        // The other half. Gating the loss on the wrong thing would make the
        // game unloseable, which the test above cannot see.
        val vm = viewModel()

        repeat(ScoringConfig.MAX_LIVES) { vm.commit(wrongCellIn(row = it)) }

        assertEquals(GamePhase.Lost, vm.state.phase)
    }

    @Test
    fun aSpentSniffSurvivesBeingForceQuit() = runUnitTest {
        // `persistCounts` writes the holding; only `updateBoard` writes the
        // attempt, and `sniffsUsed` lives on the attempt. Spending a sniff and
        // quitting before the next move restored a board that had taken no help,
        // banking a bigger score than was earned.
        val cache = InMemoryAppCache()
        val achievements = RecordingAchievements()
        val first = viewModel(cache = cache)
        first.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        first.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        assertTrue(first.state.boostersUsed > 0, "the sniff was never spent, so the test proves nothing")

        val resumed = viewModel(cache = cache, achievements = achievements)
        solveCurrent(resumed)

        assertEquals(
            1,
            achievements.recorded.single().sniffsUsed,
            "the resumed attempt forgot the sniff it had already taken",
        )
    }

    @Test
    fun theRehearsalHoldsTheHeadlineScoreStill() = runUnitTest {
        // The lesson places dogs, and a placement scores. Letting that reach the
        // header would run the one number in the game up during the tutorial and
        // drop it back the moment level 1 opened.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 4_000, paws = 3, timeMs = 9_000)
        // Assisted, only because `AutoMark` is the step being driven to and the
        // short curriculum does not have one. Nothing here is about the setting.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtAssistedCache(), progress = progress)
        val before = vm.state.lifetimeScore

        vm.driveTo(TutorialStep.AutoMark)

        assertTrue(vm.state.score.total > 0, "the board did not actually score anything")
        assertEquals(before, vm.state.lifetimeScore, "the rehearsal moved the lifetime score")
    }

    @Test
    fun finishingTheLessonLandsOnACleanLevelOne() = runUnitTest {
        val cache = untaughtCache()
        val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)

        vm.runScript()

        assertEquals(FirstGuidedLevel, vm.state.level?.id, "the tutorial did not hand over")
        assertFalse(vm.state.isRehearsal)
        assertEquals(null, vm.state.tutorial)
        assertEquals(GamePhase.Playing, vm.state.phase)
        assertTrue(vm.state.wrongGuesses.isEmpty(), "the demo board's red square came along")
        assertEquals(1, vm.state.placed.placedCount, "level 1 opened with more than its starter dog")
        assertEquals(ScoringConfig.MAX_LIVES, vm.state.livesRemaining)
        assertTrue(cache.get().hasCompletedTutorial)
    }

    @Test
    fun aPlayerWhoAlreadyKnowsHowToPlayGetsNoCoachMarks() = runUnitTest {
        // "I know how to play" on the welcome screen writes the flag, so the
        // very first board they see has to be an ordinary one.
        val cache = InMemoryAppCache()
        cache.set(AppData(hasCompletedTutorial = true))
        val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)

        assertEquals(FirstGuidedLevel, vm.state.level?.id)
        assertFalse(vm.state.isRehearsal)
        assertEquals(null, vm.state.tutorial)
        assertTrue(vm.state.tutorialCells.isEmpty())
    }

    @Test
    fun theGuidedRunNeverStartsOnADaily() = runUnitTest {
        // A daily board's id shares a number line with the campaign, so daily
        // level 1 would otherwise open on the rehearsal board and then hand the
        // player a *campaign* level when it finished.
        val vm = viewModel(
            levelId = FirstGuidedLevel,
            isDaily = true,
            cache = untaughtCache(),
            daily = FakeDaily(levelId = FirstGuidedLevel),
        )

        assertEquals(null, vm.state.tutorial)
        assertFalse(vm.state.isRehearsal)
    }

    @Test
    fun theGuidedRunNeverOpensOverALevelSomebodyJumpedTo() = runUnitTest {
        // The rehearsal hands back to the board the route asked for, so it only
        // makes sense in front of the first one. A Pro player who jumped to 200
        // with the flag unset gets level 200.
        val vm = viewModel(levelId = PlainLevel, cache = untaughtCache())

        assertEquals(PlainLevel, vm.state.level?.id)
        assertFalse(vm.state.isRehearsal)
        assertEquals(null, vm.state.tutorial)
    }

    @Test
    fun aStepOnlyMovesOnTheGestureItAskedFor() = runUnitTest {
        // The failure this guards: a step that advances on anything turns the
        // whole script into a slideshow that the first stray tap runs through.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())

        assertEquals(TutorialStep.StarterDog, vm.state.tutorial)
        vm.note(freeCell(vm))
        assertEquals(TutorialStep.StarterDog, vm.state.tutorial, "a mark is not a read")

        vm.driveTo(TutorialStep.MarkSquare)
        vm.takeAction(GameAction.TutorialAdvance)
        settle()
        assertEquals(TutorialStep.MarkSquare, vm.state.tutorial, "a tap does not do the doing")

        vm.note(vm.state.tutorialCells.first())
        assertEquals(TutorialStep.PlaceDog, vm.state.tutorial)

        vm.takeAction(GameAction.TutorialAdvance)
        settle()
        assertEquals(TutorialStep.PlaceDog, vm.state.tutorial)
        vm.commit(vm.state.tutorialCells.first())
        assertEquals(TutorialStep.Bones, vm.state.tutorial)
    }

    @Test
    fun aGatedStepWaitsForTheMarkToFinishDrawing() = runUnitTest {
        // R3's third ask. The coach mark used to advance in the same frame as
        // the tap, so the hole in the scrim jumped to the next square while the
        // cross the lesson had just asked for was two strokes into a 170ms
        // animation — the one thing the player was told to look at was the one
        // thing they never saw.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
        vm.driveTo(TutorialStep.MarkSquare)
        val lit = vm.state.tutorialCells.first()

        vm.takeAction(GameAction.CellTapped(lit))
        clock += SettleGap
        // Everything the tap itself does has already landed...
        testDispatcher.scheduler.runCurrent()
        assertTrue(lit in vm.state.manualMarks, "the cross was not made")
        // ...and the lesson is still pointing at it while it draws.
        assertEquals(TutorialStep.MarkSquare, vm.state.tutorial)
        assertEquals(setOf(lit), vm.state.tutorialCells)

        testDispatcher.scheduler.advanceTimeBy(Tutorial.settleMillis(TutorialTrigger.Marked))
        testDispatcher.scheduler.runCurrent()
        assertEquals(TutorialStep.PlaceDog, vm.state.tutorial, "the lesson never moved on")
    }

    @Test
    fun everyGestureStepGivesItsMarkTimeToDraw() = runUnitTest {
        // The hold is per gesture, because the three animations are different
        // lengths and the board owns all three numbers.
        assertEquals(0L, Tutorial.settleMillis(TutorialTrigger.Tap), "a read has nothing to wait for")
        listOf(TutorialTrigger.Marked, TutorialTrigger.Placed, TutorialTrigger.Struck).forEach {
            assertTrue(Tutorial.settleMillis(it) > 0L, "$it advances before its animation runs")
        }
    }

    @Test
    fun theCurriculumTeachesEverythingSpecAsksFor() = runUnitTest {
        // Pins the curriculum itself. Without this, an implementation that
        // shipped one empty script passes every other test here.
        assertEquals(
            listOf(
                TutorialStep.StarterDog,
                TutorialStep.RuleRegion,
                TutorialStep.RuleLine,
                TutorialStep.RuleTouching,
                TutorialStep.MarkSquare,
                TutorialStep.PlaceDog,
                TutorialStep.Bones,
                TutorialStep.PlaceAndWatch,
                TutorialStep.AutoMark,
                TutorialStep.Sniff,
                TutorialStep.Treat,
                TutorialStep.TryAWrongOne,
                TutorialStep.WrongExplained,
                TutorialStep.Graduation,
            ),
            Tutorial.Script,
        )
        assertEquals(
            TutorialStep.entries.toSet(),
            Tutorial.Script.toSet(),
            "a step exists that the script never shows",
        )
    }

    @Test
    fun theRuleLessonsPointAtTheBoardAndNotAtAChip() = runUnitTest {
        // R3's second ask: "when you say only 1 dog per column maybe you
        // highlight a column, not just the tips at the top."
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
        val board = assertNotNull(vm.state.level).board
        val starter = assertNotNull(vm.state.starterDogCell)

        vm.driveTo(TutorialStep.RuleRegion)
        assertEquals(
            board.cellsInRegion(board.regionAt(starter)).toSet(),
            vm.state.tutorialCells,
            "the colour rule did not light the colour",
        )

        vm.driveTo(TutorialStep.RuleLine)
        val row = board.rowOf(starter)
        val col = board.colOf(starter)
        val cross = (0 until board.size)
            .flatMap { listOf(board.cellAt(row, it), board.cellAt(it, col)) }
            .toSet()
        assertEquals(cross, vm.state.tutorialCells, "the row-and-column rule did not light them")

        vm.driveTo(TutorialStep.RuleTouching)
        assertEquals(
            board.neighborsOf(starter).toSet(),
            vm.state.tutorialCells,
            "the adjacency rule did not light the ring",
        )
    }

    @Test
    fun noStepCanLeaveTheBoardUntappable() = runUnitTest {
        // The one that matters. A step the player cannot act on and cannot
        // dismiss is a dead end on the first board of the game, and nothing
        // else in the app would report it.
        //
        // Two ways out of any step, and every step has to have one: it either
        // dismisses on a tap anywhere, or it lights a square the player can
        // actually act on. A lit square that auto-mark has already swallowed is
        // not one — the game ignores taps on it.
        //
        // Extended for R3, because gating the doing steps made the second way
        // out load-bearing: it is no longer enough for a lit square to exist,
        // the gesture the step is waiting for has to *land* on it. So each one
        // is performed and the step is asserted to have actually moved. A step
        // that lights a square the asked-for gesture cannot satisfy — a
        // placement on a wrong square, a strike on the right one — would loop
        // here forever, which is precisely the dead end being ruled out.
        //
        // Both curricula, because there are two. `scriptFor` drops the two
        // auto-mark lessons for a player who has the crosses off, and since
        // that became the default it is the *shorter* script most first
        // launches walk. Running one of them would leave the common path
        // unchecked for exactly the dead end this test exists to find.
        listOf(false to untaughtCache(), true to untaughtAssistedCache()).forEach { (autoMark, cache) ->
            val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)
            assertNotNull(vm.state.tutorial, "the tutorial opened with nothing to teach")
            var seen = 0
            while (vm.state.tutorial != null && vm.state.isRehearsal) {
                val step = assertNotNull(vm.state.tutorial)
                if (Tutorial.triggerFor(step) != TutorialTrigger.Tap) {
                    val lit = vm.state.tutorialCells
                    assertTrue(lit.isNotEmpty(), "$step asks for a gesture on nothing")
                    lit.forEach { cell ->
                        // Only when the crosses are drawn. The game ignores a
                        // tap on a square the player can see is ruled out; with
                        // auto-mark off nothing is swallowed, so a lit square
                        // inside the cascade is still perfectly tappable.
                        if (autoMark) {
                            assertTrue(cell !in vm.state.autoMarks, "$step lit a crossed-off square")
                        }
                        assertTrue(cell !in vm.state.placedCells, "$step lit an occupied square")
                    }
                }
                assertEquals(GamePhase.Playing, vm.state.phase, "$step left the board out of play")
                vm.perform(step)
                assertTrue(vm.state.tutorial != step, "$step did not move on the gesture it asked for")
                seen++
                assertTrue(seen <= StepBudget, "the script never finished")
            }
            assertEquals(Tutorial.scriptFor(autoMark).size, seen, "a lesson was skipped, auto-mark $autoMark")
            // And it let go of the board on the way out, rather than leaving the
            // player on a demo puzzle they can never finish.
            assertFalse(vm.state.isRehearsal)
            assertEquals(FirstGuidedLevel, vm.state.level?.id)
        }
    }

    @Test
    fun skippingFromAnyStepLeavesAPlayableBoard() = runUnitTest {
        // A skip that only hid the card would leave the scrim's dead zone over
        // the board, which is the same dead end by another route. Since R3 it
        // also has to leave the *rehearsal*: dropping the player onto the demo
        // board would hand them a puzzle worth nothing that is not in any pack.
        //
        // Driven off the longer of the two curricula, so every index is a step
        // that exists. The short script is a prefix-and-gap of this one, and
        // `noStepCanLeaveTheBoardUntappable` walks it end to end.
        Tutorial.Script.indices.forEach { stopAt ->
            val cache = untaughtAssistedCache()
            val vm = viewModel(levelId = FirstGuidedLevel, cache = cache)
            repeat(stopAt) { vm.perform(assertNotNull(vm.state.tutorial)) }
            assertNotNull(vm.state.tutorial, "nothing was showing to skip out of")

            vm.takeAction(GameAction.SkipTutorial)
            settle()

            assertEquals(null, vm.state.tutorial, "step $stopAt kept the card")
            assertTrue(vm.state.tutorialCells.isEmpty())
            assertEquals(GamePhase.Playing, vm.state.phase)
            assertFalse(vm.state.isRehearsal, "step $stopAt left them on the demo board")
            assertEquals(FirstGuidedLevel, vm.state.level?.id, "step $stopAt skipped to nowhere")
            assertTrue(cache.get().hasCompletedTutorial, "a skip is a completion")

            // And the board still answers, which is the thing the scrim
            // was blocking.
            val cell = freeCell(vm)
            vm.note(cell)
            assertTrue(cell in vm.state.manualMarks, "the board stopped taking taps")
        }
    }

    @Test
    fun aSecondSkipDoesNotReportASecondCompletion() = recordingEvents { events ->
        runUnitTest {
            // The card outlives the exit. `TutorialCoachMark` keeps drawing
            // through the scrim's fade, so Skip takes a second tap after the
            // first one has already left the rehearsal, and that one used to
            // log its own `tutorial.completed` with `last_step = "none"`.
            // Nobody saw it: the only number it moved was the one that says
            // what fraction of players finish onboarding.
            val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
            val showing = assertNotNull(vm.state.tutorial, "nothing was showing to skip out of")

            vm.takeAction(GameAction.SkipTutorial)
            vm.takeAction(GameAction.SkipTutorial)
            settle()

            val completions = events.attributesOf("tutorial.completed")
            assertEquals(1, completions.size, "the second Skip reported its own ending")
            // And it is the first tap's account of the ending that survived,
            // not the second one's, which knows nothing about where they were.
            assertEquals(showing.name, completions.single()["last_step"])
            assertEquals(true, completions.single()["skipped"])
        }
    }

    @Test
    fun aSkipAfterTheScriptRunsOutDoesNotReportASecondCompletion() = recordingEvents { events ->
        runUnitTest {
            // The other door into the same room. Both endings go through
            // `completeTutorial`, so a Skip arriving a few frames after the
            // last "Got it" is a duplicate too, and this one would add a
            // `skipped=true` the player never did next to the `skipped=false`
            // they earned, which reads as a drop-off in the funnel.
            val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
            vm.runScript()
            assertEquals(null, vm.state.tutorial, "the script never finished")

            vm.takeAction(GameAction.SkipTutorial)
            settle()

            val completions = events.attributesOf("tutorial.completed")
            assertEquals(1, completions.size, "the late Skip reported its own ending")
            assertEquals(false, completions.single()["skipped"], "a finished run was recorded as a skip")
        }
    }

    @Test
    fun theFlagSurvivesTheScreenItWasWrittenOn() = runUnitTest {
        val cache = untaughtCache()
        viewModel(levelId = FirstGuidedLevel, cache = cache)
            .takeAction(GameAction.SkipTutorial)
        settle()

        val next = viewModel(levelId = FirstGuidedLevel, cache = cache)

        assertEquals(null, next.state.tutorial, "the skip did not outlive the ViewModel")
        assertFalse(next.state.isRehearsal)
    }

    @Test
    fun startingLevelOneOverDoesNotReplayItsLessons() = runUnitTest {
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtCache())
        vm.runScript()

        vm.takeAction(GameAction.Retry)
        settle()

        assertEquals(null, vm.state.tutorial, "a retry is not a first look at the level")
        assertFalse(vm.state.isRehearsal)
    }

    @Test
    fun theAutoMarkLessonPointsAtTheSquaresThePlacementJustCrossedOff() = runUnitTest {
        // The whole content of the step. Pointing at every marked square would
        // include the starter dog's, which the player was shown five steps ago.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtAssistedCache())
        vm.driveTo(TutorialStep.PlaceAndWatch)
        val before = vm.state.autoMarks

        vm.driveTo(TutorialStep.AutoMark)

        val lit = vm.state.tutorialCells
        assertTrue(lit.isNotEmpty())
        assertTrue(lit.all { it in vm.state.autoMarks }, "a lit square that is not crossed off")
        assertTrue(lit.none { it in before }, "these were already marked before the placement")
    }

    @Test
    fun theTutorialDoesNotTeachAutoMarkToAPlayerWhoTurnedItOff() = runUnitTest {
        // Replaying from Settings is the one way a player reaches the guided run
        // having already switched the crosses off, and it is the run that must
        // not teach a feature they do not have. The AutoMark card would have
        // shown regardless of the setting: its trigger is `Tap`, so the runner
        // does not skip it for having nothing to light — it would simply have
        // said "every square that dog rules out was crossed off for you" over a
        // board where none of them were.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtPuristCache())
        val seen = mutableListOf<TutorialStep>()

        var guard = 0
        while (vm.state.tutorial != null && guard++ < StepBudget) {
            val step = assertNotNull(vm.state.tutorial)
            seen += step
            vm.perform(step)
        }

        assertTrue(seen.isNotEmpty(), "the guided run never started, so this asserts nothing")
        assertTrue(TutorialStep.AutoMark !in seen, "taught a feature the player switched off")
        assertTrue(TutorialStep.PlaceAndWatch !in seen, "asked them to watch a board do nothing")
        // The lessons that are still true have to survive the filter, or this
        // passes by teaching nothing at all.
        assertTrue(TutorialStep.MarkSquare in seen, "the cross gesture went with them")
        assertTrue(TutorialStep.PlaceDog in seen, "the placement gesture went with them")
        assertTrue(TutorialStep.Graduation in seen, "the run did not reach the end")
        assertFalse(vm.state.isRehearsal, "the player was left on the practice board")
        assertEquals(FirstGuidedLevel, vm.state.level?.id, "they were not handed level 1")
    }

    @Test
    fun aLessonPointsAtWhatTheBoardLooksLikeRatherThanAtWhatItKnows() = runUnitTest {
        // "Cross a square off" must never light a square that already shows a
        // cross — there would be nothing to do on it. With auto-mark off no
        // square shows one, so the lesson is free to pick a square the cascade
        // rules out, and that is the *better* square to pick: it is a deduction
        // the player now has to make for themselves.
        //
        // Which makes this the assertion that the lesson is handed the drawing
        // and not the deduction. Handed the deduction it would quietly skip the
        // most useful square on the board.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtPuristCache())

        vm.driveTo(TutorialStep.MarkSquare)

        assertTrue(vm.state.autoMarks.isNotEmpty(), "the starter dog ruled nothing out")
        assertTrue(vm.state.visibleAutoMarks.isEmpty(), "something was crossed off after all")
        assertTrue(
            vm.state.tutorialCells.single() in vm.state.autoMarks,
            "the lesson avoided a square the player has not been shown is ruled out",
        )
    }

    @Test
    fun theTutorialStillTeachesAutoMarkToAPlayerWhoTurnedItOn() = runUnitTest {
        // The other half, so the filter above is a filter and not a deletion.
        // "Turned it on" and no longer "everyone else": off is the default now,
        // so the short script is the one most players get and these two lessons
        // are the exception rather than the rule.
        val vm = viewModel(levelId = FirstGuidedLevel, cache = untaughtAssistedCache())
        val seen = mutableListOf<TutorialStep>()

        var guard = 0
        while (vm.state.tutorial != null && guard++ < StepBudget) {
            val step = assertNotNull(vm.state.tutorial)
            seen += step
            vm.perform(step)
        }

        assertTrue(TutorialStep.AutoMark in seen)
        assertTrue(TutorialStep.PlaceAndWatch in seen)
    }

    private val clock = TestTimeSource()

    /**
     * A player who chose "Teach me how", which is the tutorial's entry
     * condition. A fresh install, so the crosses are off and the guided run is
     * the short curriculum.
     */
    private suspend fun untaughtCache(): InMemoryAppCache =
        InMemoryAppCache().apply { set(AppData(hasCompletedTutorial = false)) }

    /**
     * Untaught, with the crosses turned on, which is the only way to reach the
     * two auto-mark lessons: `Tutorial.scriptFor` drops them otherwise.
     */
    private suspend fun untaughtAssistedCache(): InMemoryAppCache = InMemoryAppCache()
        .apply { set(AppData(autoMarkEnabled = true, hasCompletedTutorial = false)) }

    /**
     * A player who has the crosses off, and been taught already.
     *
     * `autoMarkEnabled = false` is now the default rather than a choice, and it
     * is spelled out here anyway: the tests that take this cache are *about*
     * the crosses being off, and they should say so where they can be read
     * rather than inherit it from a field three modules away that could flip
     * back.
     *
     * `hasCompletedTutorial` is not incidental at any call site that opens a
     * real board: a default cache is a fresh install, and a fresh install on
     * level 1 gets the rehearsal board in front of it.
     */
    private suspend fun puristCache(): InMemoryAppCache = InMemoryAppCache()
        .apply { set(AppData(autoMarkEnabled = false, hasCompletedTutorial = true)) }

    /**
     * The other side of [puristCache]: a taught player who has turned the
     * crosses **on**.
     *
     * Needed by every test about what a crossed-off square does, because the
     * board does not cross anything off unasked any more.
     */
    private suspend fun assistedCache(): InMemoryAppCache = InMemoryAppCache()
        .apply { set(AppData(autoMarkEnabled = true, hasCompletedTutorial = true)) }

    /** Untaught *and* a purist, which is what "replay the tutorial" produces. */
    private suspend fun untaughtPuristCache(): InMemoryAppCache = InMemoryAppCache()
        .apply { set(AppData(autoMarkEnabled = false, hasCompletedTutorial = false)) }

    /**
     * A player who has already been taught, so level 1 opens as level 1.
     *
     * Worth spelling out at any call site that opens the first level and then
     * asserts about the board: a default `InMemoryAppCache` is a fresh install,
     * and a fresh install on level 1 now gets the rehearsal board in front of it.
     */
    private suspend fun taughtCache(): InMemoryAppCache =
        InMemoryAppCache().apply { set(AppData(hasCompletedTutorial = true)) }

    /**
     * Runs out the virtual clock, because a gated step now *waits* before it
     * advances.
     *
     * `UnconfinedTestDispatcher` runs a handler eagerly until it suspends, and
     * `Tutorial.settleMillis` is a suspension — so without this a test reads the
     * state mid-hold and sees the step it just satisfied. That is the behaviour
     * under test rather than an inconvenience: `aGatedStepWaitsForTheMarkToFinishDrawing`
     * asserts on both sides of it deliberately.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun settle() {
        testDispatcher.scheduler.advanceUntilIdle()
    }

    /** Does whatever the step is waiting for, and nothing else. */
    private fun GameViewModel.perform(step: TutorialStep) {
        when (Tutorial.triggerFor(step)) {
            TutorialTrigger.Tap -> takeAction(GameAction.TutorialAdvance)
            TutorialTrigger.Marked -> note(state.tutorialCells.first())
            TutorialTrigger.Placed, TutorialTrigger.Struck -> commit(state.tutorialCells.first())
        }
        settle()
    }

    private fun GameViewModel.runScript() {
        var guard = 0
        while (state.tutorial != null && guard++ < StepBudget) {
            perform(assertNotNull(state.tutorial))
        }
    }

    private fun GameViewModel.driveTo(step: TutorialStep) {
        var guard = 0
        while (state.tutorial != null && state.tutorial != step && guard++ < StepBudget) {
            perform(assertNotNull(state.tutorial))
        }
        assertEquals(step, state.tutorial, "never reached $step")
    }

    /**
     * [GameState] with everything about *this attempt at this board* taken out,
     * leaving what a new attempt has to be handed.
     *
     * An exclusion list rather than a list of what to compare, and that is the
     * whole shape of it. `startAttempt` builds a fresh `GameState` instead of
     * copying one, so a field it forgets to name is silently reset to a default
     * — and a projection that named the fields it checks would cover today's
     * and go stale on the next one. Written this way a new field is compared
     * the day it is added, and whoever adds it either finds it carried or comes
     * here and says, by putting it below, that a fresh attempt starts without
     * it.
     *
     * The rule for the list: a field belongs here when two attempts at the same
     * board can honestly disagree about it. Not "a field `startAttempt` writes"
     * — it writes `unlockedThrough` and `targetTimeMs` too, and those must come
     * out the same both times.
     */
    private fun GameState.withoutTheBoard(): GameState = copy(
        placed = Blank.placed,
        autoMarks = Blank.autoMarks,
        manualMarks = Blank.manualMarks,
        clearedMarks = Blank.clearedMarks,
        wrongGuesses = Blank.wrongGuesses,
        strikesThisAttempt = Blank.strikesThisAttempt,
        score = Blank.score,
        paws = Blank.paws,
        pawGap = Blank.pawGap,
        standing = Blank.standing,
        treatAwarded = Blank.treatAwarded,
        elapsedMs = Blank.elapsedMs,
        boostersUsed = Blank.boostersUsed,
        strikeNonce = Blank.strikeNonce,
        strikeCell = Blank.strikeCell,
        shakeNonce = Blank.shakeNonce,
        shakeCell = Blank.shakeCell,
        pointsNonce = Blank.pointsNonce,
        lastPoints = Blank.lastPoints,
        lastPraise = Blank.lastPraise,
        phase = Blank.phase,
        boosterPrompt = Blank.boosterPrompt,
        warning = Blank.warning,
        hintCells = Blank.hintCells,
        hintReason = Blank.hintReason,
        nudgeBoosters = Blank.nudgeBoosters,
        newBadges = Blank.newBadges,
        drawerOpen = Blank.drawerOpen,
        skip = Blank.skip,
        campaignComplete = Blank.campaignComplete,
        campaignTotals = Blank.campaignTotals,
        tutorial = Blank.tutorial,
        tutorialCells = Blank.tutorialCells,
        dailyStreak = Blank.dailyStreak,
        freezeMessage = Blank.freezeMessage,
    )

    /** A square on the open board that a tap would actually write a note on. */
    private fun freeCell(vm: GameViewModel): Int {
        val open = assertNotNull(vm.state.level)
        return (0 until open.board.cellCount).first { cell ->
            cell !in vm.state.autoMarks &&
                cell !in vm.state.placedCells &&
                cell !in vm.state.manualMarks
        }
    }

    private fun tappableWrongCellOn(vm: GameViewModel): Int {
        val open = assertNotNull(vm.state.level)
        return (0 until open.board.cellCount).first { cell ->
            open.board.colOf(cell) != open.solution[open.board.rowOf(cell)] &&
                cell !in vm.state.autoMarks &&
                cell !in vm.state.placedCells
        }
    }

    // ---- Remote config, from the board's side of it. ------------------------
    //
    // `ConfiguredScoringTest` proves the fourteen keys reach a `ScoringConfig`.
    // These prove the `ScoringConfig` reaches the score, which is the half that
    // was missing: every coefficient resolved correctly for two months while
    // `GameViewModel` let the parameter default.

    @Test
    fun aPlacementIsWorthWhatConfigSaysItIsWorth() = runUnitTest {
        val vm = viewModel(config = configOf("scoring.basePerPlacement" to 1_000))
        // Past the speed window, so the multiplier is exactly 1.0 and the
        // expected score is arithmetic rather than a re-run of the formula.
        clock += PastSpeedWindow

        vm.commit(cellFor(row = 0))

        assertEquals(1_000 * level.size, vm.state.score.total)
    }

    @Test
    fun withNoConfigAPlacementIsWorthTheShippedRate() = runUnitTest {
        val vm = viewModel()
        clock += PastSpeedWindow

        vm.commit(cellFor(row = 0))

        assertEquals(ScoringConfig.Default.basePerPlacement * level.size, vm.state.score.total)
    }

    @Test
    fun anInvalidRemoteScoringSetScoresOnTheShippedOneRatherThanCrashing() = runUnitTest {
        // `ScoringConfig` throws on this. Reaching a `place()` through the real
        // ViewModel is the point: the exception would land on the tap that put
        // a dog on the board.
        val vm = viewModel(config = configOf("scoring.basePerPlacement" to -1_000))
        clock += PastSpeedWindow

        vm.commit(cellFor(row = 0))

        assertEquals(ScoringConfig.Default.basePerPlacement * level.size, vm.state.score.total)
    }

    @Test
    fun thePawRatingMovesWithItsConfiguredThresholds() = runUnitTest {
        // Every fraction at zero puts any finish over the top line, and the
        // default set does not — so this fails against a `paws` call that kept
        // defaulting its config parameter. All four, because leaving the two new
        // rungs at their defaults would cap this at three paws and the test
        // would pass for the wrong reason.
        val generous = viewModel(
            config = configOf(
                "scoring.twoPawFraction" to 0.0,
                "scoring.threePawFraction" to 0.0,
                "scoring.fourPawFraction" to 0.0,
                "scoring.fivePawFraction" to 0.0,
            ),
        )
        // Slow, sloppy play: every placement outside the speed window.
        (0 until level.size).forEach { row ->
            clock += PastSpeedWindow
            generous.commit(cellFor(row))
        }
        assertEquals(5, generous.state.paws)

        val shipped = viewModel()
        (0 until level.size).forEach { row ->
            clock += PastSpeedWindow
            shipped.commit(cellFor(row))
        }
        assertTrue(
            shipped.state.paws < 5,
            "the fixture has to be a run the shipped thresholds would not rate top marks, " +
                "or the generous config above proves nothing",
        )
    }

    @Test
    fun aFreshInstallStartsWithTheConfiguredBoosters() = runUnitTest {
        val vm = viewModel(
            config = configOf(
                "boosters.startingSniffs" to 7,
                "boosters.startingTreats" to 2,
            ),
        )

        assertEquals(7, vm.state.sniffs)
        assertEquals(2, vm.state.treats)
    }

    @Test
    fun withNoConfigAFreshInstallStartsWithThreeOfEach() = runUnitTest {
        val vm = viewModel()

        assertEquals(ConsumableRefillTo, vm.state.sniffs)
        assertEquals(ConsumableRefillTo, vm.state.treats)
    }

    @Test
    fun theStartingGrantIsOnlyForPlayersWhoHaveNeverHadAny() = runUnitTest {
        // Someone who spent down to one must not have the opening handful
        // re-granted every time the board opens.
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 1))

        val vm = viewModel(cache = cache, config = configOf("boosters.startingSniffs" to 7))

        assertEquals(1, vm.state.sniffs)
    }

    @Test
    fun aRefillTopsUpToTheConfiguredAmount() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0))
        val vm = viewModel(cache = cache, config = configOf("boosters.refillTo" to 6))

        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Sniff))

        assertEquals(6, vm.state.sniffs)
        assertEquals(6, cache.get().sniffs)
    }

    @Test
    fun switchingBoostersOffStopsTheEconomyAndLeavesBonesAlone() = runUnitTest {
        val vm = viewModel(config = configOf("features.boosters" to false))

        assertFalse(vm.state.boostersEnabled)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        assertNull(vm.state.boosterPrompt, "a switched-off booster does not even explain itself")

        // Bones are the three-strike rule, which is a game rule and not a
        // feature — the header's explainer has to survive the switch.
        vm.takeAction(GameAction.BoosterTapped(Consumable.Bone))
        assertEquals(Consumable.Bone, vm.state.boosterPrompt)
    }

    @Test
    fun aSwitchedOffBoosterCannotBeRefilledByAnAdEither() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0))
        val vm = viewModel(cache = cache, config = configOf("features.boosters" to false))

        vm.takeAction(GameAction.BoosterRefillRequested(Consumable.Sniff))

        assertEquals(0, vm.state.sniffs)
    }

    /**
     * `ads.enabled` reaches the board, because the booster row badges the taps
     * that play an ad and a badge is a promise. Nothing on the screen shows an
     * ad on the strength of this — `RealAdGate` re-reads the key at the moment
     * of use — so the only thing it can get wrong is the label, in the direction
     * of promising an advert that never comes.
     */
    @Test
    fun switchingAdsOffTakesTheAdBadgesWithIt() = runUnitTest {
        val vm = viewModel(config = configOf("ads.enabled" to false))

        assertFalse(vm.state.adsEnabled)
        assertFalse(vm.state.tapPlaysAd(Consumable.Bone), "the bones refill still promised an ad")
    }

    /**
     * `startAttempt` builds a fresh `GameState` by hand, so a flag it forgets is
     * reset to its default — and this one defaults to *true*, which means the
     * failure is an Ad badge reappearing on the second board of a build where
     * ads are switched off. The wrong direction for a mistake to fail in.
     */
    @Test
    fun adsStayOffAcrossTheNextBoard() = runUnitTest {
        val vm = viewModel(config = configOf("ads.enabled" to false))
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(PlainLevel + 1, vm.state.level?.id, "the fixture has to actually move")
        assertFalse(vm.state.adsEnabled, "a new board put the ad badges back")
    }

    @Test
    fun withNoConfigTheAdPathIsLive() = runUnitTest {
        assertTrue(viewModel().state.adsEnabled)
    }

    @Test
    fun withNoConfigTheBoostersAreThere() = runUnitTest {
        val vm = viewModel()

        assertTrue(vm.state.boostersEnabled)

        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))

        assertEquals(Consumable.Sniff, vm.state.boosterPrompt)
    }

    @Test
    fun switchingAchievementsOffHidesTheBadgesAndKeepsTheLog() = runUnitTest {
        val badges = RecordingAchievements(unlocks = listOf(AnyAchievement))
        val vm = viewModel(
            achievements = badges,
            config = configOf("features.achievements" to false),
        )

        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }

        assertEquals(emptyList(), vm.state.newBadges)
        assertEquals(
            1,
            badges.recorded.size,
            "the fact log is written either way, or a dark launch loses history",
        )
    }

    @Test
    fun withNoConfigABadgeStillLands() = runUnitTest {
        val badges = RecordingAchievements(unlocks = listOf(AnyAchievement))
        val vm = viewModel(achievements = badges)

        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }

        assertEquals(listOf(AnyAchievement), vm.state.newBadges)
    }

    @Test
    fun clearingALevelOnTheRewardCadencePaysATreat() = runUnitTest {
        val cache = InMemoryAppCache()
        val vm = viewModel(levelId = RewardLevel, cache = cache)
        val before = vm.state.treats

        solveCurrent(vm)

        assertEquals(before + 1, vm.state.treats)
        assertTrue(vm.state.treatAwarded, "the win sheet has to be able to say so")
        assertEquals(before + 1, cache.get().treats, "a reward that is not persisted is not a reward")
    }

    @Test
    fun aLevelOffTheCadencePaysNothing() = runUnitTest {
        val vm = viewModel(levelId = PlainRewardlessLevel)
        val before = vm.state.treats

        solveCurrent(vm)

        assertEquals(before, vm.state.treats)
        assertFalse(vm.state.treatAwarded)
    }

    @Test
    fun theCadenceIsTheConfiguredOneAndNotAHardcodedFive() = runUnitTest {
        // The half that stops a hardcoded cadence passing. Level 201 pays on a
        // schedule of every third and not on the shipped one; 200 is the other
        // way round.
        val config = configOf("boosters.treatSchedule" to everyN(THREE))
        val onThree = viewModel(levelId = PlainRewardlessLevel, config = config)
        val offThree = viewModel(levelId = RewardLevel, config = config)
        val beforeOn = onThree.state.treats
        val beforeOff = offThree.state.treats

        solveCurrent(onThree)
        solveCurrent(offThree)

        assertEquals(beforeOn + 1, onThree.state.treats, "201 is a multiple of 3")
        assertEquals(beforeOff, offThree.state.treats, "200 is not")
    }

    @Test
    fun aCadenceOfZeroPaysNothingRatherThanDividingByIt() = runUnitTest {
        val vm = viewModel(levelId = RewardLevel, config = configOf("boosters.treatSchedule" to everyN(0)))
        val before = vm.state.treats

        solveCurrent(vm)

        assertEquals(before, vm.state.treats)
    }

    @Test
    fun aReplayOfAClearedLevelPaysNothing() = runUnitTest {
        // Otherwise the shortest 4x4 in the pack is an ad-free treat printer.
        val progress = InMemoryProgress()
        progress.onCompleted(RewardLevel, score = 100, paws = 3, timeMs = 1_000)
        val vm = viewModel(levelId = RewardLevel, progress = progress)
        val before = vm.state.treats

        solveCurrent(vm)

        assertEquals(before, vm.state.treats)
        assertFalse(vm.state.treatAwarded)
    }

    @Test
    fun theRewardPushesAHoldingAboveTheRefillFloor() = runUnitTest {
        // `features.md#sniffs-and-treats`: `boosters.refillTo` caps the refill,
        // never the holding.
        val cache = InMemoryAppCache()
        cache.set(AppData(treats = ConsumableRefillTo))
        val vm = viewModel(levelId = RewardLevel, cache = cache)

        solveCurrent(vm)

        assertTrue(
            vm.state.treats > vm.state.refillTo,
            "a level reward has to be able to take a holding past the ad's ceiling",
        )
    }

    @Test
    fun theDailyPaysNoLevelReward() = runUnitTest {
        // Daily ids are positions in another pack; daily 200 is not campaign 200.
        val vm = viewModel(levelId = DailyLevel, isDaily = true)
        val before = vm.state.treats

        solveCurrent(vm)

        assertEquals(before, vm.state.treats)
    }

    @Test
    fun theLevelPaneIsToldTheCadenceItShouldAdvertise() = runUnitTest {
        val vm = viewModel(config = configOf("boosters.treatSchedule" to everyN(SEVEN)))

        assertEquals(listOf(TreatBand(fromLevel = 1, everyNLevels = SEVEN)), vm.state.treatBands)
    }

    @Test
    fun proOpensAnAttemptWithAFloorOfBoosters() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0, treats = 0))
        val vm = viewModel(entitlements = ProEntitlements(), cache = cache)

        assertEquals(DefaultProBoosters, vm.state.sniffs)
        assertEquals(DefaultProBoosters, vm.state.treats)
        assertEquals(DefaultProBoosters, cache.get().sniffs)
        assertEquals(DefaultProBoosters, cache.get().treats)
    }

    // ------------------------------------------------------------------
    // The Go Pro button (SD-147)
    // ------------------------------------------------------------------

    @Test
    fun aFreePlayerPastTheGraceGetsAProButtonWithTheStorePrice() = runUnitTest {
        val vm = viewModel(store = FakeStore("$4.99"))
        settle()

        assertEquals(ProOffer(priceLabel = "$4.99"), vm.state.proOffer)
    }

    @Test
    fun aStoreThatCannotPriceProStillGetsAButtonWithNoNumberOnIt() = runUnitTest {
        val vm = viewModel(store = FakeStore(price = null))
        settle()

        assertEquals(ProOffer(priceLabel = null), vm.state.proOffer)
    }

    @Test
    fun aProPlayerGetsNoProButton() = runUnitTest {
        val vm = viewModel(entitlements = ProEntitlements())
        settle()

        assertNull(vm.state.proOffer, "Pro was offered Pro")
    }

    @Test
    fun theProButtonWaitsOutTheNewUserGrace() = runUnitTest {
        // `features.md#ads`: a day-zero player is never sold to. The button
        // hides behind the same window the ads do, so it cannot appear before
        // the first ad could.
        val vm = viewModel(adGate = GracedAdGate())
        settle()

        assertNull(vm.state.proOffer, "the button showed inside the new-user grace")
    }

    @Test
    fun theProButtonCanBeSwitchedOffFromConfig() = runUnitTest {
        val vm = viewModel(config = configOf("paywall.triggers" to listOf("offline_block")))
        settle()

        assertNull(vm.state.proOffer, "`direct_button` was dropped from paywall.triggers and the button stayed")
    }

    @Test
    fun buyingFromAButtonLandsProTheToastAndTakesTheButtonDown() = runUnitTest {
        val entitlements = RecordingBuyable(PurchaseOutcome.Success)
        val vm = viewModel(entitlements = entitlements)
        settle()
        assertNotNull(vm.state.proOffer, "the fixture has no button to tap")

        vm.takeAction(GameAction.BuyPro(ProButtonSource.Cleared))
        settle()

        assertTrue(vm.state.isPro)
        assertTrue(vm.state.proPurchased, "no toast for the purchase")
        assertNull(vm.state.proOffer, "the button outlived the purchase")
        assertFalse(vm.state.proPurchasing)
        assertNull(vm.state.proMessage)
        assertEquals(listOf<String?>("cleared_button"), entitlements.triggers, "the purchase event does not say which button sold")
    }

    @Test
    fun aPurchaseThatDoesNotGoThroughSaysSoAndKeepsTheButton() = runUnitTest {
        val vm = viewModel(entitlements = RecordingBuyable(PurchaseOutcome.Failed("store")))
        settle()

        vm.takeAction(GameAction.BuyPro(ProButtonSource.LostSheet))
        settle()

        assertEquals(ProPurchaseMessage.Failed, vm.state.proMessage)
        assertFalse(vm.state.isPro)
        assertFalse(vm.state.proPurchased, "a failed purchase drew the Pro toast")
        assertNotNull(vm.state.proOffer, "a failed purchase took the button away")
        assertFalse(vm.state.proPurchasing, "the button stayed held after the store answered")
    }

    @Test
    fun aCancelledPurchaseSaysNothing() = runUnitTest {
        val vm = viewModel(entitlements = RecordingBuyable(PurchaseOutcome.Cancelled))
        settle()

        vm.takeAction(GameAction.BuyPro(ProButtonSource.LevelPane))
        settle()

        assertNull(vm.state.proMessage, "the player pressed back and was told about it")
        assertNotNull(vm.state.proOffer)
    }

    @Test
    fun theProButtonSurvivesARetry() = runUnitTest {
        // `startAttempt` builds a fresh GameState and has dropped a carried
        // field three times before this one.
        val vm = viewModel()
        settle()
        val before = vm.state.proOffer
        assertNotNull(before)

        vm.takeAction(GameAction.Retry)
        settle()

        assertEquals(before, vm.state.proOffer, "starting the board over took the Go Pro button off the pane")
    }

    @Test
    fun aPurchaseMadeWhileTheBoardIsOpenReachesTheBoard() = runUnitTest {
        // Settings is one tap from the board and offers the paywall, so the
        // player buys and comes straight back. `isPro` was snapshotted at load,
        // so the drawer stayed locked and the booster row kept its Ad badges
        // while `refill`, `refillBones` and `goToLevel` were already granting
        // without one: the screen was promising an ad the code would not show.
        val entitlements = BuyableEntitlements()
        val vm = viewModel(entitlements = entitlements, cache = emptyHandedCache())
        assertFalse(vm.state.isPro, "the fixture opened already Pro")
        assertTrue(vm.state.tapPlaysAd(Consumable.Sniff), "the fixture has no Ad badge to lose")

        entitlements.purchasePro()
        settle()

        assertTrue(vm.state.isPro, "the purchase did not reach the board")
        assertFalse(vm.state.tapPlaysAd(Consumable.Sniff), "the Ad badge outlived the purchase")
    }

    @Test
    fun theProFloorIsTheConfiguredOne() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0, treats = 0))
        val vm = viewModel(
            entitlements = ProEntitlements(),
            cache = cache,
            config = configOf(
                "boosters.proSniffsPerAttempt" to 1,
                "boosters.proTreatsPerAttempt" to 2,
            ),
        )

        assertEquals(1, vm.state.sniffs)
        assertEquals(2, vm.state.treats)
    }

    @Test
    fun theProFloorNeverTakesAStashAway() = runUnitTest {
        // The failure the "replace the holding" reading would ship: a paying
        // player opens their next board with three and six treats are gone.
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 9, treats = 9))
        val vm = viewModel(entitlements = ProEntitlements(), cache = cache)
        assertEquals(9, vm.state.treats)

        vm.takeAction(GameAction.Retry)

        assertEquals(9, vm.state.sniffs, "a restart is not a reset")
        assertEquals(9, vm.state.treats)
    }

    @Test
    fun aFreePlayerGetsNoPerAttemptTopUp() = runUnitTest {
        val cache = InMemoryAppCache()
        cache.set(AppData(sniffs = 0, treats = 0))
        val vm = viewModel(cache = cache)

        assertEquals(0, vm.state.sniffs)
        assertEquals(0, vm.state.treats)
    }

    @Test
    fun theSkipIsWithheldUntilEnoughAttemptsHaveFailed() = runUnitTest {
        val vm = viewModel()

        loseCurrent(vm)
        assertNull(vm.state.skip, "one loss is not stuck, it is one loss")

        vm.takeAction(GameAction.Retry)
        loseCurrent(vm)

        assertNotNull(vm.state.skip)
        assertEquals(DefaultSkipsPerDay, vm.state.skip?.remainingToday)
    }

    @Test
    fun theAttemptThresholdIsTheConfiguredOne() = runUnitTest {
        // Against the default of 2 this first loss offers nothing, so the
        // config value is what the assertion is actually about.
        val vm = viewModel(config = configOf("progression.skipAfterFailedAttempts" to 1))

        loseCurrent(vm)

        assertNotNull(vm.state.skip)
    }

    @Test
    fun theSkipIsNeverOfferedOnTheDaily() = runUnitTest {
        val vm = viewModel(
            levelId = DailyLevel,
            isDaily = true,
            config = configOf("progression.skipAfterFailedAttempts" to 1),
        )

        loseCurrent(vm)

        assertNull(vm.state.skip, "there is no next daily to skip to")
    }

    @Test
    fun theLastLevelOffersNoSkipBecauseThereIsNowhereToSkipTo() = runUnitTest {
        // The four skip tests above all run on an early level, so the guard in
        // `skipOffer` was load-bearing and untested. Take it out and the path
        // is: Skip on the lose sheet, `skipLevel`, `nextLevel`, `endsTheCampaign`
        // — `campaignComplete = true` and `phase = Won`, so the campaign ending
        // and its "999 of 1000" pill are drawn over a board the player has just
        // lost.
        val threshold = configOf("progression.skipAfterFailedAttempts" to 1)
        val onTheLast = viewModel(levelId = LevelPacks.lastCampaignLevelId, config = threshold)

        loseCurrent(onTheLast)

        assertEquals(GamePhase.Lost, onTheLast.state.phase, "the fixture has to actually lose")
        assertNull(onTheLast.state.skip, "the last level has no next level to be skipped to")

        // The control, and what keeps the assertion above from passing for the
        // wrong reason: the same loss one level earlier does earn the offer, so
        // the level id is the only thing withholding it.
        val oneEarlier = viewModel(levelId = LevelPacks.lastCampaignLevelId - 1, config = threshold)
        loseCurrent(oneEarlier)
        assertNotNull(oneEarlier.state.skip, "the fixture never earned an offer at all")
    }

    @Test
    fun takingTheSkipRecordsItAndOpensTheNextLevel() = runUnitTest {
        val skips = FakeSkips()
        val progress = InMemoryProgress()
        val vm = viewModel(
            skips = skips,
            progress = progress,
            config = configOf("progression.skipAfterFailedAttempts" to 1),
        )
        loseCurrent(vm)

        vm.takeAction(GameAction.SkipLevel)

        assertEquals(listOf(PlainLevel), skips.skipped)
        assertEquals(PlainLevel + 1, vm.state.level?.id)
        assertEquals(GamePhase.Playing, vm.state.phase)
        assertNull(vm.state.skip, "a fresh attempt has not earned an offer")
    }

    @Test
    fun aSpentAllowanceStillShowsTheOfferAndSaysItIsSpent() = runUnitTest {
        val vm = viewModel(
            skips = FakeSkips(remaining = 0),
            config = configOf("progression.skipAfterFailedAttempts" to 1),
        )

        loseCurrent(vm)

        val skip = assertNotNull(vm.state.skip)
        assertFalse(skip.available, "a player who has failed twice should be told the cap exists")
    }

    @Test
    fun closingTheSkipAdEarlyLeavesTheBoardWhereItWas() = runUnitTest {
        val vm = viewModel(
            skips = FakeSkips(declines = true),
            config = configOf("progression.skipAfterFailedAttempts" to 1),
        )
        loseCurrent(vm)

        vm.takeAction(GameAction.SkipLevel)

        assertEquals(PlainLevel, vm.state.level?.id)
        assertEquals(GamePhase.Lost, vm.state.phase)
    }

    @Test
    fun proSeesTheSkipAsFreeSoItIsNotBadgedWithAnAd() = runUnitTest {
        val vm = viewModel(
            entitlements = ProEntitlements(),
            config = configOf("progression.skipAfterFailedAttempts" to 1),
        )

        loseCurrent(vm)

        assertTrue(vm.state.skip?.free == true)
    }

    @Test
    fun theHeaderCarriesEveryBoardEverPaidFor() = runUnitTest {
        // The bug this whole item is about: the header showed the *attempt's*
        // score, so every campaign level opened at zero and the player
        // concluded scoring was broken.
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 5_000, paws = 2, timeMs = 9_000)
        val daily = FakeDaily(history = listOf(day(dayOfMonth = 1, score = 4_000)))

        val vm = viewModel(progress = progress, daily = daily)

        assertEquals(0, vm.state.score.total, "a fresh attempt has earned nothing yet")
        assertEquals(
            9_000,
            vm.state.lifetimeScore,
            "one score: a cleared level and a daily board both pay into it",
        )
    }

    @Test
    fun theHeaderClimbsWithEveryDogPlaced() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 5_000, paws = 2, timeMs = 9_000)
        val vm = viewModel(progress = progress)

        vm.commit(cellFor(row = 0))

        assertTrue(vm.state.attemptScore > 0, "the fixture has to actually score")
        assertEquals(5_000 + vm.state.attemptScore, vm.state.lifetimeScore)
    }

    @Test
    fun replayingAClearedLevelCannotBankItTwice() = runUnitTest {
        // The failure worth guarding: adding the attempt to the banked total
        // would make replaying one easy level the fastest way to earn in the
        // game. The number may only move by however much this run beats the
        // old best on the same board.
        val vm = viewModel()
        solve(vm)
        val afterFirstClear = vm.state.lifetimeScore
        assertTrue(afterFirstClear > 0, "the first clear has to bank something")

        vm.takeAction(GameAction.Retry)
        assertEquals(
            afterFirstClear,
            vm.state.lifetimeScore,
            "a fresh attempt starts from what is already banked, not from it plus itself",
        )

        solve(vm)

        assertEquals(maxOf(afterFirstClear, vm.state.attemptScore), vm.state.lifetimeScore)
        assertTrue(
            vm.state.lifetimeScore < afterFirstClear + vm.state.attemptScore,
            "the same board was counted twice: ${vm.state.lifetimeScore}",
        )
    }

    @Test
    fun beatingAnOldScoreMovesTheTotalByTheDifferenceAndNoMore() = runUnitTest {
        // The other half of the same rule, and the one a "just ignore replays"
        // implementation would fail: a better run does have to move the number.
        val progress = InMemoryProgress()
        progress.onCompleted(PlainLevel, score = 1, paws = 1, timeMs = 9_000)
        val vm = viewModel(progress = progress)
        assertEquals(1, vm.state.lifetimeScore)

        solve(vm)

        assertEquals(vm.state.attemptScore, vm.state.lifetimeScore)
        assertEquals(vm.state.attemptScore, progress.record(PlainLevel).bestScore)
    }

    @Test
    fun aLostAttemptBanksNothing() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 5_000, paws = 2, timeMs = 9_000)
        val vm = viewModel(progress = progress)
        vm.commit(cellFor(row = 0))
        assertTrue(vm.state.lifetimeScore > 5_000, "the attempt was climbing")

        repeat(ScoringConfig.MAX_LIVES) { vm.commit(tappableWrongCell(vm)) }

        assertEquals(GamePhase.Lost, vm.state.phase)
        assertEquals(
            5_000,
            vm.state.lifetimeScore,
            "an attempt that banked nothing may not leave points on the header",
        )
    }

    @Test
    fun aDailyClearPaysIntoTheSameTotalAsTheCampaign() = runUnitTest {
        val progress = InMemoryProgress()
        progress.onCompleted(StarterDogLevel, score = 5_000, paws = 2, timeMs = 9_000)
        val daily = FakeDaily(levelId = DailyLevel)
        val vm = viewModel(isDaily = true, daily = daily, progress = progress)

        solveCurrent(vm)

        val written = daily.writes.single()
        assertEquals(vm.state.attemptScore, written.score)
        assertEquals(5_000 + written.score, vm.state.lifetimeScore)
    }

    @Test
    fun aSniffCostsPointsButNeverPaws() = runUnitTest {
        // "How many hints they used" is half the user's ask. The control run is
        // the load-bearing part: asserting only that a sniffed run scores
        // *something* would pass with the cost switched off entirely.
        val control = viewModel()
        solve(control)
        val unaided = control.state.attemptScore

        val progress = InMemoryProgress()
        val vm = viewModel(progress = progress)
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        assertEquals(1, vm.state.boostersUsed, "the fixture has to actually spend a sniff")
        solve(vm)

        assertEquals(unaided, vm.state.score.total, "the same run earned the same points")
        assertTrue(
            vm.state.attemptScore < unaided,
            "a hint has to cost something: banked ${vm.state.attemptScore} against $unaided",
        )
        assertEquals(
            vm.state.attemptScore,
            progress.record(PlainLevel).bestScore,
            "the cost has to reach the record, not just the sheet",
        )
        assertEquals(control.state.paws, vm.state.paws, "help must not put a paw out of reach")
    }

    @Test
    fun twoBoostersCostMoreThanOne() = runUnitTest {
        // A per-attempt flag rather than a count would pass every test above.
        val one = viewModel()
        one.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        one.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        solve(one)

        val two = viewModel()
        two.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        repeat(2) { two.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff)) }
        assertEquals(2, two.state.boostersUsed)
        solve(two)

        assertEquals(one.state.score.total, two.state.score.total, "both runs earned the same")
        assertTrue(two.state.attemptScore < one.state.attemptScore)
    }

    @Test
    fun theBoosterCostIsAConfigValueTheGameActuallyReads() = runUnitTest {
        // The off switch, driven end to end from a config map rather than from
        // `ConfiguredScoring` in isolation — the failure `ConfigValuesAreReadTest`
        // exists for is a key that resolves correctly and reaches no decision.
        val control = viewModel()
        solve(control)

        val free = viewModel(config = configOf("scoring.boosterPenaltyRate" to 0.0))
        free.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        free.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        solve(free)

        assertEquals(1, free.state.boostersUsed)
        assertEquals(
            control.state.attemptScore,
            free.state.attemptScore,
            "at a rate of zero a hint is free again",
        )
    }

    // ---- S8: the trophy, and the badge that waits on it. --------------------

    @Test
    fun theTrophyCountsOnlyTheBadgesEarnedSinceTheGridWasLastOpened() = runUnitTest {
        val badges = RecordingAchievements(
            unlocked = mapOf(
                AchievementId.FirstSteps to Unlock(SeenUnlockAt),
                AchievementId.GoodDog to Unlock(FreshUnlockAt),
            ),
        )
        val cache = InMemoryAppCache().apply { set(AppData(achievementsSeenAt = SeenUnlockAt)) }

        val vm = viewModel(cache = cache, achievements = badges)

        assertEquals(1, vm.state.newBadgeCount, "the one earned since the last look, not both")
    }

    @Test
    fun theTrophyCountsABadgeBackFilledOntoAPlayFromBeforeTheLastLook() = runUnitTest {
        // A badge the catalog gained today, granted off a play that predates the
        // last time the grid was opened. Counted by when it was handed over, not
        // by when the play happened, or the trophy never lights for it.
        val badges = RecordingAchievements(
            unlocked = mapOf(
                AchievementId.GoodDog to Unlock(unlockedAt = OldPlayAt, announcedAt = FreshUnlockAt),
            ),
        )
        val cache = InMemoryAppCache().apply { set(AppData(achievementsSeenAt = SeenUnlockAt)) }

        val vm = viewModel(cache = cache, achievements = badges)

        assertEquals(1, vm.state.newBadgeCount)
    }

    @Test
    fun aBadgeEarnedOnTheBoardLandsOnTheTrophy() = runUnitTest {
        // The whole point of the count: the toast is a moment that can be
        // missed, and this is the part that waits until it is looked at.
        val badges = RecordingAchievements(unlocks = listOf(AnyAchievement))
        val vm = viewModel(achievements = badges)
        assertEquals(0, vm.state.newBadgeCount)

        solve(vm)

        assertEquals(1, vm.state.newBadgeCount)
    }

    @Test
    fun openingTheGridClearsTheTrophysBadge() = runUnitTest {
        val badges = RecordingAchievements(unlocked = mapOf(AchievementId.FirstSteps to Unlock(FreshUnlockAt)))
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache, achievements = badges)
        assertEquals(1, vm.state.newBadgeCount, "unseen until it has been seen")

        // The write `AchievementsViewModel` makes when the grid opens. The board
        // is still up behind it, so it has to notice without being reloaded.
        cache.set(cache.get().copy(achievementsSeenAt = FreshUnlockAt))
        settle()

        assertEquals(0, vm.state.newBadgeCount)
    }

    @Test
    fun theBadgeSurvivesMovingToTheNextLevel() = runUnitTest {
        // `startAttempt` builds a fresh GameState by hand, so anything it forgets
        // to carry is silently dropped between two boards.
        val badges = RecordingAchievements(unlocked = mapOf(AchievementId.FirstSteps to Unlock(FreshUnlockAt)))
        val vm = viewModel(achievements = badges)
        assertEquals(1, vm.state.newBadgeCount)
        solveCurrent(vm)

        vm.takeAction(GameAction.NextLevel)
        settle()

        assertEquals(PlainLevel + 1, vm.state.level?.id, "the fixture has to actually move")
        assertEquals(1, vm.state.newBadgeCount, "a new board is not a look at the grid")
    }

    @Test
    fun theTrophyIsAbsentWhenSettingsHasBadgesTurnedOff() = runUnitTest {
        val cache = InMemoryAppCache().apply { set(AppData(achievementsVisible = false)) }

        val vm = viewModel(cache = cache)

        assertFalse(vm.state.achievementsOffered, "a button into a screen that says badges are off")
    }

    @Test
    fun turningBadgesOffBehindTheGearTakesTheTrophyWithIt() = runUnitTest {
        // The gear is one tap away and comes straight back here, so this cannot
        // be a value read once when the board opened.
        val cache = InMemoryAppCache()
        val vm = viewModel(cache = cache)
        assertTrue(vm.state.achievementsOffered)

        cache.set(cache.get().copy(achievementsVisible = false))
        settle()

        assertFalse(vm.state.achievementsOffered)
    }

    @Test
    fun theTrophyIsAbsentWhenTheFeatureFlagIsOff() = runUnitTest {
        assertTrue(viewModel().state.achievementsOffered, "on by default, or this proves nothing")

        val dark = viewModel(config = configOf("features.achievements" to false))

        assertFalse(dark.state.achievementsOffered)
    }

    @Test
    fun theTrophyOpensTheGrid() = runUnitTest {
        val vm = viewModel()
        val events = eventsOf(vm)

        vm.takeAction(GameAction.OpenAchievements)
        settle()

        assertTrue(GameEvent.OpenAchievements in events)
    }

    // ---- S16: the verdict on the run. ---------------------------------------

    @Test
    fun aClearIsJudgedAndAnAttemptInProgressIsNot() = runUnitTest {
        val vm = viewModel()
        assertNull(vm.state.standing, "a run that has not ended has no verdict")

        solve(vm)

        assertEquals(
            Scoring.standingFor(vm.state.score.total, level.size, level.difficulty, completed = true),
            vm.state.standing,
        )
    }

    @Test
    fun aBoardThatCostABoneIsNotCalledFlawless() = runUnitTest {
        // `standingFor` takes lives with a default of "all of them", so a call
        // site that forgets to pass them rates every good run as Flawless and
        // nothing here would notice. That is exactly what happened when the
        // parameter was added underneath this call.
        //
        // Bones *unspent this attempt*, not bones held, so an ad refill cannot
        // buy the top verdict on a board already played badly.
        val vm = viewModel()
        vm.commit(cellFor(row = 0))
        val wrong = vm.state.autoMarks.first { it !in vm.state.placedCells }
        vm.commit(wrong)
        vm.commit(wrong)
        assertTrue(vm.state.livesRemaining < ScoringConfig.MAX_LIVES, "the fixture never spent a bone")

        solve(vm)

        assertEquals(GamePhase.Won, vm.state.phase)
        assertNotEquals(
            Standing.Flawless,
            vm.state.standing,
            "a board that cost a bone was called flawless",
        )
    }

    @Test
    fun aLostBoardIsNotJudged() = runUnitTest {
        val vm = viewModel()

        loseCurrent(vm)

        assertEquals(GamePhase.Lost, vm.state.phase)
        assertNull(vm.state.standing, "the lose sheet is the last place anybody needs a grade")
    }

    @Test
    fun theVerdictRatesTheSameRunThePawsDo() = runUnitTest {
        // A punitive booster rate, so the score the run *earned* and the score it
        // *banks* land in different bands. Judged on the banked one, a sheet can
        // show three paws over "Got there".
        val vm = viewModel(config = configOf("scoring.boosterPenaltyRate" to 0.9))
        vm.takeAction(GameAction.BoosterTapped(Consumable.Sniff))
        vm.takeAction(GameAction.BoosterConfirmed(Consumable.Sniff))
        settle()
        solve(vm)

        val fromEarned = Scoring.standingFor(
            vm.state.score.total,
            level.size,
            level.difficulty,
            completed = true,
        )
        val fromBanked = Scoring.standingFor(
            vm.state.attemptScore,
            level.size,
            level.difficulty,
            completed = true,
        )
        assertNotEquals(fromEarned, fromBanked, "the fixture has to charge enough for the two to differ")
        assertEquals(fromEarned, vm.state.standing)
    }

    // ---- Leaderboards: submitted on a clear, and never waited on. ------------

    @Test
    fun everyClearPostsTheLifetimeTotalAndTheLongestStreak() = runUnitTest {
        val posts = RecordingLeaderboards()

        val vm = viewModel(leaderboards = posts, streak = SilentStreak(longest = LongestRun))
        solve(vm)

        assertTrue(vm.state.lifetimeScore > 0, "posting a zero would prove nothing")
        assertEquals(
            listOf(
                Leaderboard.LifetimeScore to vm.state.lifetimeScore.toLong(),
                Leaderboard.LongestStreak to LongestRun.toLong(),
            ),
            posts.submitted,
        )
    }

    @Test
    fun nothingIsPostedForARunThatDidNotFinish() = runUnitTest {
        val posts = RecordingLeaderboards()

        val vm = viewModel(leaderboards = posts)
        vm.commit(cellFor(row = 0))
        loseCurrent(vm)

        assertTrue(posts.submitted.isEmpty(), "a board is posted when it is cleared, not when it is opened")
    }

    @Test
    fun aClearThatFailsToReadTheStreakStillPostsTheScore() = runUnitTest {
        // Fail-open in both directions: a repository that throws must not cost
        // the player the total they just earned.
        val posts = RecordingLeaderboards()

        val vm = viewModel(leaderboards = posts, streak = BrokenStreak())
        solve(vm)

        assertEquals(listOf(Leaderboard.LifetimeScore), posts.submitted.map { it.first })
    }

    @Test
    fun theWeeklyBoardIsPostedAsAQuestionRatherThanTheLifetimeTotal() = runUnitTest {
        // The mistake this is here to fail on is a one-word one: passing the
        // number already on screen to the weekly board. It would submit fine,
        // rank everyone by lifetime score, and look right on the device.
        val posts = RecordingLeaderboards()
        val ledger = FixedScoreLedger(since = WeekSoFar)

        val vm = viewModel(leaderboards = posts, scoreLedger = ledger)
        solve(vm)

        val (board, points) = posts.windowed.single()
        assertEquals(Leaderboard.WeeklyScore, board)
        assertNotEquals(
            vm.state.lifetimeScore.toLong(),
            WeekSoFar.toLong(),
            "the fixture has to make the two numbers differ or this proves nothing",
        )
        assertEquals(WeekSoFar.toLong(), points.bankedSince(WindowStart))
        assertEquals(listOf(WindowStart), ledger.asked, "priced against the window it was handed")
    }

    @Test
    fun aLedgerThatCannotBeReadCostsTheWeeklyEntryAndNothingElse() = runUnitTest {
        val posts = RecordingLeaderboards()

        val vm = viewModel(
            leaderboards = posts,
            scoreLedger = FixedScoreLedger(broken = true),
            streak = SilentStreak(longest = LongestRun),
        )
        solve(vm)

        assertEquals(0L, posts.windowed.single().second.bankedSince(WindowStart))
        assertEquals(
            listOf(
                Leaderboard.LifetimeScore to vm.state.lifetimeScore.toLong(),
                Leaderboard.LongestStreak to LongestRun.toLong(),
            ),
            posts.submitted,
            "the other two boards do not care that the ledger is broken",
        )
    }

    private fun day(dayOfMonth: Int, score: Int): DailyResult = DailyResult(
        date = LocalDate(2026, 9, dayOfMonth),
        levelIndex = dayOfMonth,
        outcome = DailyOutcome.Completed,
        score = score,
        paws = 3,
        timeMs = 90_000,
    )

    /**
     * `progression.starterDogLevelsPerBand`, changed under a running ViewModel.
     *
     * The tree is rebuilt on every read, which is what a config refresh looks
     * like from the client's side: what the values resolve against is replaced,
     * and nothing tells the screens about it.
     */
    private class SwitchableStarterDog(var levelsPerBand: Int) : AppConfigMap() {
        override val map: Map<String, *>
            get() = mapOf("progression" to mapOf("starterDogLevelsPerBand" to levelsPerBand))
    }

    private fun viewModel(
        levelId: Int = PlainLevel,
        isDaily: Boolean = false,
        adGate: AdGate = FixedAdGate(RewardOutcome.Rewarded),
        entitlements: Entitlements = FreeEntitlementsFake(),
        cache: AppCache = InMemoryAppCache(),
        progress: ProgressRepository = InMemoryProgress(),
        unlockRequestedLevel: Boolean = true,
        scoreLedger: ScoreLedger = FixedScoreLedger(),
        skips: SkipRepository = FakeSkips(),
        daily: DailyRepository = FakeDaily(),
        achievements: AchievementsRepository = RecordingAchievements(),
        streak: StreakRepository = SilentStreak(),
        config: AppConfigMap = configOf(),
        lifecycle: HandDrivenAppEvents = HandDrivenAppEvents(),
        // The binding the app itself uses everywhere except iOS with Game
        // Center, so the default harness runs the same code an Android player
        // does: every submit goes nowhere and nothing notices.
        leaderboards: Leaderboards = NoLeaderboards(),
        store: StoreBilling = FakeStore(),
    ): GameViewModel {
        // Most tests start deep in the campaign to exercise larger boards.
        // Grant access without adding an attempt or a completion to their history.
        if (!isDaily && unlockRequestedLevel && progress is InMemoryProgress) {
            progress.grantAccess(levelId)
        }
        return GameViewModel(
            levelId,
            isDaily,
            adGate,
            entitlements,
            clock,
            cache,
            progress,
            scoreLedger,
            skips,
            daily,
            achievements,
            // Fixed rather than the system clock: `localHour` is an input to the
            // time-of-day badges, so a test that read the real clock would pass or
            // fail depending on when it ran.
            streak = streak,
            wallClock = FixedClock,
            deviceTimeZone = { TimeZone.UTC },
            scoringConfig = scoringFrom(config),
            startingSniffs = BoostersStartingSniffs(config),
            startingTreats = BoostersStartingTreats(config),
            refillTo = BoostersRefillTo(config),
            treatSchedule = BoostersTreatSchedule(config),
            proSniffsPerAttempt = BoostersProSniffsPerAttempt(config),
            proTreatsPerAttempt = BoostersProTreatsPerAttempt(config),
            skipAfterFailedAttempts = ProgressionSkipAfterFailedAttempts(config),
            starterDogLevelsPerBand = ProgressionStarterDogLevelsPerBand(config),
            starterDogOpeningLevels = ProgressionStarterDogOpeningLevels(config),
            achievementsEnabled = FeatureAchievements(config),
            boostersEnabled = FeatureBoosters(config),
            adsEnabled = AdsEnabled(config),
            store = store,
            paywallTriggers = PaywallTriggers(config),
            leaderboards = leaderboards,
            appEvents = AppEvents(lifecycle),
        )
    }

    /**
     * The app going away and coming back, on demand.
     *
     * Replay-free, like the real `liveEventStream` the ViewModel subscribes to,
     * so a board that opens after a foreground does not inherit it.
     */
    private class HandDrivenAppEvents : AppEventBus {
        private val events = MutableSharedFlow<AppEvent>(extraBufferCapacity = EventBuffer)

        override fun dispatch(event: AppEvent) {
            events.tryEmit(event)
        }

        override fun eventStream(): Flow<AppEvent> = events

        override fun liveEventStream(): Flow<AppEvent> = events

        fun background() = dispatch(AppEvent.OnBackground)

        fun foreground() = dispatch(AppEvent.OnForeground(isColdBoot = false))

        private companion object {
            const val EventBuffer = 8
        }
    }

    /**
     * Every [GameEvent] the ViewModel emits from here on, in order.
     *
     * Collected into `backgroundScope` rather than asserted one at a time: the
     * event channel is unbounded, so anything sent before the collector starts
     * still arrives, and a list reads better than a receive per assertion.
     */
    private fun TestScope.eventsOf(vm: GameViewModel): List<GameEvent> {
        val seen = mutableListOf<GameEvent>()
        vm.eventFlow.onEach { seen += it }.launchIn(backgroundScope)
        return seen
    }

    private fun scoringFrom(config: AppConfigMap) = ConfiguredScoring(
        ScoringBasePerPlacement(config),
        ScoringCompletionPerCell(config),
        ScoringComboStep(config),
        ScoringComboMax(config),
        ScoringSpeedWindowMs(config),
        ScoringSpeedMaxMultiplier(config),
        ScoringLivesBonusRate(config),
        ScoringDifficultyBonusRate(config),
        ScoringBoosterPenaltyRate(config),
        ScoringTwoPawFraction(config),
        ScoringThreePawFraction(config),
        ScoringFourPawFraction(config),
        ScoringFivePawFraction(config),
        ScoringNicePraiseAt(config),
        ScoringGreatPraiseAt(config),
        ScoringExcellentPraiseAt(config),
        ScoringPerfectPraiseAt(config),
    )

    /**
     * Commits a guess: two taps inside the double-tap window. A single tap only
     * ever writes the player's own cross.
     */
    private fun GameViewModel.commit(cell: Int) {
        takeAction(GameAction.CellTapped(cell))
        takeAction(GameAction.CellTapped(cell))
        clock += SettleGap
        settle()
    }

    /** A tap far enough after the last one that it cannot read as a commit. */
    private fun GameViewModel.note(cell: Int) {
        takeAction(GameAction.CellTapped(cell))
        clock += SettleGap
        settle()
    }

    /**
     * One stroke across [cells], in the order a thumb would reach them. The
     * first is the square the finger went down on.
     *
     * The clock deliberately does not move. A drag has no window to be inside or
     * outside of, and `aTapRightAfterADragIsAFirstTapAndNotACommit` needs the tap
     * that follows to land while the double-tap window is still open.
     */
    private fun GameViewModel.drag(cells: List<Int>) {
        takeAction(GameAction.DragStarted(cells.first()))
        cells.drop(1).forEach { takeAction(GameAction.DragCrossed(it)) }
        takeAction(GameAction.DragEnded)
        settle()
    }

    /** [count] squares on the open board that a stroke could write on. */
    private fun emptyCells(vm: GameViewModel, count: Int): List<Int> {
        val open = assertNotNull(vm.state.level)
        val free = (0 until open.board.cellCount).filter { cell ->
            cell !in vm.state.visibleAutoMarks &&
                cell !in vm.state.placedCells &&
                cell !in vm.state.manualMarks &&
                cell !in vm.state.wrongGuesses
        }
        assertTrue(free.size >= count, "the board has no room for a stroke of $count")
        return free.take(count)
    }

    private fun solve(vm: GameViewModel) {
        (0 until level.size).forEach { row -> vm.commit(cellFor(row)) }
    }

    /** Solves whatever board the ViewModel actually opened, pack and all. */
    private fun solveCurrent(vm: GameViewModel) {
        val open = assertNotNull(vm.state.level, "nothing to solve — the board never opened")
        (0 until open.size).forEach { row ->
            vm.commit(open.board.cellAt(row, open.solution[row]))
        }
    }

    /**
     * The same solve with [pauses] on the clock, one before each dog the player
     * actually places.
     *
     * The starter dog's row is skipped rather than committed and ignored, so a
     * pause is spent on a placement that scores and the list lines up with the
     * gaps a session log would show. `commit` advances the clock by `SettleGap`
     * of its own, which lands inside the next pause and makes the run a shade
     * slower than the list says — the safe direction for a test about a run
     * scoring too high.
     */
    private fun solveCurrent(vm: GameViewModel, pauses: List<Duration>) {
        val open = assertNotNull(vm.state.level, "nothing to solve — the board never opened")
        val cells = (0 until open.size)
            .map { row -> open.board.cellAt(row, open.solution[row]) }
            .filter { it != vm.state.starterDogCell }
        assertEquals(cells.size, pauses.size, "one pause per dog the player places")

        cells.forEachIndexed { index, cell ->
            clock += pauses[index]
            vm.commit(cell)
        }
    }

    /** Spends every bone on the open board. */
    private fun loseCurrent(vm: GameViewModel) {
        val open = assertNotNull(vm.state.level)
        repeat(ScoringConfig.MAX_LIVES) { strike ->
            val row = strike % open.size
            val col = (0 until open.size).first { it != open.solution[row] }
            vm.commit(open.board.cellAt(row, col))
        }
    }

    private fun completedToday(): DailyResult = DailyResult(
        date = DailyDate,
        levelIndex = DailyLevel - 1,
        outcome = DailyOutcome.Completed,
        score = 4_200,
        paws = 3,
        timeMs = 90_000,
    )

    private fun cellFor(row: Int): Int = level.board.cellAt(row, level.solution[row])

    private fun wrongCellIn(row: Int): Int {
        val col = (0 until level.size).first { it != level.solution[row] }
        return level.board.cellAt(row, col)
    }

    /**
     * A wrong square in [row] that is next door to [cell], which is the geometry
     * the rule-chip report needed: strike here, place there, and a stale
     * `strikeCell` gets re-diagnosed against the new dog as an adjacency break.
     *
     * The three columns around [cell] cannot all be [row]'s answer, so one of
     * them is always wrong and always adjacent.
     */
    private fun wrongCellTouching(cell: Int, row: Int): Int {
        val column = level.board.colOf(cell)
        val col = (column - 1..column + 1)
            .filter { it in 0 until level.size }
            .first { it != level.solution[row] }
        return level.board.cellAt(row, col)
    }

    /** A player who has run out of both boosters, which is most players. */
    private suspend fun emptyHandedCache(): InMemoryAppCache =
        InMemoryAppCache().apply { set(AppData(sniffs = 0, treats = 0)) }

    /**
     * One second of the puzzle clock.
     *
     * The real one comes from a `LaunchedEffect` in `GameScreen` — see
     * `GameAction.ClockTicked` for why it is not a timer in the ViewModel — so
     * here a test spends seconds on [clock] and then says how many the screen
     * would have reported.
     */
    private fun GameViewModel.tick() {
        takeAction(GameAction.ClockTicked)
        settle()
    }

    /**
     * A wrong cell the player could actually tap right now.
     *
     * Not the same as "any wrong cell": auto-mark rules cells out as dogs land,
     * and a tap on a marked cell is correctly ignored. Picking blind made two
     * tests assert on strikes that the game had every right to swallow.
     */
    private fun tappableWrongCell(vm: GameViewModel): Int =
        (0 until level.board.cellCount).first { cell ->
            val row = level.board.rowOf(cell)
            level.board.colOf(cell) != level.solution[row] &&
                cell !in vm.state.autoMarks &&
                cell !in vm.state.manualMarks &&
                cell !in vm.state.placedCells
        }

    private companion object {
        /**
         * Everything the engine can reach, so a check against what a
         * technique proved is not fenced in by the sheet's own limit.
         */
        const val WHOLE_BATCH = 200

        const val FixedHour = 12

        /** Arbitrary, and deliberately not "today" — nothing here reads a clock. */
        val DailyDate = LocalDate(2026, 9, 7)

        /**
         * A daily id that also exists in the campaign, so a test asserting the
         * right pack is asserting something. Daily 200 is a 6x6, campaign 200 an
         * 8x8.
         */
        const val DailyLevel = 200

        /** Days already in the bag when a daily test starts. */
        const val OpeningStreak = 4

        /** Arbitrary but fixed: 2026-01-01T12:00:00Z, so `localHour` is 12 in UTC. */
        val FixedClock = object : Clock {
            override fun now(): Instant = Instant.parse("2026-01-01T12:00:00Z")
        }

        /** Past the starter-dog band, so the board opens empty. */
        const val PlainLevel = 200

        /**
         * The board in the SD-122 report: a 5x5 inside the starter-dog opening
         * run, so the player places four dogs rather than five.
         */
        const val ReportedSlowSolveLevel = 16

        /**
         * The gaps between that run's four placements, from its session log,
         * rounded to the second the win sheet renders.
         *
         * Eighty-six seconds end to end, and eighty-five of them in the first
         * two pauses. Written out rather than reduced to a pace because the
         * distribution is the bug: a steady pace averaging the same total rates
         * three paws, and this rated five.
         */
        val ReportedSlowSolvePauses = listOf(
            63.seconds,
            22.seconds,
            1.seconds,
            1.seconds,
        )

        /**
         * A shipped board whose opening sniff has more than one reason in it: 4
         * squares from confinement and 20 from a forced dog, and the two sets do
         * not overlap.
         *
         * Named rather than reached for at random because most boards do not
         * work here. On the usual one the whole batch comes from a single
         * technique, so a hint that lit the entire batch and named one reason
         * would be telling the truth by accident, and a test on that board
         * cannot tell the two apart.
         */
        const val MixedReasonLevel = 173

        /** Inside the starter-dog band. */
        const val StarterDogLevel = 1

        /** Mirrors `ProgressionStarterDogLevelsPerBand.default`. */
        const val DefaultStarterDogLevelsPerBand = 3

        /** Mirrors `ProgressionStarterDogOpeningLevels.default`. */
        const val DefaultStarterDogOpeningLevels = 16

        /**
         * The first campaign board that opens with nothing placed. Written out
         * rather than derived from [DefaultStarterDogOpeningLevels], so the
         * off-by-one is asserted and not assumed.
         */
        const val FirstEmptyBoard = 17

        /**
         * The first level at each grid size, 4x4 through 10x10. Spelled out
         * rather than summed off `LevelCurve.campaign`, so a re-curve that moved
         * a boundary shows up here as a failure and not as agreement.
         */
        val BandFirstLevels = listOf(1, 11, 41, 101, 181, 281, 391)

        /** The board a player's first 7x7 is, and the one the old rule missed. */
        const val FirstSevenBySeven = 101

        /** The biggest grid the campaign reaches, opening its band. */
        const val FirstTenByTen = 391

        /**
         * A daily whose id also sits at the head of a campaign band, which is
         * the only way to tell "position in a band" from "low level id".
         */
        const val LowDailyLevel = 2

        /** The level the rehearsal opens in front of, and hands back to. */
        const val FirstGuidedLevel = 1

        /**
         * A ceiling on how many steps a script may take, so a lesson that
         * refuses to advance fails the test instead of hanging it.
         */
        const val StepBudget = 20

        /** Long enough that the next tap starts a fresh gesture. */
        val SettleGap = 500.milliseconds

        /** A player looking at the board. Real time, and it has to be counted. */
        val Thinking = 30.seconds

        /**
         * The time on the record when a time-to-beat test opens a board.
         *
         * Deliberately between one [Thinking] and three, so a fixture can land
         * on either side of the target by spending seconds rather than by
         * arithmetic nobody can read.
         */
        const val PreviousBest = 90_000L

        /**
         * A banked score no clean run of [PlainLevel] gets near, so a replay
         * that scores less than the record is a fixture rather than a
         * coincidence.
         */
        const val HighScore = 1_000_000

        /**
         * A holding above the refill floor, which is where level rewards leave
         * a player and the only place a floor can be told from an assignment.
         */
        const val Stash = 5

        /** The defaults [withoutTheBoard] projects the played board onto. */
        val Blank = GameState()

        /** Past `StruggleDetector`'s idle window, with room to spare. */
        val Staring = 12.seconds

        /** Past `EmptyBoardNoteAfterMs`: long enough to have read the board. */
        val Reading = 5.seconds

        /** Past the end of one attention burst. */
        val ABurst = 8.seconds

        /** A board somebody was well into before they put the phone down. */
        val FiveMinutesIn = 5.minutes

        /** A phone call, a school run, a night. None of it is play. */
        val AnHourAway = 1.hours

        /** Just past the commit window, so a second tap is a second note. */
        val LateGap = 400.milliseconds

        /**
         * Out to the daily route and back, which is nothing like two taps on
         * one card. Past `DailyRouteWindowMs` with room to spare.
         */
        val ARoundTrip = 3.seconds

        /**
         * A gap between taps on one card. Inside `DailyRouteWindowMs`, but
         * three of them are not, which is what a hammered card looks like.
         */
        val AHammerGap = 400.milliseconds

        /**
         * Longer than the speed window of the biggest board these tests play,
         * so the speed multiplier is exactly 1.0 and a placement's score is
         * arithmetic a test can state rather than a second copy of the formula.
         *
         * Derived rather than written down. It was a flat twenty seconds, which
         * stopped being past the window the moment `scoring.speedWindowMs`
         * doubled, and the three tests that lean on it failed with an
         * off-by-a-multiplier that said nothing about the window.
         */
        val PastSpeedWindow =
            (Scoring.speedWindowMsFor(Board.MAX_SIZE) + 1).milliseconds

        /** Any badge will do; these tests care about whether one is shown. */
        val AnyAchievement = Achievement(AchievementId.FirstSteps, Stat.LevelsCleared, target = 1)

        /**
         * Two unlock times either side of a watermark. The trophy's count is a
         * comparison, so the numbers only have to be ordered.
         */
        const val SeenUnlockAt = 1_000L
        const val FreshUnlockAt = 2_000L

        /** Older than the watermark: the play a late catalog addition back-fills onto. */
        const val OldPlayAt = 500L

        /** A streak record worth posting, and not one any other fake reports. */
        const val LongestRun = 9

        /**
         * A week's worth of points, chosen not to collide with any lifetime
         * total the fixtures produce — the two being confusable is the whole
         * failure the weekly board is exposed to.
         */
        const val WeekSoFar = 12_345

        /** An arbitrary instant standing in for one Game Center handed back. */
        const val WindowStart = 1_757_376_000_000L

        /** Mirrors `ProgressionSkipsPerDay.default`. */
        const val DefaultSkipsPerDay = 3

        /** Mirrors `BoostersProSniffsPerAttempt` / `BoostersProTreatsPerAttempt`. */
        const val DefaultProBoosters = 3

        /**
         * A campaign level the shipped `boosters.treatSchedule` pays on, and
         * past the starter-dog band so the board opens empty. Level 200 is
         * both: it sits in the every-twenty-fifth band and 200 divides by 25.
         */
        const val RewardLevel = 200

        /** In the same band but not a multiple of it, so a reward there is a bug. */
        const val PlainRewardlessLevel = 201

        const val THREE = 3
        const val SEVEN = 7

        /** A milestone the streak celebrates. */
        const val SEVEN_DAYS = 7
        const val TWELVE_DAYS = 12

        /** A whole-campaign schedule at one rate, as the config map holds it. */
        fun everyN(rate: Int): List<Map<String, Int>> =
            listOf(TreatBand(fromLevel = 1, everyNLevels = rate)).asFallbackConfig()
    }

    /**
     * In-memory [DailyRepository] that keeps the three rules the game leans on.
     *
     * A date with a result is never overwritten (the primary key does that in
     * Room), `playable` follows from the result exactly as [DailyStatus] defines
     * it, and **a clear moves the streak**. The last one matters: a ViewModel
     * that read the streak before writing the clear would still look right
     * against a fake whose streak never changed.
     */
    private class FakeDaily(
        date: LocalDate = DailyDate,
        levelId: Int = DailyLevel,
        streak: Int = OpeningStreak,
        enabled: Boolean = true,
        result: DailyResult? = null,
        /** Days already in the bag, for anything that folds over the history. */
        history: List<DailyResult> = emptyList(),
        freezeOffer: FreezeOffer? = null,
        restoreOffer: RestoreOffer? = null,
        private val freezeResult: FreezeResult = FreezeResult.NothingToFreeze,
        private val restoreResult: RestoreResult = RestoreResult.NothingToRestore,
        private val freezeThrows: Boolean = false,
    ) : DailyRepository {

        val writes = history.toMutableList()
        var freezesRequested = 0
            private set
        var restoresRequested = 0
            private set

        private val state = MutableStateFlow(
            DailyStatus(
                date = date,
                packIndex = levelId - 1,
                levelId = levelId,
                result = result,
                streak = streak,
                freezeOffer = freezeOffer,
                restoreOffer = restoreOffer,
                resetsIn = 6.hours,
                enabled = enabled,
            ),
        )

        override fun observe(): Flow<DailyStatus> = state

        override suspend fun status(): DailyStatus = state.value

        override suspend fun history(): List<DailyResult> = writes.toList()

        override suspend fun onCompleted(date: LocalDate, score: Int, paws: Int, timeMs: Long) {
            write(date, DailyOutcome.Completed, score, paws, timeMs)
        }

        override suspend fun useFreeze(): FreezeResult {
            freezesRequested++
            if (freezeThrows) error("no ad service")
            return freezeResult
        }

        override suspend fun restoreStreak(): RestoreResult {
            restoresRequested++
            if (freezeThrows) error("no ad service")
            return restoreResult
        }

        override suspend fun reset() {
            writes.clear()
        }

        private fun write(
            date: LocalDate,
            outcome: DailyOutcome,
            score: Int,
            paws: Int,
            timeMs: Long,
        ) {
            if (writes.any { it.date == date }) return
            val snapshot = state.value
            val result = DailyResult(date, snapshot.packIndex, outcome, score, paws, timeMs)
            writes += result
            if (date != snapshot.date) return
            state.value = snapshot.copy(
                result = result,
                streak = if (outcome == DailyOutcome.Completed) {
                    snapshot.streak + 1
                } else {
                    snapshot.streak
                },
            )
        }
    }

    /** In-memory [AppCache], so a settings toggle can be asserted without disk. */
    /**
     * A streak that never wants the screen.
     *
     * The default for every test here, because a ceremony firing mid-assertion
     * would make an unrelated test about the win path fail for a reason that has
     * nothing to do with it. The tests that care about the ceremony hand in one
     * that answers.
     */
    private class SilentStreak(
        private val prompt: StreakPrompt = StreakPrompt.None,
        /** The record the leaderboard is fed, which nothing else here reads. */
        longest: Int = 0,
        /** The run in progress, for anything asserting the board leaves it alone. */
        current: Int = 0,
    ) : StreakRepository {
        val shown = mutableListOf<StreakPrompt>()
        override fun observe(): Flow<StreakSummary> = flowOf(empty)
        override suspend fun summary(): StreakSummary = empty
        var boardsRecorded = 0
            private set

        override suspend fun onBoardCompleted() {
            boardsRecorded++
        }

        override suspend fun pendingPrompt(): StreakPrompt = prompt
        override suspend fun onPromptShown(prompt: StreakPrompt) { shown += prompt }
        override suspend fun reset() = Unit

        private val empty = StreakSummary(
            current = current,
            longest = longest,
            today = LocalDate(2026, 1, 1),
            days = emptyList(),
            playedToday = true,
            untilTomorrow = Duration.ZERO,
        )
    }

    private class InMemoryAppCache : AppCache {
        private val state = MutableStateFlow(AppData())
        override val updates: Flow<AppData> = state
        override suspend fun get(): AppData = state.value
        override suspend fun set(value: AppData) { state.value = value }
        override suspend fun clear() { state.value = AppData() }
    }

    /**
     * A cache whose writes fail.
     *
     * Reads still work, so a board opens normally and only the persisting half
     * breaks. That is the shape of a real storage failure, and it is the one
     * that turns "we remembered that for you" into "you are stuck".
     */
    private class ThrowingAppCache : AppCache {
        private val state = MutableStateFlow(AppData())
        override val updates: Flow<AppData> = state
        override suspend fun get(): AppData = state.value
        override suspend fun set(value: AppData): Unit = error("disk is full")
        override suspend fun clear(): Unit = error("disk is full")
    }

    /**
     * The other half: a cache whose *reads* fail, so the board opens knowing
     * none of the player's display settings.
     *
     * `updates` never emits, deliberately. A read that throws and a stream that
     * then delivers the record anyway is not a failure the app can have, and
     * seeding it would let the settings flow paper over the fallback under test.
     */
    private class UnreadableAppCache : AppCache {
        override val updates: Flow<AppData> = emptyFlow()
        override suspend fun get(): AppData = error("cache is corrupt")
        override suspend fun set(value: AppData) = Unit
        override suspend fun clear() = Unit
    }

    /**
     * In-memory [ProgressRepository].
     *
     * Keeps the two rules the game leans on — a metric only ever improves, and
     * clearing a level opens the next — so a test asserting on either is
     * asserting the contract the Room implementation also has to meet. It keeps
     * the *unclamped* `unlockedThrough`, one past the end of the pack after the
     * last level, because clamping that is the game's job.
     */
    /** Keeps every attempt handed to it, so a test can assert on what was recorded. */
    private class RecordingAchievements(
        /** What every recorded attempt unlocks. Empty is the normal answer. */
        private val unlocks: List<Achievement> = emptyList(),
        /**
         * Badges already earned, against the epoch-ms of the attempt that earned
         * them — the shape the trophy's count reads.
         */
        unlocked: Map<AchievementId, Unlock> = emptyMap(),
    ) : AchievementsRepository {
        val recorded = mutableListOf<LevelResult>()

        /**
         * A live flow rather than a snapshot, because the real repository
         * re-emits when an unlock lands and the trophy is wired to that.
         */
        private val history = MutableStateFlow(AchievementState(unlocked = unlocked))

        override fun observe(): Flow<AchievementState> = history

        override suspend fun state(): AchievementState = history.value

        override suspend fun record(result: LevelResult): List<Achievement> {
            recorded += result
            // Stamped with the attempt's own time, as `AchievementEngine` does.
            // A fake that returned unlocks without logging them would let the
            // badge count pass on a repository that never remembers anything.
            history.value = history.value.copy(
                unlocked = history.value.unlocked + unlocks.associate { it.id to Unlock(result.finishedAt) },
            )
            return unlocks
        }

        override suspend fun reset() {
            recorded.clear()
            history.value = AchievementState.Empty
        }
    }

    /**
     * A ledger that answers the same number for every window, and records which
     * windows it was asked about. [broken] is the disk failing under the lambda.
     */
    private class FixedScoreLedger(
        private val since: Int = WeekSoFar,
        private val broken: Boolean = false,
    ) : ScoreLedger {
        val asked = mutableListOf<Long>()

        override suspend fun bank(points: Int) = Unit

        override suspend fun bankedSince(startMillis: Long): Int {
            asked += startMillis
            if (broken) error("the ledger is gone")
            return since
        }
    }

    /** A streak repository that cannot answer, so the clear has to cope. */
    private class BrokenStreak : StreakRepository {
        override fun observe(): Flow<StreakSummary> = emptyFlow()
        override suspend fun summary(): StreakSummary = error("the streak tables are gone")
        override suspend fun onBoardCompleted() = Unit

        override suspend fun pendingPrompt(): StreakPrompt = StreakPrompt.None
        override suspend fun onPromptShown(prompt: StreakPrompt) = Unit
        override suspend fun reset() = Unit
    }

    /** Every submission, in order, so a test can see what a clear posted. */
    private class RecordingLeaderboards : Leaderboards {
        val submitted = mutableListOf<Pair<Leaderboard, Long>>()

        /**
         * The recurring boards, held unresolved. A windowed submission is a
         * question rather than a number until the platform names a window, and
         * the test is the thing standing in for the platform here.
         */
        val windowed = mutableListOf<Pair<Leaderboard, WindowedScore>>()

        override val isOfferable: StateFlow<Boolean> = MutableStateFlow(false)

        override fun submit(board: Leaderboard, value: Long) {
            submitted += board to value
        }

        override fun submitWindowed(board: Leaderboard, points: WindowedScore) {
            windowed += board to points
        }

        override fun openDashboard(board: Leaderboard?) = Unit
    }

    private class InMemoryProgress : ProgressRepository {
        private val records = mutableMapOf<Int, LevelRecord>()

        fun grantAccess(levelId: Int) {
            val current = records[levelId] ?: LevelRecord.unplayed(levelId)
            records[levelId] = current.copy(state = current.state.orUnlocked())
        }

        override fun observe(levelId: Int): Flow<LevelRecord> =
            flowOf(records[levelId] ?: LevelRecord.unplayed(levelId))

        override suspend fun record(levelId: Int): LevelRecord =
            records[levelId] ?: LevelRecord.unplayed(levelId)

        override suspend fun all(): List<LevelRecord> = records.values.sortedBy { it.levelId }

        override suspend fun unlockedThrough(): Int = records.values
            .filter { it.state != LevelState.Locked }
            .maxOfOrNull { it.levelId }
            ?: LevelRecord.FIRST_LEVEL_ID

        override suspend fun onAttemptStarted(levelId: Int) {
            val current = record(levelId)
            records[levelId] = current.copy(
                state = current.state.orUnlocked(),
                attempts = current.attempts + 1,
            )
        }

        override suspend fun onCompleted(levelId: Int, score: Int, paws: Int, timeMs: Long) {
            val current = record(levelId)
            records[levelId] = current.copy(
                state = LevelState.Completed,
                bestScore = maxOf(current.bestScore, score),
                bestPaws = maxOf(current.bestPaws, paws),
                bestTimeMs = if (current.bestTimeMs == 0L) {
                    timeMs
                } else {
                    minOf(current.bestTimeMs, timeMs)
                },
            )
            unlock(levelId + 1)
        }

        override suspend fun onSkipped(levelId: Int) {
            val current = record(levelId)
            if (current.state != LevelState.Completed) {
                records[levelId] = current.copy(state = LevelState.Skipped)
            }
            unlock(levelId + 1)
        }

        override suspend fun reset() {
            records.clear()
        }

        private suspend fun unlock(levelId: Int) {
            records[levelId] = record(levelId).let { it.copy(state = it.state.orUnlocked()) }
        }

        private fun LevelState.orUnlocked(): LevelState =
            if (this == LevelState.Locked) LevelState.Unlocked else this
    }

    /**
     * A progress store whose reads throw, for the paths that have to survive one.
     *
     * Writes are kept working rather than also throwing, so a test using this is
     * about the read it names and not about a store that is broken in every
     * direction at once.
     */
    private class BrokenProgress : ProgressRepository by (InMemoryProgress().apply { grantAccess(LevelPacks.lastCampaignLevelId) }) {
        override suspend fun all(): List<LevelRecord> = error("the disk is not talking")
    }

    /**
     * In-memory [SkipRepository] that keeps the one rule the game leans on: the
     * allowance goes *down* when a skip is taken. A fake whose count never moved
     * would let a ViewModel that offered an infinite skip look correct.
     */
    private class FakeSkips(
        private var remaining: Int = DefaultSkipsPerDay,
        private val declines: Boolean = false,
    ) : SkipRepository {
        val skipped = mutableListOf<Int>()

        override suspend fun remainingToday(): Int = remaining

        override suspend fun skip(levelId: Int): SkipResult {
            if (remaining <= 0) return SkipResult.NoneLeft
            if (declines) return SkipResult.Declined
            remaining--
            skipped += levelId
            return SkipResult.Skipped(remaining)
        }
    }

    /** The store's answer to a price, and nothing else: purchases go through the entitlements fake. */
    private class FakeStore(private val price: String? = "$4.99") : StoreBilling {
        override suspend fun ownership(productId: String): StoreOwnership = StoreOwnership.NotOwned
        override suspend fun purchase(productId: String): StorePurchaseOutcome =
            StorePurchaseOutcome(StorePurchaseResult.Cancelled)

        override suspend fun restore(productId: String): StoreOwnership = StoreOwnership.NotOwned
        override suspend fun priceLabel(productId: String): String? = price
    }

    private class FixedAdGate(private val outcome: RewardOutcome) : AdGate {
        var rewardedShown = 0
            private set
        var interstitialsAsked = 0
            private set
        var levelsCleared = 0
            private set

        override suspend fun showRewarded(placement: AdPlacement): RewardOutcome {
            rewardedShown++
            return outcome
        }

        override suspend fun showInterstitial(placement: AdPlacement): Boolean {
            interstitialsAsked++
            return false
        }

        override suspend fun levelCleared() {
            levelsCleared++
        }

        override fun preload(placement: AdPlacement) = Unit
    }

    private class FreeEntitlementsFake : Entitlements {
        override val isPro: StateFlow<Boolean> = MutableStateFlow(false)
        override suspend fun purchasePro(trigger: String?) = PurchaseOutcome.Unavailable
        override suspend fun restore() = RestoreOutcome.NothingToRestore
    }

    private class ProEntitlements : Entitlements {
        override val isPro: StateFlow<Boolean> = MutableStateFlow(true)
        override suspend fun purchasePro(trigger: String?) = PurchaseOutcome.AlreadyOwned
        override suspend fun restore() = RestoreOutcome.Restored
    }

    /**
     * Pro bought somewhere else while this board is open, which is what the gear
     * makes possible: Settings offers the paywall and the player comes straight
     * back to the board they left.
     */
    /** Answers a purchase with a fixed outcome and remembers which button asked. */
    private class RecordingBuyable(private val outcome: PurchaseOutcome) : Entitlements {
        override val isPro = MutableStateFlow(false)
        val triggers = mutableListOf<String?>()
        override suspend fun purchasePro(trigger: String?): PurchaseOutcome {
            triggers += trigger
            if (outcome is PurchaseOutcome.Success || outcome is PurchaseOutcome.AlreadyOwned) isPro.value = true
            return outcome
        }
        override suspend fun restore() = RestoreOutcome.NothingToRestore
    }

    /** Inside the new-user grace: every reward is free and nothing may be sold. */
    private class GracedAdGate : AdGate {
        override suspend fun showRewarded(placement: AdPlacement): RewardOutcome =
            RewardOutcome.GrantedWithoutAd("new_user_grace")
        override fun preload(placement: AdPlacement) = Unit
        override suspend fun inNewUserGrace(): Boolean = true
    }

    private class BuyableEntitlements : Entitlements {
        override val isPro = MutableStateFlow(false)
        override suspend fun purchasePro(trigger: String?): PurchaseOutcome {
            isPro.value = true
            return PurchaseOutcome.Success
        }
        override suspend fun restore() = RestoreOutcome.Restored
    }
}
