package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandExhaustion;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.common.spell.incantation.RhymeStyle;
import com.hollingsworth.arsnouveau.setup.config.Config;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Lets a player read and rewrite the incantation of a grand spell.
 */
public class GrandIncantationScreen extends Screen {
    private static final int MARGIN = 20;
    private static final int MAX_WIDTH = 400;
    private static final int CHARACTER_LIMIT = 16_000;
    private static final int BUTTON_GAP = 5;

    private final Screen parent;
    private final List<AbstractSpellPart> recipe;
    private final String spellName;
    private final int requiredWords;
    private final int exhaustionSeconds;

    private String text;
    /** Which of the many possible generated texts to show. */
    private long variation;
    private Component status = Component.empty();
    private MultiLineEditBox editor;
    private Button saveButton;

    public GrandIncantationScreen(Screen parent, List<AbstractSpellPart> recipe, String spellName, int requiredWords, int exhaustionSeconds) {
        super(Component.translatable("ars_nouveau.incantation.editor_title", spellName));
        this.parent = parent;
        this.recipe = List.copyOf(recipe);
        this.spellName = spellName;
        this.requiredWords = requiredWords;
        this.exhaustionSeconds = exhaustionSeconds;
        this.text = GrandIncantations.text(this.recipe, spellName, requiredWords);
    }

    @Override
    protected void init() {
        int boxWidth = Math.min(MAX_WIDTH, width - 2 * MARGIN);
        int left = (width - boxWidth) / 2;
        editor = addRenderableWidget(new MultiLineEditBox(font, left, 36, boxWidth, height - 90, Component.empty(), title));
        editor.setCharacterLimit(CHARACTER_LIMIT);

        int buttonWidth = (boxWidth - 3 * BUTTON_GAP) / 4;
        int buttonTop = height - 34;
        saveButton = addRenderableWidget(Button.builder(Component.translatable("ars_nouveau.incantation.editor_save"), b -> save(text))
                .bounds(left, buttonTop, buttonWidth, 20).build());
        Button reset = addRenderableWidget(Button.builder(Component.translatable("ars_nouveau.incantation.editor_reset"), b -> {
            variation = ThreadLocalRandom.current().nextLong();
            showWritten();
        }).bounds(left + buttonWidth + BUTTON_GAP, buttonTop, buttonWidth, 20).build());
        reset.active = ServerConfig.ALLOW_PLAYER_INCANTATIONS.get();
        addRenderableWidget(CycleButton.<RhymeStyle>builder(style -> Component.translatable(style.translationKey()))
                .withValues(RhymeStyle.values())
                .withInitialValue(Config.INCANTATION_RHYMES.get())
                .create(left + 2 * (buttonWidth + BUTTON_GAP), buttonTop, buttonWidth, 20,
                        Component.translatable("ars_nouveau.incantation.rhymes"), (button, style) -> setRhymes(style)));
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + 3 * (buttonWidth + BUTTON_GAP), buttonTop, buttonWidth, 20).build());

        editor.setValueListener(this::onTextChanged);
        show(text);
    }

    private void show(String value) {
        editor.setValue(value);
        editor.mouseScrolled(0, 0, 0, CHARACTER_LIMIT); // Start at the top, as setting the text jumps to its end
        onTextChanged(value);
    }

    private void showWritten() {
        show(GrandIncantations.written(recipe, spellName, requiredWords, variation));
    }

    private void setRhymes(RhymeStyle style) {
        // Words the player wrote or changed are left alone
        boolean generated = text.equals(GrandIncantations.written(recipe, spellName, requiredWords, variation));
        Config.INCANTATION_RHYMES.set(style);
        Config.INCANTATION_RHYMES.save();
        if (generated) {
            showWritten();
        }
    }

    private void onTextChanged(String value) {
        text = value;
        int words = IncantationText.countWords(value);
        boolean repetitive = IncantationText.isRepetitive(value);
        boolean allowed = ServerConfig.ALLOW_PLAYER_INCANTATIONS.get();
        boolean valid = allowed && words >= requiredWords && !repetitive;
        saveButton.active = valid;
        String key = !allowed ? "editor_locked" : repetitive ? "editor_repetitive" : "editor_words";
        status = Component.translatable("ars_nouveau.incantation." + key, words, requiredWords)
                .withStyle(valid ? ChatFormatting.GREEN : ChatFormatting.RED);
        if (exhaustionSeconds > 0) {
            status = status.copy().append(Component.translatable("ars_nouveau.incantation.editor_exhaustion", GrandExhaustion.formatSeconds(exhaustionSeconds))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private void save(String value) {
        try {
            boolean unchanged = value.trim().equals(GrandIncantations.written(recipe, spellName, requiredWords, 0));
            GrandIncantations.set(spellName, unchanged ? null : value);
            onClose();
        } catch (IOException e) {
            LogManager.getLogger().error("Could not save the incantation", e);
            status = Component.translatable("ars_nouveau.incantation.save_failed", e.getMessage()).withStyle(ChatFormatting.RED);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
        graphics.drawCenteredString(font, status, width / 2, 23, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }
}
