# Ars Nouveau voice fork

A fork of Ars Nouveau (Minecraft 1.21.1, NeoForge, Java 21) that adds voice-cast spells. Most of the code is upstream's; the fork's own code is listed below.

**This project will become an add-on for Ars Nouveau**: a separate mod that players install next to the normal Ars Nouveau jar. For now it is still a fork, and the move has not started here. See "Becoming an add-on" below.

- `origin` is Jonah-Schep/Ars-Nouveau, where pull requests go, into `main`. `upstream` is baileyholl/Ars-Nouveau; never push or open pull requests there.
- The author allows forking and changing the source on GitHub, where this repository is public. Do not put the fork's jar on CurseForge, Modrinth or similar sites.

## Becoming an add-on

`docs/addon-migration.md` is the plan: what moves, what replaces each edit to Ars Nouveau, and in which order. It is based on the [example add-on](https://github.com/baileyholl/Ars-Nouveau-Example-Addon). Do not start the move unless asked.

Until then, write new code so that it is easy to move:

- Put it in the fork's own packages and files, not in upstream's classes.
- Prefer Ars Nouveau's API and events (such as `SpellCastEvent`, `SpellCostCalcEvent` and `EffectResolveEvent`) and NeoForge's events over editing upstream code.
- If upstream code must be edited, keep the edit small and add it to the table in the plan, with what would replace it in an add-on. A mixin is the last resort.
- Keep the names of players' files and the ids of glyphs, as the add-on has to read existing ones.

## Commands

- `./gradlew assemble test` builds `build/libs/ars_nouveau-1.21.1-<version>.jar` and runs the unit tests. Takes about 1.5 minutes.
- `./gradlew test --tests '*Incantation*'` runs only the incantation tests.
- `./gradlew runGameTestServer` runs the game tests, which include casting grand spells on a server. Takes about a minute.
- `./gradlew runClient` starts a development game.
- `./gradlew runData` regenerates `src/generated`. It rewrites many files, so check the diff.

English text is defined in `common/datagen/LangDatagen.java`, and `src/generated/resources/assets/ars_nouveau/lang/en_us.json` must match it. For a few new strings, editing both by hand is fine.

## Voice casting

Paths are under `src/main/java/com/hollingsworth/arsnouveau/`.

- `client/voice/`: recording, speech recognition, phrase matching, the overlay and the incantation editor. `VoiceCasting` is the entry point. The key is B by default.
- `common/spell/incantation/`: grand spell rules and the incantation generator. It has no Minecraft dependencies except in `GrandSpells`, so the unit tests can run without the game. Keep it that way.
- `common/network/PacketSpeakIncantation.java`: the server's side of casting a grand spell.
- Settings are in `setup/config/ServerConfig.java` (rules) and `setup/config/Config.java` (client preferences), both under `incantations`.

Speech is recognized on the player's computer by whisper-jni with the English `ggml-tiny.en` model, which players download with `/incantation download`. Incantations therefore have to be English words it can recognize. The model loads when the player joins a world.

A normal spell is cast once the player pauses (`pauseBeforeCast` in the client config) or lets go of the key. A pause without a match does not end the recording. If a grand spell is selected, only the key ends it.

### Grand spells

- A spell is grand if it has more than 10 glyphs (plus bonus slots) or goes over an augment's limit. It can only be cast by speaking its incantation.
- Required words are 12 + 3 for each glyph or augment over the limit, up to 100 glyphs. All of these are server settings.
- The client needs 70% of the text to be heard by default (`grandMatchThreshold` in the client config). The server checks the length and repetitiveness of the transcript itself; do not move that check to the client.
- A cast takes at most a full mana bar, and then leaves the caster with Spell Exhaustion (`GrandExhaustion`): 3 seconds for each glyph or augment over the limit, so 4.5 minutes for 100 glyphs. It stops mana regeneration, slows and weakens, and blocks further grand spells. Milk and Dispel do not cure it. Creative players are exempt.
- `GrandSpells.chant` lifts the normal limits, only for the cast that runs inside it. Normal spells must keep upstream's limits and behavior.
- Very large explosions are spread over several ticks by `GrandExplosionEvent` so that the server does not freeze.

### Incantation generator

- `IncantationComposer` puts together verses from `src/main/resources/assets/ars_nouveau/incantations/verses.json`. ` / ` separates the two lines of a rhyming couplet, and `{one|other}` is a choice between words that fit equally well.
- A new glyph needs a verse under `glyphs` and, if one suits it, a place in a theme's `glyphs` list. A test fails for any glyph in `GlyphLib` without a verse.
- Glyphs of Ars Elemental and Not Enough Glyphs have verses too, keyed by id without the namespace. `ADDON_GLYPHS` in the test lists them. Other mods' glyphs use the `unknown` verses. Ars Elemental's `aquatic_filter` keeps water creatures out and `not_aquatic_filter` lets only them in, and so on for its other filters.
- Verses must make sense for the glyph. Put violent verses about strength in `harsh`, which gentle spells such as Heal do not use.
- The same spell, name, rhyme style and variation must always give the same text, because players learn it and a cast checks it again. Changing verses changes the words of existing spells.
- Every grand incantation ends with the spell's name, including ones players wrote themselves.
- Players' own texts are in `config/ars_nouveau-grand-incantations.json`, and short phrases in `config/ars_nouveau-incantations.json`. Never overwrite either.

## Trying it in the real game

The installed copy is the CurseForge profile at `~/Documents/curseforge/minecraft/Instances/Ars Nouveau Voice`. Its mod file is `mods/ars_nouveau-voice-1.21.1-5.14.0.jar`.

- Install only when asked. First make sure the game is closed, then copy the old jar to the profile's `backups` folder and replace it. Keep only one Ars Nouveau jar in `mods`.
- The worlds in `saves` are real. Test in a copy, and back a world up before changing it.
- After changing casting, the editor or networking, test in a running game, as the unit tests do not cover those.
