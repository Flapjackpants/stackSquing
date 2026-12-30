package com.flapjackpants.stacksquing.client;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Small popup beside the cursor: a title over either a list of actions or a text box. */
final class BookMenu {
    record Entry(Component label, Runnable action) {
    }

    private static final int LINE = 12, PAD = 4, MAX_VISIBLE = 10, BOX_WIDTH = 100;
    private static final int BACKGROUND = 0xF0181818, BORDER = 0xFF8A6D3B, HOVER = 0xFF4A3F2A;
    private static final int TITLE_COLOR = 0xFFE0C080, TEXT_COLOR = 0xFFFFFFFF, MORE_COLOR = 0xFF909090;

    private final Font font;
    private final Component title;
    private final List<Entry> entries;
    private final EditBox box;
    private final Consumer<String> onSubmit;
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private int scroll;

    private BookMenu(Font font, int mouseX, int mouseY, int screenWidth, int screenHeight, Component title,
                     List<Entry> entries, Consumer<String> onSubmit) {
        this.font = font;
        this.title = title;
        this.entries = entries;
        this.onSubmit = onSubmit;
        int widest = font.width(title);
        for (Entry e : entries) {
            widest = Math.max(widest, font.width(e.label()));
        }
        width = Math.min(screenWidth, Math.max(widest, onSubmit == null ? 0 : BOX_WIDTH) + 2 * PAD);
        height = LINE * (1 + (onSubmit == null ? visible() : 1)) + 2 * PAD;
        x = Math.max(0, Math.min(mouseX, screenWidth - width));
        y = Math.max(0, Math.min(mouseY, screenHeight - height));
        if (onSubmit == null) {
            box = null;
        } else {
            box = new EditBox(font, x + PAD, y + PAD + LINE, width - 2 * PAD, LINE, title);
            box.setFocused(true);
        }
    }

    static BookMenu list(Font font, int mouseX, int mouseY, int screenWidth, int screenHeight, Component title,
                         List<Entry> entries) {
        return new BookMenu(font, mouseX, mouseY, screenWidth, screenHeight, title, entries, null);
    }

    static BookMenu input(Font font, int mouseX, int mouseY, int screenWidth, int screenHeight, Component title,
                          Consumer<String> onSubmit) {
        return new BookMenu(font, mouseX, mouseY, screenWidth, screenHeight, title, List.of(), onSubmit);
    }

    int x() {
        return x;
    }

    int y() {
        return y;
    }

    private int visible() {
        return Math.min(MAX_VISIBLE, entries.size());
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** The action under the cursor, or null. */
    Runnable actionAt(double mouseX, double mouseY) {
        int line = (int) Math.floor((mouseY - y - PAD) / LINE) - 1;
        if (!contains(mouseX, mouseY) || line < 0 || line >= visible()) {
            return null;
        }
        return entries.get(line + scroll).action();
    }

    void scrollBy(int delta) {
        scroll = Math.max(0, Math.min(scroll + delta, entries.size() - visible()));
    }

    /** Enter closes the menu and submits the text. */
    void keyPressed(KeyEvent event, Runnable close) {
        if (box == null) {
            return;
        }
        if (event.isConfirmation()) {
            close.run();
            onSubmit.accept(box.getValue());
        } else {
            box.keyPressed(event);
        }
    }

    /** Hands the keyboard back; call when the menu goes away. */
    void close() {
        if (box != null) {
            box.setFocused(false);
        }
    }

    void charTyped(CharacterEvent event) {
        if (box != null) {
            box.charTyped(event);
        }
    }

    void draw(GuiGraphicsExtractor g) {
        g.fill(x, y, x + width, y + height, BACKGROUND);
        g.outline(x, y, width, height, BORDER);
        g.text(font, title, x + PAD, y + PAD, TITLE_COLOR, false);
        if (box != null) {
            box.extractRenderState(g);
            return;
        }
        Runnable hovered = actionAt(g.mouseX(), g.mouseY());
        for (int i = 0; i < visible(); i++) {
            Entry e = entries.get(i + scroll);
            int lineY = y + PAD + LINE * (i + 1);
            if (e.action() == hovered) {
                g.fill(x + 1, lineY, x + width - 1, lineY + LINE, HOVER);
            }
            g.text(font, e.label(), x + PAD, lineY + 2, TEXT_COLOR, false);
        }
        if (scroll > 0) {
            g.text(font, "▲", x + width - PAD - font.width("▲"), y + PAD, MORE_COLOR, false);
        }
        if (scroll + visible() < entries.size()) {
            g.text(font, "▼", x + width - PAD - font.width("▼"), y + height - LINE, MORE_COLOR, false);
        }
    }
}
