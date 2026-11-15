package com.justinrissler.terramusic.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UndergroundDetectorTest {

    /** Feeds the same reading a few times so the confirmation delay has passed. */
    private static boolean settle(UndergroundDetector d, int sky, int cover) {
        boolean result = false;
        for (int i = 0; i < UndergroundDetector.CONFIRMATIONS + 1; i++) {
            result = d.decide(sky, cover);
        }
        return result;
    }

    @Test
    void deepCaveIsUnderground() {
        assertTrue(settle(new UndergroundDetector(), 0, 16));
    }

    @Test
    void openSkyBelowSeaLevelIsSurface() {
        // e.g. the bottom of a moated-off ocean village: open sky straight up
        assertFalse(settle(new UndergroundDetector(), 15, 0));
    }

    @Test
    void oceanFloorIsSurface() {
        // deep water blocks sky light, but water isn't solid cover
        assertFalse(settle(new UndergroundDetector(), 0, 0));
    }

    @Test
    void insideHouseIsSurface() {
        // sealed room under a 1-2 block roof: dark, but thin cover
        assertFalse(settle(new UndergroundDetector(), 0, 2));
        // near a door/window: some sky light, a little cover
        assertFalse(settle(new UndergroundDetector(), 10, 1));
    }

    @Test
    void forestCanopyIsSurface() {
        // leaves don't count as cover and let sky light through
        assertFalse(settle(new UndergroundDetector(), 11, 0));
    }

    @Test
    void needsConfirmationBeforeSwitching() {
        UndergroundDetector d = new UndergroundDetector();
        assertFalse(d.decide(0, 16), "a single reading shouldn't switch");
        assertTrue(d.decide(0, 16));
    }

    @Test
    void hysteresisAtCaveMouth() {
        UndergroundDetector d = new UndergroundDetector();
        settle(d, 0, 16);
        // walking towards the entrance: sky light creeping up but not yet 8 → stays underground
        assertTrue(settle(d, 6, 10));
        // in the open part of the entrance
        assertFalse(settle(d, 9, 10));
        // stepping back in a little: sky light 6 isn't low enough to re-enter
        assertFalse(settle(d, 6, 10));
    }

    private static boolean settle(UndergroundDetector d, int sky, int cover, int depth) {
        boolean result = false;
        for (int i = 0; i < UndergroundDetector.CONFIRMATIONS + 1; i++) {
            result = d.decide(sky, cover, depth);
        }
        return result;
    }

    @Test
    void enclosedTreehouseIsSurface() {
        // dark inside, thick wood/log walls and roof overhead, but 6 blocks above the forest floor
        assertFalse(settle(new UndergroundDetector(), 0, 8, -6));
    }

    @Test
    void floatingTowerIsSurface() {
        assertFalse(settle(new UndergroundDetector(), 0, 10, -60));
    }

    @Test
    void mountainCaveIsUnderground() {
        // high up, but the mountain's surface is far above on most sides
        assertTrue(settle(new UndergroundDetector(), 0, 16, 25));
    }

    @Test
    void climbingAboveGroundLeavesUnderground() {
        UndergroundDetector d = new UndergroundDetector();
        settle(d, 0, 16, 20);
        assertTrue(settle(d, 0, 16, 0), "level with the ground but still enclosed: keep underground");
        assertFalse(settle(d, 0, 16, -3), "above the surrounding ground: surface");
    }

    @Test
    void unknownDepthFallsBackToLightAndCover() {
        assertTrue(settle(new UndergroundDetector(), 0, 16, UndergroundDetector.NO_DEPTH));
    }

    @Test
    void brokenRoofLeavesUnderground() {
        UndergroundDetector d = new UndergroundDetector();
        settle(d, 0, 16);
        // standing under a ravine: dark-ish but almost nothing above
        assertFalse(settle(d, 5, 1));
    }
}
