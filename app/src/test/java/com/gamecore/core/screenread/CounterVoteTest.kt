package com.gamecore.core.screenread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterVoteTest {

    private val setup = CounterSetup(
        fps = 60,
        ping = 89,
        fpsRect = CounterRect(10, 0, 40, 16),
        pingRect = CounterRect(50, 0, 80, 16),
    )

    @Test
    fun `publishes the majority per digit`() {
        val vote = CounterVote(setup)
        repeat(19) { vote.offer(mapOf(CounterKind.FPS to "60", CounterKind.PING to "89")) }
        vote.offer(mapOf(CounterKind.FPS to "68", CounterKind.PING to "89"))

        val published = vote.publish()
        assertEquals("60", published[CounterKind.FPS])
        assertEquals("89", published[CounterKind.PING])
    }

    @Test
    fun `abstains without enough samples`() {
        val vote = CounterVote(setup)
        repeat(3) { vote.offer(mapOf(CounterKind.FPS to "60", CounterKind.PING to "89")) }
        assertTrue(vote.publish().isEmpty())
    }

    @Test
    fun `abstains when the frames disagree`() {
        val vote = CounterVote(setup)
        repeat(10) { vote.offer(mapOf(CounterKind.FPS to "60")) }
        repeat(10) { vote.offer(mapOf(CounterKind.FPS to "68")) }
        assertTrue(vote.publish().isEmpty())
    }

    @Test
    fun `stops publishing once a whole window has no reading`() {
        // A counter that disappears, or changes to a digit count the calibration refuses, must not leave
        // its last value on the HUD forever. Silence drains the window like disagreement does.
        val vote = CounterVote(setup)
        repeat(20) { vote.offer(mapOf(CounterKind.FPS to "60", CounterKind.PING to "89")) }
        assertEquals("60", vote.publish()[CounterKind.FPS])

        repeat(19) { vote.offer(emptyMap()) }
        assertEquals("60", vote.publish()[CounterKind.FPS])
        vote.offer(emptyMap())
        assertTrue(vote.publish().isEmpty())
    }

    @Test
    fun `a reading that returns after silence is voted on afresh`() {
        val vote = CounterVote(setup)
        repeat(20) { vote.offer(mapOf(CounterKind.FPS to "60", CounterKind.PING to "89")) }
        repeat(20) { vote.offer(emptyMap()) }
        assertTrue(vote.publish().isEmpty())

        repeat(4) { vote.offer(mapOf(CounterKind.FPS to "59", CounterKind.PING to "89")) }
        val published = vote.publish()
        assertEquals("59", published[CounterKind.FPS])
        assertEquals("89", published[CounterKind.PING])
    }

    @Test
    fun `takes the dominant length when the digit count changes`() {
        val vote = CounterVote(setup)
        repeat(12) { vote.offer(mapOf(CounterKind.FPS to "60", CounterKind.PING to "89")) }
        repeat(10) { vote.offer(mapOf(CounterKind.FPS to "144", CounterKind.PING to "89")) }
        val published = vote.publish()
        assertEquals("144", published[CounterKind.FPS])
        assertEquals("89", published[CounterKind.PING])
    }
}
