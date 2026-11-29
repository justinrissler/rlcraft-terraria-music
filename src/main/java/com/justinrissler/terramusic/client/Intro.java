package com.justinrissler.terramusic.client;

/**
 * The Journey Begins, played once when you first join a brand-new world. Pure (times are passed in, in
 * milliseconds), for testing.
 *
 * <ol>
 *   <li>On joining, the title music keeps playing for {@link #DECIDE_MS} while the server sends the world's
 *   real age (the client world starts at 0 until the first time update arrives).</li>
 *   <li>Then, if the world is younger than {@link #NEW_WORLD_TICKS} and the intro hasn't played there
 *   before, it plays.</li>
 *   <li>It ends near the end of the track (so the crossfade finishes as the track does), when something
 *   more important takes over (a boss), or if the track never starts (missing file).</li>
 * </ol>
 */
public final class Intro {

    static final long DECIDE_MS = 2000;
    /** Worlds younger than this (2 minutes of game time) count as new. */
    static final long NEW_WORLD_TICKS = 2400;
    static final long START_TIMEOUT_MS = 15000;
    /** Give up waiting for the world's age after this long (no intro then). */
    static final long AGE_TIMEOUT_MS = 10000;

    enum State { NONE, DECIDING, PLAYING, DONE }

    private State state = State.NONE;
    private long since;
    private boolean started;
    private long lastPosition;

    /** Joined a world or server (not a dimension change). */
    public void joined(long nowMs) {
        state = State.DECIDING;
        since = nowMs;
        started = false;
        lastPosition = 0;
    }

    public void left() {
        state = State.NONE;
    }

    /** Still waiting for the world's age after joining. */
    public boolean deciding(long nowMs) {
        return state == State.DECIDING && nowMs - since < DECIDE_MS;
    }

    /** True once {@link #deciding} is over and {@link #decide} hasn't been called yet. */
    public boolean readyToDecide(long nowMs) {
        return state == State.DECIDING && nowMs - since >= DECIDE_MS;
    }

    /** Waited {@link #AGE_TIMEOUT_MS} without learning the world's age. */
    public boolean waitedTooLong(long nowMs) {
        return state == State.DECIDING && nowMs - since >= AGE_TIMEOUT_MS;
    }

    /** @return true if the intro starts now (the caller records that it played in this world) */
    public boolean decide(long nowMs, long worldAgeTicks, boolean playedHereBefore) {
        if (state != State.DECIDING) {
            return false;
        }
        boolean play = worldAgeTicks < NEW_WORLD_TICKS && !playedHereBefore;
        state = play ? State.PLAYING : State.DONE;
        since = nowMs;
        return play;
    }

    public boolean playing() {
        return state == State.PLAYING;
    }

    /**
     * Follows the intro voice once it's playing.
     *
     * @param available    the intro slot has a track
     * @param voiceActive  the intro's voice is the one fading in / playing
     * @param position     its position, in frames
     * @param total        the track's length in frames (or below 0 if unknown)
     * @param fadeFrames   the crossfade length in frames
     */
    public void progress(long nowMs, boolean available, boolean voiceActive, long position, long total, long fadeFrames) {
        if (state != State.PLAYING) {
            return;
        }
        if (!available) {
            state = State.DONE;
        } else if (voiceActive) {
            // ends just before the track does; or if it started over (track length unknown)
            if ((total > 0 && position >= total - fadeFrames) || (started && position < lastPosition)) {
                state = State.DONE;
            }
            started = true;
            lastPosition = position;
        } else if (started || nowMs - since > START_TIMEOUT_MS) {
            state = State.DONE; // interrupted (e.g. a boss), or it never started
        }
    }

    State state() {
        return state;
    }
}
