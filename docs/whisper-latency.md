# Whisper latency

How long voice casting takes to recognize speech, measured on 22 December 2026.

On an M2 Max, a spell name takes under 0.1 s and a 17-second incantation about 0.23 s, counted from when the player stops talking. The first cast after starting the game is slower, because that is when the model loads.

## Recognition time

Median of 8 runs per clip, for one recognition pass.

| Clip | Audio length | arm64, Java 21 | arm64, Java 11 | x86_64 (Rosetta), Java 21 |
|---|---|---|---|---|
| Spell name ("Fireball") | 0.7 s | 32–35 ms | 32 ms | 35 ms |
| Short phrase | 3.0 s | not measured | 61 ms | 69 ms |
| Grand incantation, about 50 words | 17.1 s | 228–231 ms | 227 ms | 264 ms |
| Long grand incantation, about 150 words | 50.8 s | not measured | 775 ms | 870 ms |

The game itself runs on arm64 Java 21. The first recognition after loading is slower for short clips: 64–82 ms for the spell name.

Spell names and short phrases normally take two passes, because the mod checks a match against a second transcript. Expect about 0.1 s in total. A grand incantation takes one pass.

## Loading time

The mod loads Whisper on the first voice cast after the game starts.

| Run | Time |
|---|---|
| Usual | 0.6–0.7 s |
| First run with each Java version | 4.4–5.2 s |

About 0.5 s of this is loading the native libraries. The cause of the slow first runs was not investigated.

## Setup

- Apple M2 Max, 12 cores
- whisper-jni 1.7.1 (whisper.cpp)
- Model `ggml-tiny.en`, 78 MB
- The mod's settings: English, 4 threads, clips shorter than 1.5 s padded with silence, timestamps only for clips over 30 s

## Limits of this test

- It ran outside the game, so Minecraft was not competing for the processor.
- The clips were made with the macOS `say` command, not recorded from a microphone.
- No phrase hints were given to Whisper. The mod does give hints on the first pass for spell names and short phrases.
- Only this Mac was measured. Slower computers will take longer.
