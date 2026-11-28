package com.coffeeshop.coffeeshopmanagement.util;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Plays the sounds of {@link AlertSounds} (TODO 5.47). A sound is an extra: it never blocks the screen and never raises an error, so a
 * till with no speaker or a missing audio device just stays quiet (the problem is logged once).
 *
 * <p>It uses {@code javax.sound.sampled} from the JDK's own {@code java.desktop} module (the two files are plain 16-bit PCM WAV), so the
 * program needs no JavaFX media module and no media libraries in the install. A {@code Clip} reads straight from the resource stream, which
 * also works inside a jlink image. Loading and playing happen on a short-lived background thread, so the screen does not wait even for the
 * first sound.
 */
public final class AlertPlayer {

    private static final Logger LOGGER = Logger.getLogger(AlertPlayer.class.getName());
    private static final Map<AlertSounds.Cue, Clip> CLIPS = new EnumMap<>(AlertSounds.Cue.class);
    private static boolean givenUp;

    private AlertPlayer() {
    }

    /** Plays {@code cue} when sounds are on for this computer; does nothing otherwise. Returns at once. */
    public static void play(AlertSounds.Cue cue) {
        if (cue == null || !AlertSounds.isOn()) return;
        start(cue);
    }

    /** Plays {@code cue} whatever the switch says (the "Try it" button of Settings, so the owner can check the speaker). */
    public static void preview(AlertSounds.Cue cue) {
        if (cue != null) start(cue);
    }

    private static void start(AlertSounds.Cue cue) {
        Thread thread = new Thread(() -> playNow(cue), "lunavera-alert-sound");
        thread.setDaemon(true);
        thread.start();
    }

    private static void playNow(AlertSounds.Cue cue) {
        try {
            synchronized (CLIPS) {
                if (givenUp) return;
                Clip clip = CLIPS.get(cue);
                if (clip == null) {
                    clip = load(cue.resource());
                    CLIPS.put(cue, clip);
                }
                clip.stop();
                clip.setFramePosition(0);
                clip.start();
            }
        } catch (Throwable problem) { // a sound must never reach the cashier as an error (no speaker, no audio device, headless)
            synchronized (CLIPS) {
                givenUp = true;
            }
            LOGGER.log(Level.WARNING, "The alert sounds are switched off for this run: " + problem, problem);
        }
    }

    private static Clip load(String resource) throws Exception {
        try (InputStream in = AlertPlayer.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException("Sound file missing: " + resource);
            try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(in))) {
                Clip clip = AudioSystem.getClip();
                clip.open(audio);
                return clip;
            }
        }
    }
}
