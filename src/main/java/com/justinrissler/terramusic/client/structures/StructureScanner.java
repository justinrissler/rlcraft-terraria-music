package com.justinrissler.terramusic.client.structures;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityMobSpawner;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Client-side scan of the area around the player for things that identify structures and special
 * caves: spawners (from the loaded tile entities, which is cheap), a sampled box of blocks, and villagers.
 * Works on any server, since it only uses what the client can see.
 */
public final class StructureScanner {

    /** Spawners count within this many blocks horizontally... */
    static final int SPAWNER_RADIUS = 24;
    /** ...and this many up/down. */
    static final int SPAWNER_HEIGHT = 12;
    /** Block sampling box: this many blocks out horizontally... */
    static final int BLOCK_RADIUS = 16;
    /** ...and this many up/down. */
    static final int BLOCK_HEIGHT = 10;
    /** Sample every Nth block on each axis. */
    static final int STEP = 2;
    static final int VILLAGER_RADIUS = 32;

    /** {@code quark:biome_cobblestone} variants: 0 brimstone, 1 permafrost, 2 cobbedstone. */
    static final int PERMAFROST_META = 1;
    static final int COBBEDSTONE_META = 2;

    private enum Kind {
        NONE, CRYSTAL, BIOME_COBBLESTONE, NETHER_GROUND, NETHER_BRICK, END_CITY, DUNGEON, THEME
    }

    private final Map<Block, Kind> kinds = new IdentityHashMap<>();
    private final Map<Block, ScanResult.Theme> themeOf = new IdentityHashMap<>();

    public ScanResult scan(World world, BlockPos center) {
        ScanResult r = new ScanResult();
        scanSpawners(world, center, r);
        scanBlocks(world, center, r);
        if (!r.themes.isEmpty() || r.permafrost > 0) {
            scanEnclosing(world, center, r);
        }
        scanVillagers(world, center, r);
        return r;
    }

    /** How far down to look for a floor, and up for a ceiling. */
    static final int FLOOR_DEPTH = 6;
    static final int CEILING_HEIGHT = 12;
    private static final int[][] COLUMNS = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /** Counts themed and icy floors and ceilings around the player (see {@link ScanResult#enclosing}). */
    private void scanEnclosing(World world, BlockPos c, ScanResult r) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int[] col : COLUMNS) {
            int x = c.getX() + col[0];
            int z = c.getZ() + col[1];
            countEnclosing(firstSolid(world, pos, x, c.getY() - 1, z, -1, FLOOR_DEPTH), r);
            countEnclosing(firstSolid(world, pos, x, c.getY() + 2, z, 1, CEILING_HEIGHT), r);
        }
    }

    /** The first block that blocks movement (so water, air, torches and plants are passed through), or null. */
    private static IBlockState firstSolid(World world, BlockPos.MutableBlockPos pos, int x, int y, int z, int dir, int max) {
        for (int i = 0; i < max; i++, y += dir) {
            if (y < 0 || y > 255) {
                return null;
            }
            pos.setPos(x, y, z);
            IBlockState state = world.getBlockState(pos);
            if (state.getMaterial().blocksMovement()) {
                return state;
            }
        }
        return null;
    }

    private void countEnclosing(IBlockState state, ScanResult r) {
        if (state == null) {
            return;
        }
        Block block = state.getBlock();
        Kind kind = kindOf(block);
        if (kind == Kind.THEME) {
            r.enclosing.merge(themeOf.get(block), 1, Integer::sum);
        } else if (block == Blocks.PACKED_ICE
                || (kind == Kind.BIOME_COBBLESTONE && block.getMetaFromState(state) == PERMAFROST_META)) {
            r.enclosingIcy++;
        }
    }

    private void scanSpawners(World world, BlockPos c, ScanResult r) {
        int r2 = SPAWNER_RADIUS * SPAWNER_RADIUS;
        for (TileEntity te : world.loadedTileEntityList) {
            if (!(te instanceof TileEntityMobSpawner)) {
                continue;
            }
            BlockPos p = te.getPos();
            int dx = p.getX() - c.getX();
            int dz = p.getZ() - c.getZ();
            if (dx * dx + dz * dz > r2 || Math.abs(p.getY() - c.getY()) > SPAWNER_HEIGHT) {
                continue;
            }
            r.spawners++;
            String mob = spawnerMob((TileEntityMobSpawner) te);
            if (mob.endsWith(":spider") || mob.endsWith(":cave_spider")) {
                r.spiderSpawners++;
            }
        }
    }

    private static String spawnerMob(TileEntityMobSpawner spawner) {
        try {
            NBTTagCompound tag = spawner.getSpawnerBaseLogic().writeToNBT(new NBTTagCompound());
            return tag.getCompoundTag("SpawnData").getString("id");
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void scanBlocks(World world, BlockPos c, ScanResult r) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -BLOCK_RADIUS; dx <= BLOCK_RADIUS; dx += STEP) {
            for (int dz = -BLOCK_RADIUS; dz <= BLOCK_RADIUS; dz += STEP) {
                pos.setPos(c.getX() + dx, 0, c.getZ() + dz);
                if (!world.isBlockLoaded(pos)) {
                    continue;
                }
                for (int dy = -BLOCK_HEIGHT; dy <= BLOCK_HEIGHT; dy += STEP) {
                    int y = c.getY() + dy;
                    if (y < 0 || y > 255) {
                        continue;
                    }
                    pos.setY(y);
                    IBlockState state = world.getBlockState(pos);
                    Block block = state.getBlock();
                    switch (kindOf(block)) {
                        case CRYSTAL:
                            r.crystals++;
                            break;
                        case BIOME_COBBLESTONE:
                            // one block for brimstone, permafrost and cobbedstone; brimstone isn't used
                            int variant = block.getMetaFromState(state);
                            if (variant == COBBEDSTONE_META) {
                                r.cobbedstone++;
                            } else if (variant == PERMAFROST_META) {
                                r.permafrost++;
                            }
                            break;
                        case NETHER_GROUND:
                            r.netherGround++;
                            break;
                        case NETHER_BRICK:
                            r.netherBricks++;
                            break;
                        case END_CITY:
                            r.endCityBlocks++;
                            break;
                        case DUNGEON:
                            r.dungeonBlocks++;
                            break;
                        case THEME:
                            r.themes.merge(themeOf.get(block), 1, Integer::sum);
                            break;
                        default:
                            break;
                    }
                }
            }
        }
    }

    private void scanVillagers(World world, BlockPos c, ScanResult r) {
        double r2 = VILLAGER_RADIUS * VILLAGER_RADIUS;
        for (Entity e : world.loadedEntityList) {
            if (e instanceof EntityVillager && e.isEntityAlive()
                    && e.getDistanceSq(c) <= r2 && Math.abs(e.posY - c.getY()) <= 16) {
                r.villagers++;
            }
        }
    }

    private Kind kindOf(Block block) {
        Kind k = kinds.get(block);
        if (k == null) {
            k = classify(block);
            kinds.put(block, k);
        }
        return k;
    }

    private Kind classify(Block block) {
        ResourceLocation id = block.getRegistryName();
        if (id == null) {
            return Kind.NONE;
        }
        String ns = id.getNamespace();
        String path = id.getPath();
        if ("quark".equals(ns) && "crystal".equals(path)) {
            return Kind.CRYSTAL;
        }
        if ("quark".equals(ns) && "biome_cobblestone".equals(path)) {
            return Kind.BIOME_COBBLESTONE;
        }
        if ("betternether".equals(ns) && "nether_grass".equals(path)) {
            return Kind.NETHER_GROUND;
        }
        if ("lycanitesmobs".equals(ns)) {
            ScanResult.Theme theme = lycanitesTheme(path);
            if (theme != null) {
                themeOf.put(block, theme);
                return Kind.THEME;
            }
            return Kind.NONE;
        }
        if (!"minecraft".equals(ns)) {
            return Kind.NONE;
        }
        switch (path) {
            case "netherrack":
            case "magma":
                return Kind.NETHER_GROUND;
            case "nether_brick":
            case "red_nether_brick":
            case "nether_brick_fence":
            case "nether_brick_stairs":
                return Kind.NETHER_BRICK;
            case "purpur_block":
            case "purpur_pillar":
            case "purpur_stairs":
            case "purpur_slab":
            case "end_bricks":
                return Kind.END_CITY;
            case "mossy_cobblestone":
            case "stonebrick":
            case "stone_brick_stairs":
                return Kind.DUNGEON;
            default:
                return Kind.NONE;
        }
    }

    /** Lycanites dungeon blocks are named {@code <theme>stone...} / {@code <theme>crystal}. */
    static ScanResult.Theme lycanitesTheme(String path) {
        String[][] prefixes = {
                {"aberrant", "ABERRANT"}, {"ashen", "ASHEN"}, {"demon", "DEMONIC"}, {"desert", "DESERT"},
                {"lush", "LUSH"}, {"shadow", "SHADOW"}, {"stream", "STREAM"}};
        for (String[] p : prefixes) {
            if (path.startsWith(p[0] + "stone") || path.equals(p[0] + "crystal")) {
                return ScanResult.Theme.valueOf(p[1]);
            }
        }
        return null;
    }
}
