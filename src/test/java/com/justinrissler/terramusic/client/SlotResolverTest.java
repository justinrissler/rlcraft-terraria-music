package com.justinrissler.terramusic.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotResolverTest {

    @Test
    void dayAndNightBoundaries() {
        assertTrue(SlotResolver.isDay(0));
        assertTrue(SlotResolver.isDay(6000));
        assertTrue(SlotResolver.isDay(12499));
        assertFalse(SlotResolver.isDay(12500));
        assertFalse(SlotResolver.isDay(18000));
        assertFalse(SlotResolver.isDay(23499));
        assertTrue(SlotResolver.isDay(23500));
    }

    @Test
    void usesTimeOfDayNotTotalTime() {
        // World time keeps counting across days (and jumps when sleeping)
        assertTrue(SlotResolver.isDay(24000L * 57 + 1000));
        assertFalse(SlotResolver.isDay(24000L * 57 + 14000));
    }
}
