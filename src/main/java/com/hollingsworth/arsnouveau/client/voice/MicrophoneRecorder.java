package com.hollingsworth.arsnouveau.client.voice;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;

/**
 * Records the system's default microphone. The microphone is only open while recording.
 */
public class MicrophoneRecorder {
    private static final int MAX_SECONDS = 20;
    private static final int BYTES_PER_SAMPLE = 2;
    private static final int MAX_BYTES = SpeechEngine.SAMPLE_RATE * BYTES_PER_SAMPLE * MAX_SECONDS;
    private static final AudioFormat FORMAT = new AudioFormat(SpeechEngine.SAMPLE_RATE, 16, 1, true, false);

    private volatile boolean recording;

    /** Blocks until {@link #stop()} is called or the time limit is reached. */
    public float[] record() throws LineUnavailableException {
        ByteArrayOutputStream audio = new ByteArrayOutputStream();
        try (TargetDataLine line = AudioSystem.getTargetDataLine(FORMAT)) {
            line.open(FORMAT);
            line.start();
            byte[] buffer = new byte[SpeechEngine.SAMPLE_RATE * BYTES_PER_SAMPLE / 20];
            while (recording && audio.size() < MAX_BYTES) {
                audio.write(buffer, 0, line.read(buffer, 0, buffer.length));
            }
        } finally {
            recording = false;
        }
        return toSamples(audio.toByteArray());
    }

    /** Must be called before {@link #record()}, so that a quick key release is not missed. */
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
