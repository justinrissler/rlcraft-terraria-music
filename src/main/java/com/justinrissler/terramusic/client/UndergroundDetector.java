package com.justinrissler.terramusic.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * Decides whether the player is "underground" from sunlight and overhead cover, not elevation.
 *
 * <ul>
 *   <li><b>Sky light</b> is Minecraft's per-block daylight level (independent of time of day): 15 under
 *   open sky, dropping by about 1 per block away from an opening.</li>
 *   <li><b>Cover</b> is the number of opaque solid blocks directly above the player's head. Leaves, glass,
 *   water and other see-through blocks don't count, so an ocean floor or a forest canopy isn't "underground".</li>
 * </ul>
 *
 * <p>Underground requires both little sky light and real rock overhead, so a moated village below sea
 * level (open sky) or the inside of a house (thin roof) stays on surface music. Separate enter/exit
 * thresholds plus a short confirmation delay stop it flickering at cave mouths.
 */
public final class UndergroundDetector {

    /** Enter underground when sky light is at most this... */
    static final int ENTER_MAX_SKY_LIGHT = 4;
    /** ...and at least this many solid blocks are overhead. */
    static final int ENTER_MIN_COVER = 4;
    /** Leave underground when sky light reaches this... */
    static final int EXIT_MIN_SKY_LIGHT = 8;
    /** ...or cover drops to this or less. */
    static final int EXIT_MAX_COVER = 2;
    /** A change has to be seen this many evaluations in a row before it takes effect (~1 s). */
    static final int CONFIRMATIONS = 2;
    /** Stop counting cover past this; more doesn't change anything. */
    private static final int MAX_COVER = 16;
    /** Don't scan further than this above the player. */
    private static final int MAX_SCAN = 96;

    private boolean underground;
    private int pending;

    public int lastSkyLight = 15;
    public int lastCover;

    /** Measures at the player's position and returns the (debounced) underground state. */
    public boolean update(World world, BlockPos feet) {
        BlockPos head = feet.up();
        if (!world.isBlockLoaded(head)) {
            return underground;
        }
        int sky = world.provider.hasSkyLight()
                ? Math.max(world.getLightFor(EnumSkyBlock.SKY, feet), world.getLightFor(EnumSkyBlock.SKY, head))
                : 0;
        int cover = countCover(world, head);
        lastSkyLight = sky;
        lastCover = cover;
        return decide(sky, cover);
    }

    /** Pure decision step, separated from the world for testing. */
    boolean decide(int skyLight, int cover) {
        boolean wanted;
        if (underground) {
            wanted = !(skyLight >= EXIT_MIN_SKY_LIGHT || cover <= EXIT_MAX_COVER);
        } else {
            wanted = skyLight <= ENTER_MAX_SKY_LIGHT && cover >= ENTER_MIN_COVER;
        }
        if (wanted == underground) {
            pending = 0;
        } else if (++pending >= CONFIRMATIONS) {
            underground = wanted;
            pending = 0;
        }
        return underground;
    }

    public boolean isUnderground() {
        return underground;
    }

    public void reset() {
        underground = false;
        pending = 0;
    }

    static int countCover(World world, BlockPos head) {
        int top = world.getHeight(head).getY(); // first y above the highest light-blocking block
        int limit = Math.min(top, head.getY() + 1 + MAX_SCAN);
        int cover = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(head);
        for (int y = head.getY() + 1; y < limit && cover < MAX_COVER; y++) {
            pos.setY(y);
            IBlockState state = world.getBlockState(pos);
            if (state.getMaterial().isOpaque() && state.isFullCube()) {
                cover++;
            }
        }
        return cover;
    }
}
