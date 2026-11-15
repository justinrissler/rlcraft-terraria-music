package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.TerraMusic;
import com.justinrissler.terramusic.audio.MusicEngine;
import com.justinrissler.terramusic.audio.VoiceInfo;
import com.justinrissler.terramusic.tracks.Playlist;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Client-side {@code /terramusic} command:
 * {@code force <slot>|off}, {@code fade [seconds]}, {@code skip}, {@code status}, {@code slots},
 * {@code nearby} (entity IDs within 48 blocks, for mapping bosses), {@code reload}.
 */
public final class TerraMusicCommand extends CommandBase {

    private static final List<String> SUBCOMMANDS = Arrays.asList("force", "fade", "skip", "status", "slots", "nearby", "reload");

    private final MusicEngine engine;

    public TerraMusicCommand(MusicEngine engine) {
        this.engine = engine;
    }

    @Override
    public String getName() {
        return "terramusic";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/terramusic <force <slot>|off | fade [seconds] | skip | status | slots | nearby | reload>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean checkPermission(MinecraftServer server, ICommandSender sender) {
        return true;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new WrongUsageException(getUsage(sender));
        }
        switch (args[0].toLowerCase()) {
            case "force":
                if (args.length < 2) {
                    throw new WrongUsageException("/terramusic force <slot>|off");
                }
                if (args[1].equalsIgnoreCase("off")) {
                    SlotResolver.setForcedSlot(null);
                    send(sender, "Forced slot cleared.");
                } else if (engine.getSlots().get(args[1]) == null) {
                    send(sender, TextFormatting.RED + "Unknown or empty slot: " + args[1] + " (see /terramusic slots)");
                } else {
                    SlotResolver.setForcedSlot(args[1]);
                    send(sender, "Forcing slot " + args[1] + ".");
                }
                break;
            case "fade":
                if (args.length < 2) {
                    send(sender, String.format("Crossfade time: %.1f s (/terramusic fade <seconds>)", Settings.fadeSeconds));
                    break;
                }
                float seconds;
                try {
                    seconds = Float.parseFloat(args[1]);
                } catch (NumberFormatException e) {
                    throw new WrongUsageException("/terramusic fade <seconds>");
                }
                if (seconds < 0.1f || seconds > 60f) {
                    throw new WrongUsageException("Fade time must be between 0.1 and 60 seconds");
                }
                Settings.fadeSeconds = seconds;
                engine.setFadeSeconds(seconds);
                send(sender, String.format("Crossfade time set to %.1f s for now. To keep it, set general.fadeSeconds"
                        + " in config/terramusic/terramusic.json.", seconds));
                break;
            case "skip":
                engine.skip();
                send(sender, "Skipping to another track.");
                break;
            case "status":
                send(sender, "Slot: " + engine.getActiveSlot()
                        + (SlotResolver.getForcedSlot() != null ? " (forced)" : "")
                        + String.format(", gain %.2f", engine.getGain())
                        + (engine.isPaused() ? ", paused" : "") + ", " + engine.getStatus());
                for (VoiceInfo v : engine.getVoices()) {
                    send(sender, String.format(" %s %s %s/%s vol %.2f", v.target > 0f ? ">" : "-", v.trackKey,
                            VoiceInfo.formatTime(v.positionFrames), VoiceInfo.formatTime(v.totalFrames), v.volume));
                }
                break;
            case "slots":
                for (Map.Entry<String, Playlist> e : engine.getSlots().all().entrySet()) {
                    send(sender, TextFormatting.YELLOW + e.getKey() + TextFormatting.RESET + ": " + e.getValue().id.replace("+", ", "));
                }
                break;
            case "nearby": {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc.world == null || mc.player == null) {
                    break;
                }
                Map<String, Integer> counts = new TreeMap<>();
                for (Entity e : mc.world.loadedEntityList) {
                    if (e instanceof EntityLivingBase && e != mc.player && e.getDistanceSq(mc.player) <= 48 * 48) {
                        ResourceLocation key = EntityList.getKey(e);
                        if (key != null) {
                            counts.merge(key.toString(), 1, Integer::sum);
                        }
                    }
                }
                if (counts.isEmpty()) {
                    send(sender, "No mobs within 48 blocks.");
                }
                for (Map.Entry<String, Integer> e : counts.entrySet()) {
                    String slot = BossTable.BOSSES.get(e.getKey());
                    send(sender, e.getKey() + " x" + e.getValue()
                            + (slot != null ? TextFormatting.YELLOW + " (boss: " + slot + ")" : ""));
                }
                break;
            }
            case "reload": {
                List<String> problems = TerraMusic.reloadAll();
                send(sender, "Reloaded config and music: " + TerraMusic.catalog.size() + " tracks, "
                        + engine.getSlots().all().size() + " slots.");
                for (String p : problems) {
                    send(sender, TextFormatting.RED + p);
                }
                break;
            }
            default:
                throw new WrongUsageException(getUsage(sender));
        }
    }

    @Override
    public List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args, @Nullable BlockPos targetPos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, SUBCOMMANDS);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("force")) {
            List<String> options = new ArrayList<>(engine.getSlots().all().keySet());
            options.add("off");
            return getListOfStringsMatchingLastWord(args, options);
        }
        return Collections.emptyList();
    }

    private static void send(ICommandSender sender, String message) {
        sender.sendMessage(new TextComponentString(message));
    }
}
