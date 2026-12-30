package com.flapjackpants.stacksquing.client;

import com.flapjackpants.stacksquing.config.BookLayout;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class BookScreen extends Screen {
    private static final int TOP = 2;
    private static final int IMAGE_SIZE = BookText.IMAGE_SIZE;

    private BookRenderer renderer;
    private BookMouse mouse;
    private final CommandLine commandLine = new CommandLine();
    private EditBox box;
    private String savedInput = "";
    private boolean ticked;

    public BookScreen() {
        super(Component.translatable("stacksquing.book.title"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- lifecycle ----

    @Override
    protected void init() {
        BookLayout layout = BookText.effectiveLayout(StackSquingClient.config().layout, width);
        renderer = new BookRenderer(font, layout, (width - IMAGE_SIZE) / 2, width / 2, TOP);
        mouse = new BookMouse(this, font, renderer);
        if (box != null) {
            savedInput = box.getValue();
            box = null;
        }
        if (StackSquingClient.config().commandLine) {
            box = renderer.createInput(savedInput);
            box.setCanLoseFocus(false);
            addRenderableWidget(box);
            setInitialFocus(box);
            box.setFocused(true);
        }
        renderer.clamp();
    }

    @Override
    public void tick() {
        super.tick();
        ticked = true;
    }

    // ---- input ----

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!ticked) {
            return false;
        }
        return mouse.charTyped(event) || super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (mouse.key(event)) {
            return true;
        }
        if (box == null) {
            if (StackSquingClient.openBookKey().matches(event)) {
                onClose();
                return true;
            }
            return CommandLine.handlePageKey(event.key(), renderer) || super.keyPressed(event);
        }
        switch (commandLine.handleKey(event.key(), box, renderer)) {
            case CLOSE -> {
                onClose();
                return true;
            }
            case HANDLED -> {
                return true;
            }
            default -> {
                return super.keyPressed(event);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return mouse.scroll(x, y, vertical);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return mouse.click(event) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return mouse.drag(event) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return mouse.release(event) || super.mouseReleased(event);
    }

    // ---- rendering ----

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        renderer.drawBackground(g);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        renderer.drawPage(g);
        mouse.draw(g);
    }
}
