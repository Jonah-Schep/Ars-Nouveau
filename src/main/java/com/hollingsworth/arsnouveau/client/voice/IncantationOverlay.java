package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.client.registry.ModKeyBindings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Shows the words of a grand spell while the player is speaking them.
 */
public final class IncantationOverlay {
    private static final int MAX_WIDTH = 400;
    private static final int PADDING = 8;
    private static final int LINE_HEIGHT = 11;
    private static final float MIN_SCALE = 0.4f;

    private IncantationOverlay() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        String text = VoiceCasting.textBeingSpoken();
        Minecraft minecraft = Minecraft.getInstance();
        if (text == null || minecraft.options.hideGui) {
            return;
        }
        Font font = minecraft.font;
        int boxWidth = Math.min(MAX_WIDTH, graphics.guiWidth() - 20);
        int maxHeight = graphics.guiHeight() * 7 / 10;

        // Shrink the text until the whole incantation fits.
        float scale = 1;
        List<FormattedCharSequence> lines = wrap(font, text, boxWidth, scale);
        while (height(lines, scale) > maxHeight && scale > MIN_SCALE) {
            scale -= 0.05f;
            lines = wrap(font, text, boxWidth, scale);
        }

        int left = (graphics.guiWidth() - boxWidth) / 2;
        int top = 10;
        graphics.fill(left, top, left + boxWidth, top + height(lines, scale), 0xB0100818);
        graphics.drawCenteredString(font, Component.translatable("ars_nouveau.incantation.speak_this", ModKeyBindings.INCANTATION.getTranslatedKeyMessage()),
                graphics.guiWidth() / 2, top + PADDING, 0xFFD27FFF);
        graphics.pose().pushPose();
        graphics.pose().translate(left + PADDING, top + PADDING + 2 * LINE_HEIGHT, 0);
        graphics.pose().scale(scale, scale, 1);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), 0, i * LINE_HEIGHT, 0xFFFFFFFF);
        }
        graphics.pose().popPose();
    }

    private static List<FormattedCharSequence> wrap(Font font, String text, int boxWidth, float scale) {
        return font.split(Component.literal(text), (int) ((boxWidth - 2 * PADDING) / scale));
    }

    private static int height(List<FormattedCharSequence> lines, float scale) {
        return 2 * PADDING + 2 * LINE_HEIGHT + (int) (lines.size() * LINE_HEIGHT * scale);
    }
}
