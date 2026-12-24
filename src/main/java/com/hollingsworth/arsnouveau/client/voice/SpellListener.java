package com.hollingsworth.arsnouveau.client.voice;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Looks for the phrase of a normal spell each time the player pauses, and once more when the recording ends.
 */
final class SpellListener implements MicrophoneRecorder.PauseListener {
    /** The incantation is null if nothing matched. */
    record Heard(String text, @Nullable Incantation incantation) {
    }

    private final Supplier<SpeechEngine> engine;
    private final List<Incantation> incantations;
    private final double threshold;
    /** Where the last pause without a cast was. What follows may be a new try at the same phrase. */
    private int lastPause;
    private @Nullable Incantation beforePause;
    private boolean ended;

    SpellListener(Supplier<SpeechEngine> engine, List<Incantation> incantations, double threshold) {
        this.engine = engine;
        this.incantations = incantations;
        this.threshold = threshold;
    }

    @Override
    public boolean onPause(float[] samples, boolean isLong) throws IOException {
        // A long pause is also a second chance, as a little more sound can be enough to recognize a name
        if (!isLong || beforePause == null) {
            beforePause = recognize(samples).incantation();
            lastPause = samples.length;
        }
        ended = beforePause != null && (isLong || !IncantationMatcher.mayContinue(beforePause, incantations));
        return ended;
    }

    /** What was said, once the recording is over. */
    Heard finish(float[] samples) throws IOException {
        return ended ? new Heard(beforePause.phrase(), beforePause) : recognize(samples);
    }

    private Heard recognize(float[] samples) throws IOException {
        Heard whole = transcribe(samples);
        if (whole.incantation() != null || lastPause == 0) {
            return whole;
        }
        float[] latest = Arrays.copyOfRange(samples, lastPause, samples.length);
        return MicrophoneRecorder.isSilent(latest) ? whole : transcribe(latest);
    }

    private Heard transcribe(float[] samples) throws IOException {
        SpeechEngine speech = engine.get();
        String text = speech.transcribe(samples, incantations.stream().map(Incantation::phrase).toList());
        Optional<IncantationMatcher.Match> match = IncantationMatcher.findBest(text, incantations, threshold);
        if (match.isPresent() && !IncantationMatcher.isCorroborated(match.get(), speech.transcribe(samples, List.of()))) {
            match = Optional.empty();
        }
        return new Heard(text, match.map(IncantationMatcher.Match::incantation).orElse(null));
    }
}
