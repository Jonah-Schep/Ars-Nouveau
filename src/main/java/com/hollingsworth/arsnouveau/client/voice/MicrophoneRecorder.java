package com.hollingsworth.arsnouveau.client.voice;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Records the system's default microphone. The microphone is only open while recording.
 */
public class MicrophoneRecorder {
    private static final int BYTES_PER_SAMPLE = 2;
    private static final AudioFormat FORMAT = new AudioFormat(SpeechEngine.SAMPLE_RATE, 16, 1, true, false);

    private static final int BLOCK_MS = 50;
    // Sound that arrives while a pause is being handled waits here
    private static final int BUFFER_SECONDS = 10;
    /** How much longer than a normal pause a long one is. */
    private static final int LONG_PAUSE_EXTRA_MS = 400;

    // Below this a clip is treated as silence. A microphone blocked by the OS records exact zeroes.
    private static final double SILENCE_LOUDNESS = 0.004;

    private volatile boolean recording;

    public interface PauseListener {
        /**
         * Called when the speaker pauses, and again if they stay quiet for longer.
         *
         * @param samples everything recorded so far
         * @return true to end the recording
         */
        boolean onPause(float[] samples, boolean isLong) throws IOException;
    }

    /**
     * Blocks until {@link #stop()} is called, the time limit is reached or the listener ends the recording.
     *
     * @param pauseMs how long a pause must be for the listener to be called, or 0 to never call it
     */
    public float[] record(int maxSeconds, int pauseMs, PauseListener listener) throws LineUnavailableException, IOException {
        int maxBytes = SpeechEngine.SAMPLE_RATE * BYTES_PER_SAMPLE * maxSeconds;
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        try (TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT)) {
            line.open(FORMAT, SpeechEngine.SAMPLE_RATE * BYTES_PER_SAMPLE * BUFFER_SECONDS);
            line.start();
            byte[] buffer = new byte[SpeechEngine.SAMPLE_RATE * BYTES_PER_SAMPLE * BLOCK_MS / 1000];
            PauseDetector detector = new PauseDetector();
            int previousPause = 0;
            while (recording && audio.size() < maxBytes) {
                int length = line.read(buffer, 0, buffer.length);
                audio.write(buffer, 0, length);
                if (pauseMs == 0) {
                    continue;
                }
                detector.hear(peakLoudness(toSamples(Arrays.copyOf(buffer, length))), BLOCK_MS);
                int pause = detector.pauseMs();
                boolean isLong = reached(pauseMs + LONG_PAUSE_EXTRA_MS, previousPause, pause);
                if ((isLong || reached(pauseMs, previousPause, pause)) && listener.onPause(toSamples(audio.toByteArray()), isLong)) {
                    break;
                }
                previousPause = pause;
            }
        } finally {
            recording = false;
        }
        return toSamples(audio.toByteArray());
    }

    private static boolean reached(int target, int before, int now) {
        return before < target && now >= target;
    }

    /** Must be called before {@link #record}, so that a quick key release is not missed. */
    public void prepare() {
        recording = true;
    }

    public void stop() {
        recording = false;
    }

    private static float[] toSamples(byte[] pcm) {
        float[] samples = new float[pcm.length / BYTES_PER_SAMPLE];
        for (int i = 0; i < samples.length; i++) {
            samples[i] = (short) ((pcm[2 * i] & 0xFF) | (pcm[2 * i + 1] << 8)) / 32768f;
        }
        return samples;
    }

    public static boolean isSilent(float[] samples) {
        return peakLoudness(samples) < SILENCE_LOUDNESS;
    }

    /** Loudest 50 ms of the clip, from 0 to 1. */
    public static double peakLoudness(float[] samples) {
        int window = SpeechEngine.SAMPLE_RATE / 20;
        double loudest = 0;
        for (int start = 0; start < samples.length; start += window) {
            int end = Math.min(start + window, samples.length);
            double sum = 0;
            for (int i = start; i < end; i++) {
                sum += samples[i] * samples[i];
            }
            loudest = Math.max(loudest, Math.sqrt(sum / (end - start)));
        }
        return loudest;
    }
}
