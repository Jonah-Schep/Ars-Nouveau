package com.hollingsworth.arsnouveau.client.voice;

import java.io.IOException;
import java.util.List;

/**
 * Turns recorded speech into text. Implementations are only called from the voice worker thread.
 */
public interface SpeechEngine extends AutoCloseable {
    int SAMPLE_RATE = 16_000;

    /**
     * @param samples         mono audio at {@link #SAMPLE_RATE}, in the range -1 to 1
     * @param expectedPhrases phrases the speaker is likely to say, used to bias recognition of invented words
     */
    String transcribe(float[] samples, List<String> expectedPhrases) throws IOException;

    @Override
    void close();
}
