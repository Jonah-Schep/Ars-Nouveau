package com.hollingsworth.arsnouveau.client.gui.book;

import com.hollingsworth.arsnouveau.api.documentation.DocAssets;
import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.SpellValidationError;
import com.hollingsworth.arsnouveau.client.gui.SearchBar;
import com.hollingsworth.arsnouveau.client.gui.buttons.ANButton;
import com.hollingsworth.arsnouveau.client.gui.buttons.CraftingButton;
import com.hollingsworth.arsnouveau.client.gui.buttons.GlyphButton;
import com.hollingsworth.arsnouveau.client.gui.buttons.GuiImageButton;
import com.hollingsworth.arsnouveau.client.gui.utils.RenderUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Shows every glyph of the spell in the spell book at once, as the book itself only has room for ten. Changes are
 * made to the book's own spell, and like any other change there they are kept once the player presses Create.
 */
public class SpellGlyphsScreen extends BaseBook {
    private static final int COLUMNS = 7;
    private static final int ROWS = 8;
    private static final int CELL = 18;
    private static final int GRID_TOP = 18;
    private static final int SPELL_LEFT = 16;
    private static final int PALETTE_LEFT = 150;
    private static final int SCROLLBAR_WIDTH = 3;
    private static final int SELECTION_COLOR = 0xFF20B030;
    private static final int NONE = -1;

    private final GuiSpellBook book;
    private final List<SpellCell> spellCells = new ArrayList<>();
    private final List<ANButton> palette = new ArrayList<>();
    /** The row of the grid that each entry of the palette is in, before scrolling. */
    private final List<Integer> paletteRows = new ArrayList<>();
    private final ScrollArea spellArea = new ScrollArea(SPELL_LEFT);
    private final ScrollArea paletteArea = new ScrollArea(PALETTE_LEFT);

    private SearchBar searchBar;
    private String search = "";
    private Button insertButton;
    private Button removeButton;
    /** Position in the spell that the next glyph goes to, or NONE for the first free one. */
    private int selected = NONE;
    private int dragged = NONE;
    private ScrollArea draggedScrollbar;

    public SpellGlyphsScreen(GuiSpellBook book) {
        this.book = book;
    }

    @Override
    public void init() {
        super.init();
        spellCells.clear();
        palette.clear();
        dragged = NONE;
        draggedScrollbar = null;

        addBackButton(book);
        searchBar = addRenderableWidget(new SearchBar(font, bookRight - 130, bookTop - 3));
        searchBar.setValue(search);
        searchBar.setSuggestion(search.isEmpty() ? Component.translatable("ars_nouveau.spell_book_gui.search").getString() : "");
        searchBar.setResponder(this::onSearchChanged);

        insertButton = addRenderableWidget(new LabelButton(bookLeft + 16, bookBottom - 13, DocAssets.SAVE_BUTTON, 18, Component.translatable("ars_nouveau.spell_glyphs.insert"), b -> insertGap()));
        removeButton = addRenderableWidget(new LabelButton(bookLeft + 78, bookBottom - 13, DocAssets.CLEAR_BUTTON, 16, Component.translatable("ars_nouveau.spell_glyphs.remove"), b -> remove(selected)));
        addRenderableWidget(new LabelButton(bookRight - 74, bookBottom - 13, DocAssets.SAVE_BUTTON, 18, Component.translatable("ars_nouveau.spell_glyphs.done"), b -> onClose()));

        buildPalette();
        refresh();
    }

    private List<AbstractSpellPart> spell() {
        return book.spell;
    }

    private int maxGlyphs() {
        return book.numLinks + book.getExtraGlyphSlots();
    }

    private void onSearchChanged(String value) {
        if (value.equals(search)) {
            return;
        }
        search = value;
        searchBar.setSuggestion(value.isEmpty() ? Component.translatable("ars_nouveau.spell_book_gui.search").getString() : "");
        paletteArea.scroll = 0;
        buildPalette();
        refresh();
    }

    private void buildPalette() {
        clearButtons(palette);
        paletteRows.clear();
        List<AbstractSpellPart> shown = book.unlockedSpells.stream()
                .filter(part -> part.getLocaleName().toLowerCase().contains(search.toLowerCase())).toList();
        int index = 0;
        for (ANButton button : new GlyphFormatter(0, 0, this::onPaletteClick, shown, b -> {
        }, b -> {
        }).sortedWidgets) {
            if (!(button instanceof GlyphButton)) {
                index = Mth.positiveCeilDiv(index, COLUMNS) * COLUMNS; // Each category starts a row
            }
            button.setX(bookLeft + PALETTE_LEFT + index % COLUMNS * CELL);
            paletteRows.add(index / COLUMNS);
            palette.add(addRenderableWidget(button));
            index++;
        }
        paletteArea.rows = Mth.positiveCeilDiv(index, COLUMNS);
    }

    /** Rebuilds the cells after the spell or the selection changed, and checks what is allowed now. */
    private void refresh() {
        List<AbstractSpellPart> spell = spell();
        while (!spell.isEmpty() && spell.getLast() == null) {
            spell.removeLast();
        }
        // One free cell follows the spell while there is room
        int cells = Math.min(spell.size() + 1, Math.max(maxGlyphs(), spell.size()));
        if (selected >= cells) {
            selected = NONE;
        }

        clearButtons(spellCells);
        AbstractSpellPart parent = null;
        for (int i = 0; i < cells; i++) {
            AbstractSpellPart part = i < spell.size() ? spell.get(i) : null;
            if (!(part instanceof AbstractAugment)) {
                parent = part;
            }
            SpellCell cell = new SpellCell(bookLeft + SPELL_LEFT + i % COLUMNS * CELL, i, b -> {
            });
            cell.setAbstractSpellPart(part);
            cell.setAugmenting(parent);
            spellCells.add(addRenderableWidget(cell));
        }
        for (SpellValidationError error : book.spellValidator.validate(spell)) {
            if (error.getPosition() >= 0 && error.getPosition() < cells) {
                spellCells.get(error.getPosition()).validationErrors.add(error);
            }
        }
        spellArea.rows = Mth.positiveCeilDiv(cells, COLUMNS);

        validatePalette();
        boolean onGlyph = selected != NONE && selected < spell.size();
        insertButton.active = onGlyph && spell.size() < maxGlyphs();
        removeButton.active = onGlyph;
        layout();
    }

    /** Where a glyph picked from the palette goes, or NONE if the spell is full. */
    private int target() {
        if (selected != NONE) {
            return selected;
        }
        int gap = spell().indexOf(null);
        if (gap != -1) {
            return gap;
        }
        return spell().size() < maxGlyphs() ? spell().size() : NONE;
    }

    private void validatePalette() {
        int target = target();
        List<AbstractSpellPart> attempt = new ArrayList<>(spell());
        if (target == attempt.size()) {
            attempt.add(null);
        }
        AbstractSpellPart parent = null;
        for (int i = 0; i < target; i++) {
            if (!(attempt.get(i) instanceof AbstractAugment)) {
                parent = attempt.get(i);
            }
        }
        for (ANButton button : palette) {
            if (button instanceof GlyphButton glyph) {
                glyph.validationErrors.clear();
                glyph.augmentingParent = parent;
                if (target != NONE) {
                    attempt.set(target, glyph.abstractSpellPart);
                    glyph.validationErrors.addAll(book.spellValidator.validate(attempt).stream()
                            .filter(error -> error.getPosition() == target).toList());
                }
            }
        }
    }

    private void layout() {
        spellArea.clamp();
        paletteArea.clamp();
        for (int i = 0; i < spellCells.size(); i++) {
            spellArea.place(spellCells.get(i), i / COLUMNS);
        }
        for (int i = 0; i < palette.size(); i++) {
            paletteArea.place(palette.get(i), paletteRows.get(i));
        }
    }

    private void onPaletteClick(Button button) {
        int target = target();
        if (!(button instanceof GlyphButton glyph) || !glyph.validationErrors.isEmpty() || target == NONE) {
            return;
        }
        if (target == spell().size()) {
            spell().add(glyph.abstractSpellPart);
        } else {
            spell().set(target, glyph.abstractSpellPart);
        }
        selected = NONE;
        spellArea.reveal(target);
        refresh();
    }

    private void insertGap() {
        if (insertButton.active) {
            spell().add(selected, null);
            refresh();
        }
    }

    private void remove(int position) {
        if (position < 0 || position >= spell().size()) {
            return;
        }
        spell().remove(position);
        selected = NONE;
        refresh();
    }

    private void move(int from, int to) {
        AbstractSpellPart part = spell().remove(from);
        spell().add(Math.min(to, spell().size()), part);
        selected = NONE;
        refresh();
    }

    private int cellAt(double mouseX, double mouseY) {
        for (SpellCell cell : spellCells) {
            if (cell.isMouseOver(mouseX, mouseY)) {
                return cell.slotNum;
            }
        }
        return NONE;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (ScrollArea area : List.of(spellArea, paletteArea)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && area.isOverScrollbar(mouseX, mouseY)) {
                draggedScrollbar = area;
                area.scrollTo(mouseY);
                return true;
            }
        }
        int cell = cellAt(mouseX, mouseY);
        if (cell == NONE) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        clearFocus();
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            remove(cell);
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragged = cell;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggedScrollbar != null) {
            draggedScrollbar.scrollTo(mouseY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            draggedScrollbar = null;
            int from = dragged;
            dragged = NONE;
            int to = cellAt(mouseX, mouseY);
            if (from != NONE && to == from) {
                selected = selected == from ? NONE : from;
                refresh();
                return true;
            }
            if (from != NONE && to != NONE && from < spell().size()) {
                move(from, to);
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        ScrollArea area = mouseX < width / 2.0 ? spellArea : paletteArea;
        area.scroll -= (int) Math.signum(scrollY);
        layout();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!searchBar.isFocused() && (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE)) {
            remove(selected);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void drawBackgroundElements(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawBackgroundElements(graphics, mouseX, mouseY, partialTicks);
        long glyphs = spell().stream().filter(Objects::nonNull).count();
        graphics.drawString(font, Component.translatable("ars_nouveau.spell_glyphs.count", glyphs, maxGlyphs()), SPELL_LEFT, GRID_TOP + ROWS * CELL + 1, FONT_COLOR, false);
        spellArea.drawScrollbar(graphics);
        paletteArea.drawScrollbar(graphics);
    }

    @Override
    public void drawScreenAfterScale(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawScreenAfterScale(graphics, mouseX, mouseY, partialTicks);
        if (dragged != NONE && dragged < spell().size() && spell().get(dragged) != null && cellAt(mouseX, mouseY) != dragged) {
            RenderUtils.drawSpellPart(spell().get(dragged), graphics, mouseX - 8, mouseY - 8, 16, false);
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(book);
    }

    /** One of the two pages of glyphs, scrolled by whole rows. */
    private class ScrollArea {
        private final int left;
        private int rows;
        private int scroll;

        private ScrollArea(int left) {
            this.left = left;
        }

        private int maxScroll() {
            return Math.max(0, rows - ROWS);
        }

        private void clamp() {
            scroll = Mth.clamp(scroll, 0, maxScroll());
        }

        private void place(ANButton button, int row) {
            button.setY(bookTop + GRID_TOP + (row - scroll) * CELL);
            button.visible = row >= scroll && row < scroll + ROWS;
        }

        /** Scrolls so that a cell and the one after it can be seen. */
        private void reveal(int position) {
            scroll = Mth.clamp(scroll, (position + 1) / COLUMNS - ROWS + 1, position / COLUMNS);
        }

        private int scrollbarLeft() {
            return left + COLUMNS * CELL - 1;
        }

        private boolean isOverScrollbar(double mouseX, double mouseY) {
            double x = mouseX - bookLeft - scrollbarLeft();
            double y = mouseY - bookTop - GRID_TOP;
            return maxScroll() > 0 && x >= -1 && x <= SCROLLBAR_WIDTH + 1 && y >= 0 && y < ROWS * CELL;
        }

        private void scrollTo(double mouseY) {
            double fraction = (mouseY - bookTop - GRID_TOP) / (ROWS * CELL);
            scroll = (int) Math.round(fraction * rows - ROWS / 2.0);
            layout();
        }

        private void drawScrollbar(GuiGraphics graphics) {
            if (maxScroll() == 0) {
                return;
            }
            int height = ROWS * CELL;
            int x = scrollbarLeft();
            int thumbTop = GRID_TOP + height * scroll / rows;
            graphics.fill(x, GRID_TOP, x + SCROLLBAR_WIDTH, GRID_TOP + height, 0x30604020);
            graphics.fill(x, thumbTop, x + SCROLLBAR_WIDTH, thumbTop + height * ROWS / rows, 0xC0604020);
        }
    }

    /** A place in the spell. Clicks are handled by the screen, which has to tell them from drags. */
    private class SpellCell extends CraftingButton {
        private SpellCell(int x, int position, OnPress onPress) {
            super(x, 0, onPress, position);
            setWidth(16);
            setHeight(16);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int border = !validationErrors.isEmpty() ? 0xFFC03030 : 0x40604020;
            graphics.fill(getX(), getY(), getX() + 16, getY() + 16, 0x18604020);
            graphics.renderOutline(getX() - 1, getY() - 1, 18, 18, border);
            if (getAbstractSpellPart() != null) {
                RenderUtils.drawSpellPart(getAbstractSpellPart(), graphics, getX(), getY(), 16, !validationErrors.isEmpty(), 0);
            }
            if (slotNum == selected) {
                // Above the glyph, which fills its cell
                graphics.pose().pushPose();
                graphics.pose().translate(0, 0, 100);
                graphics.renderOutline(getX() - 1, getY() - 1, 18, 18, SELECTION_COLOR);
                graphics.renderOutline(getX(), getY(), 16, 16, SELECTION_COLOR);
                graphics.pose().popPose();
            }
        }

        @Override
        public void getTooltip(List<Component> tip) {
            if (dragged != NONE && dragged != slotNum) {
                return;
            }
            super.getTooltip(tip);
            if (getAbstractSpellPart() == null) {
                tip.add(Component.translatable("ars_nouveau.spell_glyphs.empty"));
            } else if (!Screen.hasShiftDown()) {
                tip.add(Component.translatable("ars_nouveau.spell_glyphs.help").withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static class LabelButton extends GuiImageButton {
        private final Component label;
        private final int labelOffset;

        private LabelButton(int x, int y, DocAssets.BlitInfo image, int labelOffset, Component label, OnPress onPress) {
            super(x, y, image, onPress);
            this.labelOffset = labelOffset;
            this.label = label;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(Minecraft.getInstance().font, label, getX() + labelOffset, getY() + 4, active ? FONT_COLOR : 0xFFD0C8B8, false);
        }
    }
}
