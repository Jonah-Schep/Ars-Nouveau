package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.util.List;

/**
 * Lets a player read and rewrite the incantation of a grand spell.
 */
public class GrandIncantationScreen extends Screen {
    private static final int MARGIN = 20;
    private static final int MAX_WIDTH = 400;
    private static final int CHARACTER_LIMIT = 16_000;

    private final Screen parent;
    private final List<AbstractSpellPart> recipe;
    private final String spellName;
    private final int requiredWords;

    private String text;
    private Component status = Component.empty();
    private MultiLineEditBox editor;
    private Button saveButton;

    public GrandIncantationScreen(Screen parent, List<AbstractSpellPart> recipe, String spellName, int requiredWords) {
        super(Component.translatable("ars_nouveau.incantation.editor_title", spellName));
        this.parent = parent;
        this.recipe = List.copyOf(recipe);
        this.spellName = spellName;
        this.requiredWords = requiredWords;
        this.text = GrandIncantations.text(this.recipe, spellName, requiredWords);
    }

    @Override
    protected void init() {
        int boxWidth = Math.min(MAX_WIDTH, width - 2 * MARGIN);
        int left = (width - boxWidth) / 2;
        editor = addRenderableWidget(new MultiLineEditBox(font, left, 36, boxWidth, height - 90, Component.empty(), title));
        editor.setCharacterLimit(CHARACTER_LIMIT);

        int buttonWidth = (boxWidth - 10) / 3;
        int buttonTop = height - 34;
        saveButton = addRenderableWidget(Button.builder(Component.translatable("ars_nouveau.incantation.editor_save"), b -> save(text))
                .bounds(left, buttonTop, buttonWidth, 20).build());
        Button reset = addRenderableWidget(Button.builder(Component.translatable("ars_nouveau.incantation.editor_reset"), b -> {
            editor.setValue(GrandIncantations.written(recipe, requiredWords));
        }).bounds(left + buttonWidth + 5, buttonTop, buttonWidth, 20).build());
        reset.active = ServerConfig.ALLOW_PLAYER_INCANTATIONS.get();
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
                .bounds(left + 2 * (buttonWidth + 5), buttonTop, buttonWidth, 20).build());

        editor.setValueListener(this::onTextChanged);
        editor.setValue(text);
        editor.mouseScrolled(0, 0, 0, CHARACTER_LIMIT); // Start at the top, as setting the text jumps to its end
        onTextChanged(text);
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
    }

    private void save(String value) {
        try {
            boolean unchanged = value.trim().equals(GrandIncantations.written(recipe, requiredWords));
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
