package com.flapjackpants.stacksquing.client;

import com.flapjackpants.stacksquing.config.BookLayout;
import com.flapjackpants.stacksquing.config.ModConfig;
import com.flapjackpants.stacksquing.core.GroupStore;
import com.flapjackpants.stacksquing.core.QuantityColumn;
import com.flapjackpants.stacksquing.core.QuantityFormat;
import fi.dy.masa.litematica.gui.GuiConfigs.ConfigGuiTab;
import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.config.options.ConfigBase;
import fi.dy.masa.malilib.config.options.ConfigBoolean;
import fi.dy.masa.malilib.config.options.ConfigColor;
import fi.dy.masa.malilib.config.options.ConfigInteger;
import fi.dy.masa.malilib.config.options.ConfigOptionList;
import fi.dy.masa.malilib.config.options.ConfigString;
import fi.dy.masa.malilib.util.StringUtils;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** The options shown on Litematica's stackSquing tab. ModConfig stays the saved copy. */
public final class SettingsTab {
    private static final String KEY = "stacksquing.config";
    private static final ModConfig DEFAULTS = new ModConfig();

    /** Added by ConfigGuiTabMixin. */
    public static final ConfigGuiTab TAB = ConfigGuiTab.valueOf("STACKSQUING_SETTINGS");

    /** A malilib list entry for one of our enums. */
    private record Choice<E extends Enum<E>>(String option, E value) implements IConfigOptionListEntry {
        @Override
        public String getStringValue() {
            return value.name();
        }

        @Override
        public String getDisplayName() {
            return StringUtils.translate(KEY + "." + option + "." + value.name().toLowerCase(Locale.ROOT));
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward) {
            E[] all = value.getDeclaringClass().getEnumConstants();
            return new Choice<>(option, all[Math.floorMod(value.ordinal() + (forward ? 1 : -1), all.length)]);
        }

        @Override
        public IConfigOptionListEntry fromString(String name) {
            for (E e : value.getDeclaringClass().getEnumConstants()) {
                if (e.name().equalsIgnoreCase(name)) {
                    return new Choice<>(option, e);
                }
            }
            return this;
        }
    }

    private static final ConfigBoolean HIGHLIGHT = bool("highlightContainers", DEFAULTS.highlightContainers);
    private static final ConfigColor COLOR = new ConfigColor("highlightColor",
            String.format("#%08X", DEFAULTS.highlightColor)).apply(KEY);
    private static final ConfigBoolean ENDER = bool("highlightEnderChests", DEFAULTS.highlightEnderChests);
    private static final ConfigBoolean AUTO_TAKE = bool("autoTake", DEFAULTS.autoTake);
    private static final ConfigInteger KEEP =
            new ConfigInteger("autoTakeKeep", DEFAULTS.autoTakeKeep, 0, 64).apply(KEY);
    private static final ConfigOptionList LAYOUT = choice("layout", DEFAULTS.layout);
    private static final ConfigOptionList COLUMN = choice("column", DEFAULTS.column);
    private static final ConfigOptionList FORMAT = choice("format", DEFAULTS.format);
    private static final ConfigBoolean HIDE = bool("hideFulfilledGroups", DEFAULTS.hideFulfilledGroups);
    private static final ConfigBoolean COMMAND_LINE = bool("commandLine", DEFAULTS.commandLine);
    private static final ConfigString LIST_FOLDER = new ConfigString("listFolder", DEFAULTS.listFolder).apply(KEY);
    private static final ConfigString GROUPS_FILE = new ConfigString("groupsFile", DEFAULTS.groupsFile).apply(KEY);

    public static final List<ConfigBase<?>> OPTIONS = List.of(HIGHLIGHT, COLOR, ENDER, AUTO_TAKE, KEEP, LAYOUT,
            COLUMN, FORMAT, HIDE, COMMAND_LINE, LIST_FOLDER, GROUPS_FILE);

    private static boolean loading;

    static {
        // Saved on every change, because Litematica drops its own "modified" flag when the tab changes.
        for (ConfigBase<?> option : OPTIONS) {
            option.setValueChangeCallback(changed -> {
                if (!loading) {
                    apply();
                }
            });
        }
    }

    private SettingsTab() {
    }

    private static ConfigBoolean bool(String name, boolean value) {
        return new ConfigBoolean(name, value).apply(KEY);
    }

    private static <E extends Enum<E>> ConfigOptionList choice(String name, E value) {
        return new ConfigOptionList(name, new Choice<>(name, value)).apply(KEY);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Enum<E>> E chosen(ConfigOptionList option) {
        return ((Choice<E>) option.getOptionListValue()).value();
    }

    public static void showCurrentValues() {
        ModConfig c = StackSquingClient.config();
        loading = true;
        HIGHLIGHT.setBooleanValue(c.highlightContainers);
        COLOR.setIntegerValue(c.highlightColor);
        ENDER.setBooleanValue(c.highlightEnderChests);
        AUTO_TAKE.setBooleanValue(c.autoTake);
        KEEP.setIntegerValue(c.autoTakeKeep);
        LAYOUT.setOptionListValue(new Choice<>("layout", c.layout));
        COLUMN.setOptionListValue(new Choice<>("column", c.column));
        FORMAT.setOptionListValue(new Choice<>("format", c.format));
        HIDE.setBooleanValue(c.hideFulfilledGroups);
        COMMAND_LINE.setBooleanValue(c.commandLine);
        LIST_FOLDER.setValueFromString(c.listFolder);
        GROUPS_FILE.setValueFromString(c.groupsFile);
        loading = false;
    }

    /** Copies the options into the mod's config and saves it. */
    private static void apply() {
        ModConfig c = StackSquingClient.config();
        c.highlightContainers = HIGHLIGHT.getBooleanValue();
        c.highlightColor = COLOR.getIntegerValue();
        c.highlightEnderChests = ENDER.getBooleanValue();
        c.autoTake = AUTO_TAKE.getBooleanValue();
        c.autoTakeKeep = KEEP.getIntegerValue();
        c.layout = SettingsTab.<BookLayout>chosen(LAYOUT);
        c.column = SettingsTab.<QuantityColumn>chosen(COLUMN);
        c.format = SettingsTab.<QuantityFormat>chosen(FORMAT);
        c.hideFulfilledGroups = HIDE.getBooleanValue();
        c.commandLine = COMMAND_LINE.getBooleanValue();
        c.listFolder = LIST_FOLDER.getStringValue().trim();
        c.groupsFile = GROUPS_FILE.getStringValue().trim();
        StackSquingClient.saveConfig();

        GroupStore groups = StackSquingClient.groups();
        Path groupsPath = c.resolvedGroupsFile();
        if (!groupsPath.equals(groups.configPath())) {
            groups.setConfigPath(groupsPath);
            groups.load();
        }
        StackSquingClient.state().refresh();
    }
}
