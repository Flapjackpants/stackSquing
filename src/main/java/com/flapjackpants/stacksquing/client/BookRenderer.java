package com.flapjackpants.stacksquing.client;

import com.flapjackpants.stacksquing.config.BookLayout;
import com.flapjackpants.stacksquing.config.ModConfig;
import com.flapjackpants.stacksquing.core.CommandProcessor;
import com.flapjackpants.stacksquing.core.DisplayRow;
import com.flapjackpants.stacksquing.core.DisplayRowKind;
import com.flapjackpants.stacksquing.core.Format;
import com.flapjackpants.stacksquing.core.ItemGroup;
import com.flapjackpants.stacksquing.core.MaterialItem;
import com.flapjackpants.stacksquing.core.UiText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class BookRenderer {
    /** Buttons on the bottom line while the command line is off. */
    enum Tool {
        LISTS, GROUPS, NEW_GROUP, NEW_SUPERGROUP, TOGGLE_FINISHED;

        private Item icon() {
            return switch (this) {
                case LISTS -> Items.PAPER;
                case GROUPS -> Items.BOOKSHELF;
                case NEW_GROUP -> Items.CHEST;
                case NEW_SUPERGROUP -> Items.ENDER_CHEST;
                case TOGGLE_FINISHED -> hidingFinished() ? Items.ENDER_PEARL : Items.ENDER_EYE;
            };
        }

        private boolean creates() {
            return this == NEW_GROUP || this == NEW_SUPERGROUP;
        }

        Component label() {
            return Component.translatable("stacksquing.tool." + switch (this) {
                case LISTS -> "lists";
                case GROUPS -> "groups";
                case NEW_GROUP -> "new_group";
                case NEW_SUPERGROUP -> "new_supergroup";
                case TOGGLE_FINISHED -> hidingFinished() ? "show_finished" : "hide_finished";
            });
        }

        Component tooltip() {
            return creates() ? Component.translatable("stacksquing.tool."
                    + (this == NEW_GROUP ? "new_group_hint" : "new_supergroup_hint")) : label();
        }

        private static boolean hidingFinished() {
            return StackSquingClient.config().hideFulfilledGroups;
        }
    }

    static final int LINE_HEIGHT = 9, STATUS_LINE = 12, INPUT_LINE = 13, ICON_WIDTH = 10;
    private static final int TOOL_SIZE = 16, TOOL_STEP = 24;
    private static final int DROP_COLOR = 0x502E7D32, TOOL_HOVER = 0x40000000;
    private static final int TEXT_WIDTH = BookText.TEXT_WIDTH;
    private static final int IMAGE_SIZE = BookText.IMAGE_SIZE;

    private static final int BLACK = 0xFF000000;
    private static final int GREY = 0xFF808080;
    private static final int GROUP_BLUE = 0xFF1E3A8A;
    private static final int SUPER_PURPLE = 0xFF5B2A86;
    private static final int WARNING = 0xFFB06000;
    private static final int ERROR = 0xFFAA0000;

    private final Font font;
    private final BookLayout layout;
    private final int imgX;
    private final int centerX;
    private final int top;

    private List<String> wrappedSource;
    private BookLayout wrappedLayout;
    private List<FormattedCharSequence> wrapped = List.of();
    private int previewIndex = -1;
    private int previewAmount;

    /** imgX: x of the book image in SINGLE layout; centerX: spread centre in DOUBLE layout; top: y of the book image. */
    BookRenderer(Font font, BookLayout layout, int imgX, int centerX, int top) {
        this.font = font;
        this.layout = layout;
        this.imgX = imgX;
        this.centerX = centerX;
        this.top = top;
    }

    private static CommandProcessor state() {
        return StackSquingClient.state();
    }

    BookLayout layout() {
        return layout;
    }

    int pageTextX(int page) {
        if (layout == BookLayout.SINGLE) {
            return imgX + BookViewScreen.PAGE_TEXT_X_OFFSET;
        }
        return page == 0 ? centerX - 172 + 42 : centerX - 20 + BookViewScreen.PAGE_TEXT_X_OFFSET;
    }

    int lastPage() {
        return layout == BookLayout.DOUBLE ? 1 : 0;
    }

    int lineY(int line) {
        return top + BookViewScreen.PAGE_TEXT_Y_OFFSET + line * LINE_HEIGHT;
    }

    /** Styled, borderless command box at the prompt position. Focus/canLoseFocus left to the caller. */
    EditBox createInput(String initial) {
        int prompt = font.width("> ");
        EditBox box = new EditBox(font, pageTextX(lastPage()) + prompt, lineY(INPUT_LINE) - 1, TEXT_WIDTH - prompt, 10,
                Component.translatable("stacksquing.book.input"));
        box.setBordered(false);
        box.setTextColor(BLACK);
        box.setTextShadow(false);
        box.setMaxLength(256);
        box.setValue(initial);
        return box;
    }

    boolean contains(double mouseX, double mouseY) {
        if (layout == BookLayout.DOUBLE) {
            return true;
        }
        int left = imgX + BookText.BOOK_LEFT_MARGIN;
        return mouseX >= left && mouseX < left + BookText.BOOK_VISIBLE_WIDTH
                && mouseY >= top && mouseY < top + IMAGE_SIZE;
    }

    private static boolean commandLine() {
        return StackSquingClient.config().commandLine;
    }

    /** Over the command prompt, which handles its own clicks. */
    boolean overInput(double mouseX, double mouseY) {
        int x = pageTextX(lastPage());
        int y = lineY(INPUT_LINE) - 1;
        return commandLine() && mouseX >= x && mouseX < x + TEXT_WIDTH && mouseY >= y && mouseY < y + 10;
    }

    private int toolX(Tool tool) {
        return pageTextX(lastPage()) + 1 + tool.ordinal() * TOOL_STEP;
    }

    Tool toolAt(double mouseX, double mouseY) {
        int y = lineY(INPUT_LINE);
        if (!commandLine() && mouseY >= y && mouseY < y + TOOL_SIZE) {
            for (Tool tool : Tool.values()) {
                if (mouseX >= toolX(tool) && mouseX < toolX(tool) + TOOL_SIZE) {
                    return tool;
                }
            }
        }
        return null;
    }

    /** The list row under the cursor, or null. */
    DisplayRow rowAt(double mouseX, double mouseY) {
        if (panelVisible()) {
            return null;
        }
        List<DisplayRow> rows = state().rows();
        for (int i = 0; i < BookText.visibleListRows(layout); i++) {
            int index = state().scroll() + i;
            if (index >= rows.size()) {
                break;
            }
            BookText.Slot slot = BookText.slot(i, layout);
            int x = pageTextX(slot.page());
            int y = lineY(slot.line());
            if (mouseX >= x && mouseX < x + TEXT_WIDTH && mouseY >= y && mouseY < y + LINE_HEIGHT) {
                return rows.get(index);
            }
        }
        return null;
    }

    /** row must be the one under the cursor. */
    boolean overQuantity(DisplayRow row, double mouseX) {
        int page = layout == BookLayout.DOUBLE && mouseX >= pageTextX(1) ? 1 : 0;
        // At least a few digits wide, so a one-digit amount is still easy to grab.
        int width = Math.max(18, font.width(quantityText(row)) + 2);
        return mouseX >= pageTextX(page) + TEXT_WIDTH - width;
    }

    /** -1 near the top of the list, 1 near its bottom, else 0. */
    int scrollEdge(double mouseY) {
        if (mouseY < lineY(1)) {
            return -1;
        }
        int lastLine = layout == BookLayout.DOUBLE ? BookText.LINES_PER_PAGE : STATUS_LINE;
        return mouseY >= lineY(lastLine - 1) && mouseY < lineY(lastLine) ? 1 : 0;
    }

    /** Shows itemIndex as if amount were gathered; -1 for none. */
    void setPreview(int itemIndex, int amount) {
        previewIndex = itemIndex;
        previewAmount = amount;
    }

    void scrollBy(int delta) {
        state().setScroll(state().scroll() + delta);
        clamp();
    }

    void clamp() {
        int clamped = UiText.clampScroll(state().scroll(), contentTotal(), BookText.visibleListRows(layout));
        if (clamped != state().scroll()) {
            state().setScroll(clamped);
        }
    }

    // ---- content model ----

    private boolean panelVisible() {
        return !state().panelLines().isEmpty();
    }

    private int contentTotal() {
        return panelVisible() ? wrappedPanel().size() : state().rows().size();
    }

    private List<FormattedCharSequence> wrappedPanel() {
        List<String> source = state().panelLines();
        if (source != wrappedSource || wrappedLayout != layout) {
            List<FormattedCharSequence> out = new ArrayList<>();
            for (String line : source) {
                UiText.PanelLineParts p = UiText.splitPanelLine(line);
                if (p.kind() == UiText.PanelLineKind.BLANK) {
                    out.add(FormattedCharSequence.EMPTY);
                    continue;
                }
                String indent = p.indent().isEmpty() ? "" : " ";
                MutableComponent c = Component.literal(indent);
                switch (p.kind()) {
                    case HEADING -> c.append(Component.literal(p.key()).withStyle(ChatFormatting.BOLD));
                    case ENTRY -> {
                        c.append(Component.literal(p.key()).withStyle(ChatFormatting.BOLD).withColor(0x1E3A8A));
                        c.append(Component.literal(p.rest()));
                    }
                    default -> {
                        c.append(Component.literal(p.key()).withStyle(ChatFormatting.BOLD).withColor(0x555555));
                        c.append(Component.literal(p.rest()).withColor(0x555555));
                    }
                }
                out.addAll(font.split(c, TEXT_WIDTH));
            }
            wrapped = out;
            wrappedSource = source;
            wrappedLayout = layout;
        }
        return wrapped;
    }

    // ---- rendering ----

    /** Blits the book art only (no screen background). */
    void drawBackground(GuiGraphicsExtractor g) {
        if (layout == BookLayout.SINGLE) {
            g.blit(GuiPipeline.TEXTURED, BookViewScreen.BOOK_LOCATION, imgX, top, 0f, 0f,
                    IMAGE_SIZE, IMAGE_SIZE, 256, 256);
        } else {
            int lx = centerX - 172;
            int rx = centerX - 20;
            float edge = IMAGE_SIZE / 256f;
            g.blit(BookViewScreen.BOOK_LOCATION, lx, top, lx + IMAGE_SIZE, top + IMAGE_SIZE, edge, 0f, 0f, edge);
            g.blit(GuiPipeline.TEXTURED, BookViewScreen.BOOK_LOCATION, rx, top, 0f, 0f,
                    IMAGE_SIZE, IMAGE_SIZE, 256, 256);
        }
    }

    /** clamp(), then header, content rows, status line, then the tools or ">" prompt. */
    void drawPage(GuiGraphicsExtractor g) {
        clamp();
        drawHeader(g);
        drawContent(g);
        drawStatusAndPrompt(g);
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        CommandProcessor s = state();
        String title = panelVisible() ? s.panelTitle() : s.title();
        if (title.isEmpty()) {
            title = "stackSquing";
        }
        int total = contentTotal();
        int visible = BookText.visibleListRows(layout);
        int first = Math.min(total, s.scroll() + 1);
        int last = Math.min(total, s.scroll() + visible);
        String indicator = UiText.scrollIndicator(first, last, total);
        int y = top + BookViewScreen.PAGE_INDICATOR_TEXT_Y_OFFSET;
        int indicatorPage = lastPage();
        int indicatorRight = pageTextX(indicatorPage) + TEXT_WIDTH;
        int indicatorW = font.width(indicator);
        int titleX = pageTextX(0);
        int titleRoom = layout == BookLayout.SINGLE ? TEXT_WIDTH - indicatorW - 4 : TEXT_WIDTH;
        drawFit(g, titleX, y, titleRoom, Component.literal(title), BLACK);
        if (!indicator.isEmpty()) {
            g.text(font, indicator, indicatorRight - indicatorW, y, GREY, false);
        }
    }

    private void drawContent(GuiGraphicsExtractor g) {
        CommandProcessor s = state();
        int total = contentTotal();
        int visible = BookText.visibleListRows(layout);
        boolean panel = panelVisible();
        List<FormattedCharSequence> wrappedLines = panel ? wrappedPanel() : List.of();
        for (int i = 0; i < visible; i++) {
            int idx = s.scroll() + i;
            if (idx >= total) {
                break;
            }
            BookText.Slot slot = BookText.slot(i, layout);
            int x = pageTextX(slot.page());
            int y = lineY(slot.line());
            if (panel) {
                g.text(font, wrappedLines.get(idx), x, y, BLACK, false);
            } else {
                drawRow(g, x, y, s.rows().get(idx));
            }
        }
    }

    private void drawRow(GuiGraphicsExtractor g, int x, int y, DisplayRow row) {
        String qty = quantityText(row);
        switch (row.kind()) {
            case ITEM -> {
                int color = row.fulfilled() ? GREY : BLACK;
                MutableComponent name = Component.literal(row.label());
                if (row.fulfilled()) {
                    name.withStyle(ChatFormatting.STRIKETHROUGH);
                }
                drawIcon(g, ItemNames.stack(row.label()), x, y - 1);
                String prefix = commandLine() ? BookText.itemPrefix(row.displayNumber()) : "";
                drawLine(g, x + ICON_WIDTH, y, TEXT_WIDTH - ICON_WIDTH, prefix, name, Component.literal(qty), color);
            }
            case GROUP_HEADER -> drawLine(g, x, y, TEXT_WIDTH, "",
                    Component.literal(row.label()).withStyle(ChatFormatting.BOLD),
                    Component.literal(qty).withStyle(ChatFormatting.BOLD), GROUP_BLUE);
            case SUPERGROUP_HEADER -> drawLine(g, x, y, TEXT_WIDTH, "",
                    Component.literal(row.label()).withStyle(ChatFormatting.BOLD, ChatFormatting.UNDERLINE),
                    Component.literal(qty).withStyle(ChatFormatting.BOLD, ChatFormatting.UNDERLINE), SUPER_PURPLE);
            default -> {
            }
        }
    }

    private String quantityText(DisplayRow row) {
        ModConfig config = StackSquingClient.config();
        int quantity = row.quantity();
        if (row.itemIndex() >= 0 && row.itemIndex() == previewIndex) {
            MaterialItem item = state().list().orElseThrow().items.get(previewIndex);
            MaterialItem preview = new MaterialItem();
            preview.total = item.total;
            preview.missing = item.missing;
            preview.available = item.available;
            preview.stored = item.stored;
            preview.partial = previewAmount;
            quantity = Format.quantityFor(preview, config.column);
        }
        return Format.formatQuantity(quantity, config.format, row.label());
    }

    /** 8x8 item picture; nothing for an empty stack. */
    static void drawIcon(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) {
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(0.5f);
        g.fakeItem(stack, 0, 0);
        g.pose().popMatrix();
    }

    /** Marks where a dragged item or group would go. */
    void drawDropTarget(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean item) {
        Tool tool = toolAt(mouseX, mouseY);
        if (tool == (item ? Tool.NEW_GROUP : Tool.NEW_SUPERGROUP)) {
            int y = lineY(INPUT_LINE);
            g.fill(toolX(tool), y, toolX(tool) + TOOL_SIZE, y + TOOL_SIZE, DROP_COLOR);
            return;
        }
        DisplayRow over = rowAt(mouseX, mouseY);
        ItemGroup target = over == null ? null : item ? over.group() : over.supergroup();
        if (target == null) {
            return;
        }
        List<DisplayRow> rows = state().rows();
        for (int i = 0; i < BookText.visibleListRows(layout) && state().scroll() + i < rows.size(); i++) {
            DisplayRow row = rows.get(state().scroll() + i);
            if ((item ? row.group() : row.supergroup()) == target && row.kind() != DisplayRowKind.SEPARATOR) {
                BookText.Slot slot = BookText.slot(i, layout);
                int x = pageTextX(slot.page());
                int y = lineY(slot.line());
                g.fill(x - 1, y - 1, x + TEXT_WIDTH + 1, y + LINE_HEIGHT - 1, DROP_COLOR);
            }
        }
    }

    private void drawLine(GuiGraphicsExtractor g, int x, int y, int width, String prefix, Component name,
                          Component qty, int color) {
        int dotW = font.width(".");
        int prefixW = font.width(prefix);
        int qtyW = font.width(qty);
        int nameMax = width - prefixW - qtyW - 2 * dotW;
        int nameX = x + prefixW;
        int nameW = font.width(name);
        if (!prefix.isEmpty()) {
            g.text(font, prefix, x, y, color, false);
        }
        g.text(font, qty, x + width - qtyW, y, color, false);
        if (nameW <= nameMax) {
            g.text(font, name, nameX, y, color, false);
            int gapStart = nameX + nameW + 1;
            int gapEnd = x + width - qtyW - 1;
            String dots = BookText.leaderDots(gapEnd - gapStart, dotW);
            if (!dots.isEmpty()) {
                g.text(font, dots, gapStart, y, color, false);
            }
        } else {
            drawFit(g, nameX, y, nameMax, name, color);
        }
    }

    /** Draws text, scrolling it with the marquee inside a scissor box when wider than maxW. */
    private void drawFit(GuiGraphicsExtractor g, int x, int y, int maxW, Component text, int color) {
        int overflow = font.width(text) - maxW;
        if (overflow <= 0) {
            g.text(font, text, x, y, color, false);
            return;
        }
        g.enableScissor(x, y, x + maxW, y + LINE_HEIGHT);
        g.text(font, text, x - BookText.marqueeOffset(overflow, Util.getMillis()), y, color, false);
        g.disableScissor();
    }

    private void drawStatusAndPrompt(GuiGraphicsExtractor g) {
        int x = pageTextX(lastPage());
        String status = state().status();
        int color = switch (UiText.classifyStatus(status)) {
            case NORMAL -> BLACK;
            case WARNING -> WARNING;
            case ERROR -> ERROR;
        };
        drawFit(g, x, lineY(STATUS_LINE), TEXT_WIDTH, Component.literal(status), color);
        if (commandLine()) {
            g.text(font, ">", x, lineY(INPUT_LINE), BLACK, false);
            return;
        }
        int y = lineY(INPUT_LINE);
        Tool hovered = toolAt(g.mouseX(), g.mouseY());
        for (Tool tool : Tool.values()) {
            if (tool == hovered) {
                g.fill(toolX(tool) - 1, y - 1, toolX(tool) + TOOL_SIZE + 1, y + TOOL_SIZE + 1, TOOL_HOVER);
            }
            ItemStack icon = new ItemStack(tool.icon());
            g.fakeItem(icon, toolX(tool), y);
            if (tool.creates()) {
                g.itemDecorations(font, icon, toolX(tool), y, "+");
            }
        }
    }
}
