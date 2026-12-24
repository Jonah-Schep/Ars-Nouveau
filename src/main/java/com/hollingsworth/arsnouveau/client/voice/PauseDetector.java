package com.hollingsworth.arsnouveau.client.voice;

/**
 * Notices when someone stops talking, from the loudness of short blocks of sound. Loudness is judged against the
 * speech itself and the quietest block so far, as microphones and rooms differ. In steady loud noise it may never
 * report a pause.
 */
final class PauseDetector {
    private static final double MIN_LOUDNESS = 0.004;
    /** Speech this much quieter than its loudest part counts as a pause. */
    private static final double QUIET_FRACTION = 0.1;
    private static final double MAX_QUIET_FRACTION = 0.3;
    /** Shorter sounds, such as the click of the key, are not speech. */
    private static final int MIN_SPEECH_MS = 100;

    private double loudest;
    /** Used instead of the loudest, so that a single click does not make speech seem quiet. */
    private double secondLoudest;
    private double quietest = Double.MAX_VALUE;
    private int speechMs;
    private int quietMs;

    void hear(double loudness, int milliseconds) {
        if (loudness > loudest) {
            secondLoudest = loudest;
            loudest = loudness;
        } else {
            secondLoudest = Math.max(secondLoudest, loudness);
        }
        quietest = Math.min(quietest, loudness);

        double noise = Math.min(quietest * 2, secondLoudest * MAX_QUIET_FRACTION);
        if (loudness > Math.max(MIN_LOUDNESS, Math.max(noise, secondLoudest * QUIET_FRACTION))) {
            speechMs += milliseconds;
            quietMs = 0;
        } else {
            quietMs += milliseconds;
        }
    }

    /** How long it has been quiet since something was said, or 0 if nothing was said yet. */
    int pauseMs() {
        return speechMs >= MIN_SPEECH_MS ? quietMs : 0;
    }
}
