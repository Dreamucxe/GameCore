package com.gamecore.core.overlay

import com.gamecore.actions.model.ActionTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ten Actions trigger slots are declared twice: once as the model's slot cap, and once as the
 * overlay's window slots. The model is pure Kotlin and cannot see `OverlaySlot`, so the two numbers are
 * checked here rather than derived from a third constant. A drift would mean a trigger a user can bind
 * in the editor with no window to draw it, or a window that can never be bound.
 */
class ActionSlotParityTest {

    @Test
    fun `model cap and overlay slots agree`() {
        assertEquals(ActionTrigger.MAX_SLOTS, OverlaySlot.ACTION_TRIGGERS.size)
    }

    @Test
    fun `every trigger index resolves to its own slot`() {
        for (index in 0 until ActionTrigger.MAX_SLOTS) {
            assertEquals(OverlaySlot.ACTION_TRIGGERS[index], OverlaySlot.actionTrigger(index))
            assertEquals(index + 1, OverlaySlot.ACTION_TRIGGERS[index].name.removePrefix("ACTION_TRIGGER_").toInt())
        }
        assertNull(OverlaySlot.actionTrigger(ActionTrigger.MAX_SLOTS))
        assertNull(OverlaySlot.actionTrigger(-1))
    }

    @Test
    fun `trigger slots are distinct and do not collide with the status chip`() {
        val slots = OverlaySlot.ACTION_TRIGGERS
        assertEquals(slots.size, slots.toSet().size)
        assertTrue(OverlaySlot.ACTIONS_STATUS !in slots)
    }
}
