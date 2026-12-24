package com.hollingsworth.arsnouveau.client.voice;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PauseDetectorTest {
    private static final int BLOCK_MS = 50;

    private static int pauseAfter(double... blocks) {
        PauseDetector detector = new PauseDetector();
        for (double loudness : blocks) {
            detector.hear(loudness, BLOCK_MS);
        }
        return detector.pauseMs();
    }

    @Test
    void measuresQuietAfterSpeech() {
        assertEquals(150, pauseAfter(0.001, 0.1, 0.2, 0.15, 0.002, 0.001, 0.001));
    }

    @Test
    void worksWhenSpeechStartsAtOnce() {
        assertEquals(0, pauseAfter(0.1, 0.2, 0.15));
        assertEquals(100, pauseAfter(0.1, 0.2, 0.15, 0.001, 0.001));
    }

    @Test
    void silenceIsNotAPause() {
        assertEquals(0, pauseAfter(0.001, 0.002, 0.001, 0.001));
    }

    @Test
    void keyClickIsNotSpeech() {
        assertEquals(0, pauseAfter(0.3, 0.001, 0.001, 0.001, 0.001));
    }

    @Test
    void hearsSoftSpeechAfterAKeyClick() {
        assertEquals(0, pauseAfter(0.5, 0.001, 0.001, 0.03, 0.04, 0.03));
        assertEquals(100, pauseAfter(0.5, 0.001, 0.001, 0.03, 0.04, 0.03, 0.001, 0.001));
    }

    @Test
    void speakingAgainEndsThePause() {
        assertEquals(0, pauseAfter(0.1, 0.2, 0.001, 0.001, 0.1));
    }

    @Test
    void findsPausesInBackgroundNoise() {
        assertEquals(100, pauseAfter(0.02, 0.022, 0.15, 0.2, 0.15, 0.025, 0.021));
    }
}
