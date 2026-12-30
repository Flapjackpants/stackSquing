package com.flapjackpants.stacksquing.client;

import com.flapjackpants.stacksquing.core.GroupStore;
import com.flapjackpants.stacksquing.core.ItemGroup;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Every saved group and supergroup, including the ones turned off and so missing from the book. */
public final class GroupsScreen extends Screen {
    private static final int ROW_WIDTH = SettingsList.ROW_WIDTH;
    private static final int WIDGET_HEIGHT = SettingsList.WIDGET_HEIGHT;

    private final Screen parent;
    private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
    private SettingsList list;
    private boolean groupsDirty;

    public GroupsScreen(Screen parent) {
        super(Component.translatable("stacksquing.config.groups_title"));
        this.parent = parent;
        StackSquingClient.groups().load();
    }

    @Override
    protected void init() {
        layout.addTitleHeader(title, font);
        list = layout.addToContents(new SettingsList(minecraft, font, width, layout));
        buildRows();
        layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(200).build());
        layout.visitWidgets(this::addRenderableWidget);
        repositionElements();
    }

    @Override
    protected void repositionElements() {
        layout.arrangeElements();
        list.updateSize(width, layout);
    }

    private void buildRows() {
        GroupStore groups = StackSquingClient.groups();
        list.addHeading(Component.translatable("stacksquing.config.section.supergroups"));
        addSection(groups.supergroups(), true, "stacksquing.config.no_supergroups",
                "stacksquing.config.add_supergroup");
        list.addHeading(Component.translatable("stacksquing.config.section.groups"));
        addSection(groups.groups(), false, "stacksquing.config.no_groups", "stacksquing.config.add_group");
    }

    private void addSection(List<? extends ItemGroup> entries, boolean supergroup, String emptyKey, String addKey) {
        if (entries.isEmpty()) {
            list.addNote(Component.translatable(emptyKey));
        }
        for (ItemGroup g : entries) {
            Button edit = Button.builder(Component.translatable("stacksquing.config.group.edit"),
                    b -> minecraft.gui.setScreen(new GroupEditScreen(this, g, supergroup, null, this::rebuildRows)))
                    .width(50).build();
            Button delete = Button.builder(Component.translatable("stacksquing.config.group.delete"),
                    b -> BookMouse.confirmDelete(this, g, this::rebuildRows)).width(50).build();
            list.addSplit(CycleButton.onOffBuilder(g.enabled)
                    .create(0, 0, ROW_WIDTH, WIDGET_HEIGHT, Component.literal(g.name), (b, v) -> {
                        g.enabled = v;
                        groupsDirty = true;
                    }), edit, delete);
        }
        list.addWide(Button.builder(Component.translatable(addKey),
                b -> minecraft.gui.setScreen(new GroupEditScreen(this, null, supergroup, null, this::rebuildRows)))
                .width(ROW_WIDTH).build());
    }

    private void rebuildRows() {
        double scroll = list.scrollAmount();
        list.clearAll();
        buildRows();
        list.setScrollAmount(scroll);
    }

    @Override
    public void onClose() {
        if (groupsDirty && !StackSquingClient.groups().save()) {
            StackSquingClient.state().setStatus("Failed to save groups.");
        }
        StackSquingClient.state().refresh();
        minecraft.gui.setScreen(parent);
    }
}
