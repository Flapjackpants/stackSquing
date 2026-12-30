package com.flapjackpants.stacksquing.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.flapjackpants.stacksquing.config.BookLayout;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;

public final class ContainerBook {
    private static boolean shown;
    private static String savedInput = "";
    private static CommandLine commandLine;
    private static Panel current;

    private ContainerBook() {
    }

    /** Session flag; false at startup, never saved. */
    public static boolean shown() {
        return shown;
    }

    public static boolean eligible(Screen screen) {
        return screen instanceof AbstractContainerScreen;
    }

    public static boolean active(Screen screen, int screenWidth, int imageWidth) {
        return shown && eligible(screen) && BookText.containerBookFits(screenWidth, imageWidth)
                && !recipeBlocked(screen, screenWidth, imageWidth);
    }

    /** Recipe book open and no room for it, the container and the side book. */
    public static boolean recipeBlocked(Screen screen, int screenWidth, int imageWidth) {
        return screen instanceof RecipeBookHost r && r.stacksquing$recipeBookVisible()
                && !BookText.recipeAndBookFit(screenWidth, imageWidth);
    }

    /** Recipe book open and no room for all three even at GUI scale 1. */
    public static boolean recipeNeverFits(Screen screen, int imageWidth) {
        return screen instanceof RecipeBookHost r && r.stacksquing$recipeBookVisible()
                && !BookText.recipeAndBookFit(Minecraft.getInstance().getWindow().getWidth(), imageWidth);
    }

    /** Window.calculateScale result, lowered while the current screen is too wide for itself, its recipe book and the side book. */
    public static int capScale(int vanillaScale, int framebufferWidth) {
        Minecraft mc = Minecraft.getInstance();
        if (!shown || mc == null || mc.gui == null) {
            return vanillaScale;
        }
        Screen s = mc.gui.screen();
        if (!eligible(s)) {
            return vanillaScale;
        }
        boolean recipeOpen = s instanceof RecipeBookHost r && r.stacksquing$recipeBookVisible();
        return BookText.fittedScale(vanillaScale, framebufferWidth, ((ContainerBookHost) s).stacksquing$imageWidth(),
                recipeOpen);
    }

    /** Applies the capped scale if it differs from the window's; true if the screen was resized (and so re-initialised). */
    public static boolean refreshScale() {
        Minecraft mc = Minecraft.getInstance();
        Window w = mc.getWindow();
        int want = w.calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
        if (want == w.getGuiScale()) {
            return false;
        }
        mc.resizeGui();
        return true;
    }

    public static int recipeShift(Screen screen, int screenWidth, int imageWidth) {
        return shown && eligible(screen) ? BookText.recipeShift(screenWidth, imageWidth) : 0;
    }

    public static boolean besideScreen(Screen screen) {
        return current != null && current.screen == screen && current.renderer != null;
    }

    public static void onRecipeBookToggled(Screen screen) {
        if (current == null || current.screen != screen || !shown) {
            return;
        }
        if (recipeNeverFits(screen, current.host.stacksquing$imageWidth())) {
            shown = false;
        }
        current.rebuild();
    }

    private static CommandLine commandLine() {
        if (commandLine == null) {
            commandLine = new CommandLine();
        }
        return commandLine;
    }

    private static void unfocus(Screen screen, EditBox box) {
        box.setFocused(false);
        screen.setFocused(null);
    }

    /**
     * Book state for one container screen. Fabric only fires AFTER_INIT (and resets per-screen events) from
     * setScreen and resize, not from rebuildWidgets, so the handlers are registered once per Fabric init and
     * {@link #attach} rebuilds the book after every rebuildWidgets call.
     */
    private static final class Panel {
        private final Screen screen;
        private final ContainerBookHost host;
        private BookRenderer renderer;
        private BookMouse mouse;
        private EditBox box;

        Panel(Screen screen) {
            this.screen = screen;
            this.host = (ContainerBookHost) screen;
        }

        /** Some screens keep their widgets on rebuild and resize, so the old box has to go explicitly. */
        void detach() {
            if (box != null) {
                Screens.getWidgets(screen).remove(box);
            }
            if (mouse != null) {
                mouse.closeMenu();
            }
            renderer = null;
            mouse = null;
            box = null;
        }

        void attach() {
            detach();
            if (!active(screen, screen.width, host.stacksquing$imageWidth())) {
                return;
            }
            renderer = new BookRenderer(Screens.getFont(screen), BookLayout.SINGLE,
                    BookText.containerBookX(host.stacksquing$leftPos(), host.stacksquing$imageWidth()),
                    screen.width / 2, BookText.containerBookTop(screen.height));
            mouse = new BookMouse(screen, Screens.getFont(screen), renderer);
            if (StackSquingClient.config().commandLine) {
                box = renderer.createInput(savedInput);
                box.setCanLoseFocus(true);
                box.setFocused(false);
                box.setResponder(v -> savedInput = v);
                Screens.getWidgets(screen).add(box);
            }
            renderer.clamp();
        }

        void rebuild() {
            if (!refreshScale()) {
                host.stacksquing$rebuild();
                attach();
            }
        }

        boolean onKey(KeyEvent event, KeyMapping openBook) {
            if (mouse != null && mouse.key(event)) {
                return false;
            }
            if (box == null || !box.isFocused()) {
                if (screen.isInputCaptured()) {
                    return true;
                }
                if (openBook.matches(event)) {
                    if (recipeNeverFits(screen, host.stacksquing$imageWidth())) {
                        if (!shown) {
                            shown = true;
                            StackSquingClient.state().onOpen();
                        }
                        ((RecipeBookHost) screen).stacksquing$closeRecipeBook();
                    } else {
                        shown = !shown;
                        if (shown) {
                            StackSquingClient.state().onOpen();
                        }
                    }
                    rebuild();
                    return false;
                }
                return true;
            }
            if (event.key() == InputConstants.KEY_ESCAPE) {
                unfocus(screen, box);
                return false;
            }
            switch (commandLine().handleKey(event.key(), box, renderer)) {
                case CLOSE -> {
                    shown = false;
                    savedInput = "";
                    rebuild();
                }
                case HANDLED -> {
                }
                default -> box.keyPressed(event);
            }
            return false;
        }

        void register(KeyMapping openBook) {
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> onKey(event, openBook));
            ScreenEvents.afterBackground(screen).register((s, g) -> {
                if (renderer != null) {
                    renderer.drawBackground(g);
                }
            });
            ScreenEvents.afterExtract(screen).register((s, g) -> {
                if (renderer != null) {
                    renderer.drawPage(g);
                    mouse.draw(g);
                }
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                if (box != null && box.isFocused() && !box.isMouseOver(event.x(), event.y())) {
                    unfocus(s, box);
                }
                return mouse == null || !mouse.click(event);
            });
            ScreenMouseEvents.allowMouseDrag(screen).register(
                    (s, event, dx, dy) -> mouse == null || !mouse.drag(event));
            ScreenMouseEvents.allowMouseRelease(screen).register(
                    (s, event) -> mouse == null || !mouse.release(event));
            ScreenKeyboardEvents.allowCharType(screen).register(
                    (s, event) -> mouse == null || !mouse.charTyped(event));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) ->
                    mouse == null || !mouse.scroll(mouseX, mouseY, vertical));
        }
    }

    public static void register(KeyMapping openBook) {
        ClientTickEvents.END_CLIENT_TICK.register(client -> refreshScale());
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!eligible(screen)) {
                return;
            }
            if (current != null && current.screen == screen) {
                current.detach();
            }
            Panel panel = new Panel(screen);
            panel.register(openBook);
            current = panel;
            ScreenEvents.remove(screen).register(s -> {
                if (current == panel) {
                    current = null;
                }
            });
            panel.attach();
        });
    }
}
