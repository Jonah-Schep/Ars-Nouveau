package com.hollingsworth.arsnouveau.client.voice;

import io.github.givimad.whisperjni.WhisperContext;
import io.github.givimad.whisperjni.WhisperFullParams;
import io.github.givimad.whisperjni.WhisperJNI;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * Runs a Whisper model locally through whisper.cpp. No audio leaves the machine.
 */
public class WhisperEngine implements SpeechEngine {
    private static final Logger LOGGER = LogManager.getLogger();
    // Whisper is unreliable on clips shorter than about a second, so short words are padded with silence.
    private static final int MIN_SAMPLES = SAMPLE_RATE * 3 / 2;
    // Whisper works through audio in windows of this length. Longer clips need timestamps to move between windows.
    private static final int WINDOW_SAMPLES = SAMPLE_RATE * 30;
    // Whisper only keeps the last 224 tokens of a prompt.
    private static final int MAX_PROMPT_CHARS = 600;

    private final WhisperJNI whisper;
    private final WhisperContext context;

    public WhisperEngine(Path model) throws IOException {
        WhisperJNI.loadLibrary();
        WhisperJNI.setLibraryLogger(null);
        whisper = new WhisperJNI();
        context = whisper.init(model);
        if (context == null) {
            throw new IOException("Whisper could not load the model at " + model);
        }
    }

    @Override
    public String transcribe(float[] samples, List<String> expectedPhrases) throws IOException {
        float[] audio = samples.length < MIN_SAMPLES ? Arrays.copyOf(samples, MIN_SAMPLES) : samples;

        WhisperFullParams params = new WhisperFullParams();
        params.language = "en";
        params.nThreads = Math.clamp(Runtime.getRuntime().availableProcessors() / 2, 1, 4);
        params.noTimestamps = audio.length <= WINDOW_SAMPLES;
        params.singleSegment = audio.length <= WINDOW_SAMPLES;
        params.printProgress = false;
        params.printTimestamps = false;
        params.suppressNonSpeechTokens = true;
        params.initialPrompt = buildPrompt(expectedPhrases);

        long start = System.nanoTime();
        int result = whisper.full(context, params, audio, audio.length);
        if (result != 0) {
            throw new IOException("Whisper failed with code " + result);
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < whisper.fullNSegments(context); i++) {
            text.append(whisper.fullGetSegmentText(context, i));
        }
        LOGGER.debug("Heard \"{}\" in {} ms", text, (System.nanoTime() - start) / 1_000_000);
        return text.toString().trim();
    }

    static String buildPrompt(List<String> phrases) {
        StringBuilder prompt = new StringBuilder();
        for (String phrase : phrases) {
            if (prompt.length() + phrase.length() > MAX_PROMPT_CHARS) {
                break;
            }
            prompt.append(phrase).append(". ");
        }
        return prompt.isEmpty() ? null : prompt.toString().trim();
    }

    @Override
    public void close() {
        context.close();
    }
}
