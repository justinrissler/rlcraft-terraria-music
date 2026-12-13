package com.justinrissler.terramusic.client;

import com.justinrissler.terramusic.Settings;
import com.justinrissler.terramusic.TerraMusic;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import com.justinrissler.terramusic.audio.MusicEngine;
import com.justinrissler.terramusic.audio.VoiceInfo;
import com.justinrissler.terramusic.tracks.Playlist;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.opengl.Display;

import java.util.ArrayList;
import java.util.List;

/** Client-side hooks: mute vanilla music, feed volume/focus/slot to the engine, F3 lines. */
public final class ClientEvents {

    private final MusicEngine engine;
    private final List<ISound> records = new ArrayList<>();
    private final ContextReader contextReader = new ContextReader();
    private GameContext context = GameContext.menu();
    private SlotResolver.Decision decision = SlotResolver.decide(GameContext.menu());
    private int ticks;
    private boolean jukeboxNearby;

    public ClientEvents(MusicEngine engine) {
        this.engine = engine;
    }

    /** Cancels vanilla music, and remembers jukebox records so we can fade out near them. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlaySound(PlaySoundEvent event) {
        ISound sound = event.getResultSound();
        if (sound == null) {
            return;
        }
        SoundCategory category = sound.getCategory();
        if (category == SoundCategory.MUSIC) {
            event.setResultSound(null);
        } else if (category == SoundCategory.RECORDS) {
            records.add(sound);
        }
    }

    /** Fires on the client when the local player swings at something (and on the server; ignored there). */
    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        EntityPlayer attacker = event.getEntityPlayer();
        Minecraft mc = Minecraft.getMinecraft();
        if (attacker != null && attacker.world.isRemote && attacker == mc.player && mc.world != null) {
            contextReader.onPlayerAttack(event.getTarget(), mc.world.getTotalWorldTime());
        }
    }

    /** The last error reading the game, so each one is logged once rather than every tick. */
    private String lastReadProblem;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();

        jukeboxNearby = updateJukebox(mc);
        float volume = mc.gameSettings.getSoundLevel(SoundCategory.MASTER)
                * mc.gameSettings.getSoundLevel(SoundCategory.MUSIC)
                * Settings.volumeMultiplier;
        engine.setVolume(jukeboxNearby ? 0f : volume);
        engine.setPaused(Settings.pauseWhenUnfocused && !Display.isActive());

        if (ticks % 40 == 0 && TerraMusic.config != null && TerraMusic.config.changedOnDisk()) {
            reloadEditedConfig(mc);
        }
        if (ticks++ % Math.max(1, Settings.resolveIntervalTicks) == 0) {
            try {
                context = contextReader.read(mc);
                decision = SlotResolver.decide(context);
            } catch (RuntimeException | LinkageError ex) {
                // A music mod must never crash the game: keep the current music, and log each new problem
                String problem = String.valueOf(ex);
                if (!problem.equals(lastReadProblem)) {
                    lastReadProblem = problem;
                    TerraMusic.LOGGER.error("Couldn't read the game for music; keeping the current track", ex);
                }
                return;
            }
            engine.setActiveSlot(decision.slot);
            followIntro();
        }
    }

    /** Tells the intro how its track is doing, so it ends with the track (see {@link Intro}). */
    private void followIntro() {
        Intro intro = contextReader.intro();
        if (!intro.playing()) {
            return;
        }
        Playlist playlist = engine.getSlots().get("intro");
        VoiceInfo voice = null;
        if (playlist != null) {
            for (VoiceInfo v : engine.getVoices()) {
                if (v.target > 0f && v.playlistId.equals(playlist.id)) {
                    voice = v;
                }
            }
        }
        intro.progress(System.currentTimeMillis(), playlist != null, voice != null,
                voice == null ? 0 : voice.positionFrames, voice == null ? -1 : voice.totalFrames,
                (long) (Settings.fadeSeconds * MusicEngine.SAMPLE_RATE));
    }

    /** The config file was saved: reload it and say so in chat (with any problems). */
    private void reloadEditedConfig(Minecraft mc) {
        List<String> problems = TerraMusic.reloadAll();
        if (mc.player != null) {
            mc.player.sendMessage(new TextComponentString(TextFormatting.GOLD + "[Terra Music] "
                    + TextFormatting.RESET + "config reloaded"
                    + (problems.isEmpty() ? "" : " with " + problems.size() + " problem(s):")));
            for (String p : problems) {
                mc.player.sendMessage(new TextComponentString(TextFormatting.RED + "  " + p));
            }
        }
    }

    private boolean updateJukebox(Minecraft mc) {
        if (records.isEmpty()) {
            return false;
        }
        records.removeIf(s -> !mc.getSoundHandler().isSoundPlaying(s));
        EntityPlayer player = mc.player;
        if (player == null) {
            return false;
        }
        double range2 = Settings.jukeboxRange * Settings.jukeboxRange;
        for (ISound s : records) {
            double dx = s.getXPosF() - player.posX;
            double dy = s.getYPosF() - player.posY;
            double dz = s.getZPosF() - player.posZ;
            if (dx * dx + dy * dy + dz * dz <= range2) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void onDebugText(RenderGameOverlayEvent.Text event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!mc.gameSettings.showDebugInfo) {
            return;
        }
        List<String> left = event.getLeft();
        left.add("");
        StringBuilder head = new StringBuilder("[Terra Music] slot: ").append(engine.getActiveSlot());
        if (SlotResolver.getForcedSlot() != null) {
            head.append(" (forced)");
        }
        head.append(String.format(" | gain %.2f", engine.getGain()));
        if (engine.isPaused()) {
            head.append(" | paused (unfocused)");
        }
        if (jukeboxNearby) {
            head.append(" | jukebox");
        }
        left.add(head.toString());
        SlotResolver.Decision d = decision;
        String why = d.reason;
        if (engine.getSlots().get(d.slot) == null) {
            why += " (this slot has no tracks, so it's silent)";
        }
        addWrapped(left, "  why: ", why);
        GameContext c = context;
        if (c.inWorld) {
            left.add(String.format("  biome %s (%s) | %s (sky %d, cover %d, ground %s)",
                    c.biomeId, c.group.name().toLowerCase(), c.underground ? "underground" : "surface", c.skyLight, c.cover,
                    c.groundDepth == UndergroundDetector.NO_DEPTH ? "?"
                            : c.groundDepth >= 0 ? c.groundDepth + " below" : -c.groundDepth + " above"));
            left.add(String.format("  %s | %s | temp %.2f | time %d", c.day ? "day" : "night", c.weatherName(),
                    c.temperature, c.timeOfDay));
            if (c.structureSlot != null) {
                left.add("  structure: " + c.structureSlot + " (" + c.structureReason + ")");
            }
            if (c.bossSlot != null || c.mobEvent != null || c.bloodMoon) {
                StringBuilder ev = new StringBuilder(" ");
                if (c.bossSlot != null) {
                    ev.append(" boss: ").append(c.bossSource);
                }
                if (c.mobEvent != null) {
                    ev.append(" event: ").append(c.mobEvent);
                }
                if (c.bloodMoon) {
                    ev.append(" blood moon");
                }
                left.add(ev.toString());
            }
        }
        if (!"running".equals(engine.getStatus())) {
            left.add("  " + engine.getStatus());
        }
        for (VoiceInfo v : engine.getVoices()) {
            left.add(String.format("  %s %s  %s/%s  vol %.2f",
                    v.target > 0f ? ">" : "-", v.trackKey,
                    VoiceInfo.formatTime(v.positionFrames), VoiceInfo.formatTime(v.totalFrames), v.volume));
        }
    }

    /** Max characters per F3 line before wrapping, so long reasons stay on screen. */
    private static final int WRAP = 90;

    /** Adds text after a prefix, wrapped at spaces, with continuation lines indented under the text. */
    static void addWrapped(List<String> out, String prefix, String text) {
        String indent = new String(new char[prefix.length() + 2]).replace('\0', ' ');
        String lead = prefix;
        while (lead.length() + text.length() > WRAP) {
            int cut = text.lastIndexOf(' ', WRAP - lead.length());
            if (cut <= 0) {
                break;
            }
            out.add(lead + text.substring(0, cut));
            text = text.substring(cut + 1);
            lead = indent;
        }
        out.add(lead + text);
    }
}
