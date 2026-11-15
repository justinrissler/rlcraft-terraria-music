package com.justinrissler.terramusic.client.structures;

import com.justinrissler.terramusic.TerraMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.fml.common.Loader;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Singleplayer extra: asks the built-in server's Recurrent Complex data which structures the player is
 * standing in. Works on existing worlds (Recurrent Complex records every structure it generates). Off on
 * multiplayer servers, where that data isn't available to the client.
 *
 * <p>The lookup runs on the server thread (scheduled task) so it never races world generation; the result
 * is picked up by the client a moment later.
 */
public final class RecComplexReader {

    /** Structures within this many blocks of the player count (a little leeway around the walls). */
    private static final int MARGIN = 4;

    private boolean initialised;
    private Method get;          // WorldStructureGenerationData.get(World)
    private Method entriesAt;    // .entriesAt(StructureBoundingBox) -> Stream<Entry>
    private Class<?> structureEntry;
    private Method structureId;  // StructureEntry.getStructureID()

    private volatile List<String> latest = Collections.emptyList();
    private volatile boolean pending;

    private void init() {
        initialised = true;
        if (!Loader.isModLoaded("reccomplex")) {
            return;
        }
        try {
            Class<?> data = Class.forName("ivorius.reccomplex.world.gen.feature.WorldStructureGenerationData");
            get = data.getMethod("get", World.class);
            entriesAt = data.getMethod("entriesAt", StructureBoundingBox.class);
            structureEntry = Class.forName("ivorius.reccomplex.world.gen.feature.WorldStructureGenerationData$StructureEntry");
            structureId = structureEntry.getMethod("getStructureID");
            TerraMusic.LOGGER.info("Recurrent Complex found: named structures will be recognised in singleplayer");
        } catch (ReflectiveOperationException | LinkageError e) {
            TerraMusic.LOGGER.warn("Recurrent Complex found but its structure data couldn't be loaded", e);
            get = null;
        }
    }

    /** Structure names around the player from the last finished lookup; empty on servers. */
    public List<String> latest() {
        return latest;
    }

    /** Starts a lookup on the server thread if one isn't already running. */
    public void request(Minecraft mc, int dimension, BlockPos pos) {
        if (!initialised) {
            init();
        }
        IntegratedServer server = mc.getIntegratedServer();
        if (get == null || server == null) {
            latest = Collections.emptyList();
            return;
        }
        if (pending) {
            return;
        }
        pending = true;
        server.addScheduledTask(() -> {
            try {
                latest = lookup(server.getWorld(dimension), pos);
            } catch (Throwable t) {
                TerraMusic.LOGGER.warn("Recurrent Complex lookup failed; disabling it", t);
                get = null;
                latest = Collections.emptyList();
            } finally {
                pending = false;
            }
        });
    }

    private List<String> lookup(WorldServer world, BlockPos p) throws ReflectiveOperationException {
        if (world == null) {
            return Collections.emptyList();
        }
        Object data = get.invoke(null, world);
        if (data == null) {
            return Collections.emptyList();
        }
        StructureBoundingBox box = new StructureBoundingBox(
                p.getX() - MARGIN, p.getY() - MARGIN, p.getZ() - MARGIN,
                p.getX() + MARGIN, p.getY() + MARGIN, p.getZ() + MARGIN);
        List<String> names = new ArrayList<>();
        try (Stream<?> entries = (Stream<?>) entriesAt.invoke(data, box)) {
            Iterator<?> it = entries.iterator();
            while (it.hasNext()) {
                Object e = it.next();
                if (structureEntry.isInstance(e)) {
                    Object id = structureId.invoke(e);
                    if (id != null) {
                        names.add(id.toString());
                    }
                }
            }
        }
        return names;
    }
}
