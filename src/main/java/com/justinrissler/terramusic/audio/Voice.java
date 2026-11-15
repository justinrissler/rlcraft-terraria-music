package com.justinrissler.terramusic.audio;

import com.justinrissler.terramusic.tracks.Playlist;
import com.justinrissler.terramusic.tracks.Track;

import java.io.IOException;

/**
 * One playlist playing in the mixer, with its own volume that ramps towards a target (0 or 1).
 * Used only on the audio thread.
 */
final class Voice {

    final String id;
    final Playlist playlist;
    Track track;
    private OggVorbisStream stream;
    long position;
    float volume;
    float target;

    Voice(Playlist playlist) {
        this.id = playlist.id;
        this.playlist = playlist;
    }

    /** Switches this voice to {@code next}, starting from the beginning. */
    void open(Track next) throws IOException {
        closeStream();
        track = next;
        position = 0;
        stream = new OggVorbisStream(next.file);
    }

    /** Decodes into {@code buf}; returns frames read (fewer than asked means the track ended). */
    int read(float[] buf, int offsetFrames, int frames) throws IOException {
        if (stream == null) {
            return 0;
        }
        int n = stream.read(buf, offsetFrames, frames);
        position += n;
        return n;
    }

    /**
     * Multiplies {@code frames} stereo frames of {@code buf} by this voice's volume, moving the volume
     * towards {@link #target} by {@code step} per frame, and adds the result into {@code mix}.
     */
    void mixInto(float[] buf, float[] mix, int frames, float step) {
        float v = volume;
        float t = target;
        for (int i = 0, s = 0; i < frames; i++, s += 2) {
            if (v < t) {
                v = Math.min(t, v + step);
            } else if (v > t) {
                v = Math.max(t, v - step);
            }
            mix[s] += buf[s] * v;
            mix[s + 1] += buf[s + 1] * v;
        }
        volume = v;
    }

    /** True once the voice has faded to silence and isn't wanted. */
    boolean isSilent() {
        return volume <= 0f && target <= 0f;
    }

    void closeStream() {
        if (stream != null) {
            stream.close();
            stream = null;
        }
    }

    VoiceInfo info() {
        return new VoiceInfo(id, track == null ? "?" : track.key, position,
                track == null ? -1 : track.totalFrames, volume, target);
    }
}
