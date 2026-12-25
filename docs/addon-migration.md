# Turning the voice fork into an Ars Nouveau add-on

What has to change for the voice features to ship as a separate mod that depends on Ars Nouveau, instead of as a modified copy of it.

This comes from comparing the fork's 14 commits (up to `dcf23af3f`) with upstream at `9313ac7b0` and with the [example add-on](https://github.com/baileyholl/Ars-Nouveau-Example-Addon), branch `1.21.1`. Nothing here has been built or tested yet.

## Summary

- Most of the code can move over nearly as it is.
- Normal voice casting needs no mixins.
- Grand spells need a mixin for the augment limits, and the spell book needs at least one more. These are the parts most likely to break when Ars Nouveau updates.
- An add-on repository would hold only the fork's own code, and players would install it next to the normal Ars Nouveau jar.

## 1. Project setup

- [ ] Start from the example add-on's `1.21.1` branch.
- [ ] Choose a mod ID and package to replace `an_addon` and `com.example.an_addon`.
- [ ] Set `ars_version` to a 5.14.0 build, the version the fork is based on. The latest on the BlameJared Maven on 24 December 2026 was `5.14.0.1473`. The example uses 5.11.5.
- [ ] Raise the `ars_nouveau` version range in `neoforge.mods.toml` to match. The example accepts 5.4 and later.
- [ ] Bundle `io.github.givimad:whisper-jni:1.7.1` with `jarJar`. The fork shades it with `shadowJar`, which the example does not set up. Do not relocate it, because its native code looks up classes by name.
- [ ] Check early that the native libraries load in a real game when bundled this way.
- [ ] Copy the JUnit and Gson test dependencies and the `useJUnitPlatform()` block from the fork's `build.gradle`.
- [ ] Choose a license for the add-on's own code, and set it in `neoforge.mods.toml`.

## 2. Code that moves with small edits

| Code | What changes |
|---|---|
| `client/voice/` | Package, mod ID, config and key binding references |
| `common/spell/incantation/` | Package and config references. Keep it free of Minecraft dependencies except in `GrandSpells` |
| `PacketSpeakIncantation` | Its ID, and registration through the add-on's own payload handler. It can still extend `PacketQuickCast` |
| `EffectFierySwamp`, `FierySwampEvent` | The glyph's ID, and registration with `GlyphRegistry.registerSpell` |
| `GrandExplosionEvent` | Package. It uses Ars Nouveau's `ITimedEvent` and `EventQueue` |
| `SpellGlyphsScreen` | Package, and access to spell book members (see section 4) |
| `verses.json` | Moves to `assets/<mod id>/incantations/`, and `VerseLibrary` must load it from there |
| Unit tests | Package. The glyph coverage test must also include Fiery Swamp, which will no longer be in `GlyphLib` |

## 3. Things the add-on must register itself

The fork added lines to Ars Nouveau's own classes for these.

- [ ] **Key binding:** `INCANTATION` (B), from `ModKeyBindings`.
- [ ] **Overlay:** `IncantationOverlay`, from `ClientHandler`.
- [ ] **Packet:** `PacketSpeakIncantation`, from `Networking`.
- [ ] **Client config:** the four `incantations` settings, from `Config`.
- [ ] **Server config:** the eleven `incantations` settings, from `ServerConfig`.
- [ ] **Command:** `GrandVoiceCommand`, which registers itself and only needs its package and mod ID changed.
- [ ] **Text:** the incantation, spell glyph, key binding and Fiery Swamp strings, from `LangDatagen` and `en_us.json`.
- [ ] **Fiery Swamp:** recipe, item model, texture, EMI default recipe entry and documentation page. The example shows the recipe and documentation parts.

## 4. Edits to Ars Nouveau that need replacing

| Current edit | In an add-on | Mixin? |
|---|---|---|
| `SpellResolver.canCast` refuses grand spells that are not spoken, unless `grandSpellsRequireVoice` is off | Cancel `SpellCastEvent` | No |
| `SpellResolver.canCast` lifts the augment limits for a player's unspoken grand spell when that setting is off | Part of the augment limit mixin below, which must then know who is casting | **Yes** |
| `SpellResolver` limits the mana cost of a player's grand spell to a full bar | Lower `currentCost` in `SpellCostCalcEvent.Pre` and `.Post`, with the lowest listener priority | No |
| `EffectExplosion` starts a `GrandExplosionEvent` above a certain intensity | Cancel `EffectResolveEvent.Pre` for that glyph and run the add-on's explosion. The spell's other effects still run | No |
| `ANExplosion.hurtEntities` was split out of `explode` | Pass a damage calculator that spares all blocks, or use a subclass | No |
| `ActionAugmentationPolicyValidator` lifts augment limits | Mixin, keeping the difference between writing a spell and casting one | **Yes** |
| `GuiSpellBook.getExtraGlyphSlots` allows up to 100 glyphs | Mixin on that method | **Yes** |
| "Grand spell" and "All glyphs" buttons in `GuiSpellBook` | Add them with NeoForge's `ScreenEvent.Init.Post` and update them from a screen event | No |
| `GuiSpellBook` keeps an unsaved spell name and scrolls to the next free slot | Small mixin, or leave these out at first | **Yes** |
| `SpellGlyphsScreen` reads the spell book's spell, slots and validator | Many of these are public. Use an accessor mixin or access transformer for the rest | Perhaps |

### Details to watch

- `SpellCastEvent` is posted after validation and the mana check. A grand spell cast without speaking may therefore show Ars Nouveau's augment limit or mana message instead of "you must speak this spell".
- Caster tomes must stay exempt from the speaking rule.
- `GrandSpells.chant` must still lift the limits only for the cast that runs inside it.
- Canceling `EffectResolveEvent.Pre` also skips `EffectResolveEvent.Post` and the block and entity resolve listeners for that explosion.
- The server must keep checking the length and repetitiveness of the transcript itself.

### Avoiding the two limit mixins

The author could be asked for official hooks for the augment limit and the number of glyph slots. The add-on would then need mixins only for the spell book conveniences.

## 5. Keeping players' data

- [ ] Keep the names `ars_nouveau-incantations.json` and `ars_nouveau-grand-incantations.json` in `config`, or copy the old files on first start. Never overwrite either.
- [ ] Keep looking for the speech model in `ars_nouveau/voice` in the game folder, or players must download it again.
- [ ] `ars_nouveau:glyph_fiery_swamp` gets a new ID. Existing spells and items that use it need a registry alias or have to be remade. Check whether an alias also covers glyphs in saved spells.
- [ ] Changed `incantations` settings must be moved to the new config files by hand.
- [ ] Keep verses and glyph keys unchanged, so that existing grand spells keep the words players have learned.

## 6. Suggested order

1. **Project setup and normal voice casting.** No mixins. Shows early whether `whisper-jni` works in an add-on.
2. **Fiery Swamp.** Independent of the rest.
3. **Grand spell rules.** Packet, events, the augment limit mixin and giant explosions.
4. **Spell book.** Glyph slots, buttons, incantation editor and the "All glyphs" screen.
5. **Moving existing players over.** Test on a copy of a world, never on the real saves.

After each stage, run the unit tests and then try it in a running game with the unmodified Ars Nouveau jar. Test on a dedicated server too, as the fork has not been tested in multiplayer.

## 7. Before publishing

- `license.txt` reserves all rights to Ars Nouveau's code and assets. Its README encourages add-on authors to reuse the assets and to get in touch on Discord.
- Write new code instead of copying Ars Nouveau's methods into the add-on, for example for explosions.
- Check where `fiery_swamp.png` came from, and whether it is based on an Ars Nouveau texture.
