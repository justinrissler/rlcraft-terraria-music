package com.justinrissler.terramusic.client;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

import java.util.Arrays;

/**
 * Decides whether the player is "underground" from the world around them, never from elevation alone.
 *
 * <ul>
 *   <li><b>Sky light</b>: Minecraft's per-block daylight level (independent of time of day): 15 under open
 *   sky, dropping by about 1 per block away from an opening.</li>
 *   <li><b>Cover</b>: opaque solid blocks directly above the player's head. Leaves, glass and water don't
 *   count, so an ocean floor or a forest canopy isn't "underground".</li>
 *   <li><b>Depth below the surrounding ground</b>: the median natural ground level 20 blocks out in 8
 *   directions (skipping trunks, leaves and plants) minus the player's Y. A treehouse or a floating tower
 *   is above the ground around it, so it isn't underground however enclosed it is. A cave inside a
 *   mountain is below the mountain's surface on most sides, so it still is.</li>
 * </ul>
 *
 * <p>Underground needs all three. Separate enter/exit thresholds plus a short confirmation delay stop it
 * flickering at cave mouths.
 */
public final class UndergroundDetector {

    static final int ENTER_MAX_SKY_LIGHT = 4;
    static final int ENTER_MIN_COVER = 4;
    /** Must be at least this many blocks below the surrounding ground to enter underground. */
    static final int ENTER_MIN_DEPTH = 2;
    static final int EXIT_MIN_SKY_LIGHT = 8;
    static final int EXIT_MAX_COVER = 2;
    /** Leaves underground once this many blocks (or more) above the surrounding ground. */
    static final int EXIT_MAX_DEPTH = -2;
    /** A change has to be seen this many evaluations in a row before it takes effect (~1 s). */
    static final int CONFIRMATIONS = 2;
    /** Depth couldn't be measured (surroundings not loaded); the depth condition is skipped. */
    public static final int NO_DEPTH = Integer.MIN_VALUE;

    private static final int MAX_COVER = 16;
    private static final int MAX_SCAN = 96;
    private static final int[][] SAMPLES = {
            {20, 0}, {-20, 0}, {0, 20}, {0, -20}, {14, 14}, {14, -14}, {-14, 14}, {-14, -14}};

    private boolean underground;
    private int pending;

    public int lastSkyLight = 15;
    public int lastCover;
    public int lastDepth = NO_DEPTH;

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
        int surface = surroundingGround(world, feet);
        int depth = surface == NO_DEPTH ? NO_DEPTH : surface - feet.getY();
        lastSkyLight = sky;
        lastCover = cover;
        lastDepth = depth;
        return decide(sky, cover, depth);
    }

    boolean decide(int skyLight, int cover) {
        return decide(skyLight, cover, NO_DEPTH);
    }

    /** Pure decision step, separated from the world for testing. */
    boolean decide(int skyLight, int cover, int depth) {
        boolean depthKnown = depth != NO_DEPTH;
        boolean wanted;
        if (underground) {
            wanted = !(skyLight >= EXIT_MIN_SKY_LIGHT || cover <= EXIT_MAX_COVER
                    || (depthKnown && depth <= EXIT_MAX_DEPTH));
        } else {
            wanted = skyLight <= ENTER_MAX_SKY_LIGHT && cover >= ENTER_MIN_COVER
                    && (!depthKnown || depth >= ENTER_MIN_DEPTH);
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

    /** Median natural ground level (the Y you'd stand at) around the player, or {@link #NO_DEPTH}. */
    static int surroundingGround(World world, BlockPos feet) {
        int[] heights = new int[SAMPLES.length];
        int n = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int[] s : SAMPLES) {
            int x = feet.getX() + s[0];
            int z = feet.getZ() + s[1];
            pos.setPos(x, 0, z);
            if (!world.isBlockLoaded(pos)) {
                continue;
            }
            int top = world.getHeight(pos).getY();
            for (int y = top - 1; y > 0 && y >= top - 96; y--) {
                pos.setY(y);
                if (isNaturalGround(world.getBlockState(pos).getMaterial())) {
                    heights[n++] = y + 1;
                    break;
                }
            }
        }
        if (n < 3) {
            return NO_DEPTH;
        }
        int[] h = Arrays.copyOf(heights, n);
        Arrays.sort(h);
        return h[n / 2];
    }

    /** Terrain (and water) rather than trunks, leaves, plants, or things built of wood. */
    static boolean isNaturalGround(Material m) {
        return m == Material.GROUND || m == Material.GRASS || m == Material.ROCK || m == Material.SAND
                || m == Material.CLAY || m == Material.CRAFTED_SNOW || m == Material.ICE
                || m == Material.PACKED_ICE || m == Material.WATER || m == Material.LAVA;
    }
}
