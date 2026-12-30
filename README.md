# stackSquing

Client-only Fabric mod for Litematica material lists. It shows the list as a book and quill that you run with the mouse: click items off, drag amounts, and drag items into groups. It also highlights containers that hold what you still need, can take those items for you, and counts everything stored in an area you select.

## Requirements

- Minecraft 26.4 or 26.4.1
- Fabric Loader 0.20.1+
- Fabric API
- Litematica 0.30.1+
- MaLiLib 0.31.1+

## Build

```bash
./gradlew build
```

Copy `build/libs/stacksquing-1.0.0.jar` into `.minecraft/mods`.

## Use

- Press `B` (rebindable under Controls -> stackSquing) to open the book. No book item is needed.
- Press `B` with a chest, shulker box, hopper, dispenser, inventory, crafting table or furnace open to show the book beside it. The GUI scale drops so the recipe book and side book fit together.
- The mouse wheel and PageUp/PageDown scroll. Esc or `B` closes the book. Long item names scroll.

### Mouse

| Input | Result |
|---|---|
| Click an item | Mark it fulfilled, or clear the mark |
| Drag an item's **amount** up or down | Add to or subtract from the amount gathered. Hold Shift for whole stacks |
| Drag an item's **icon or name** onto a group | Add it to that group |
| Drag a group's header onto a supergroup | Add it to that supergroup |
| Drag either one to the ungrouped area | Remove it from the group it was dragged from |
| Right click a row | Menu for that item, group or supergroup |
| Right click an empty part of the page | The bottom buttons as a menu (also under "Book..." in row menus) |

Dropping something that is already in another group asks whether to **Move here only** (leave every other enabled group) or **Copy here** (stay in the old ones too).

The buttons at the bottom, from left to right:

- **Paper**: open another material list, newest first
- **Bookshelf**: edit, turn on or off, and delete groups and supergroups
- **Chest**: new group. Drop an item on it to start the group with that item
- **Ender chest**: new supergroup. Drop a group on it to start with that group
- **Ender pearl / eye**: show or hide finished groups

Fulfilled items are saved in the material list file: a plain `a` at the end of the row, or `a <count>` for a part of it.

### Material list files

Litematica writes a **new timestamped file** on each export (e.g. `material_list_2026-07-14_23.17.52.txt`). Pick the new one with the paper button. If no list is open yet, the newest one opens when you join a world. If the open file changes on disk, it is read again before anything is saved, so old data never overwrites a new export.

### Highlighted containers

Chests, barrels, shulker boxes, hoppers, dispensers and droppers that hold an item you still need are outlined, also through walls. Items inside shulker boxes and bundles count, so a chest with a needed shulker box is outlined too. Ender chests have their own setting.

In an open container, needed items (and shulker boxes with needed items inside) get a red background, and their rows move to the top of the book beside it.

In singleplayer, loaded containers are read directly. On a server the mod only knows what a container held **when you last closed it**, so open each one once. Changes made by other players or hoppers show up the next time you open it.

### Auto-take

Off by default. When you open a container, the items you still need are moved into your inventory, minus what you already carry. "Keep per stack" is how many items stay in every stack that is taken from: with 5 stacks of stone and a value of 1, one stone stays in each of the 5 slots. Items that do not stack are therefore only taken with a value of 0.

Auto-take leaves shulker boxes with items inside alone, does not take from inside them, and never runs in the fulfillment area. Some servers forbid automated looting.

### Fulfillment area

Everything stored in this area counts as gathered.

1. Switch Litematica's tool mode to **Fulfillment Area** and select the area as in Area Selection mode. After two seconds in the mode, the selection becomes the area.
2. Put items into containers inside it. They are subtracted from the list when you close the container, including the contents of shulker boxes.
3. Take items out again and they are back on the list, and containers that hold them are highlighted again.

The area stays active in every other tool mode and is saved per world and dimension. While in the Fulfillment Area mode, changing the selection changes the area and removing its boxes clears it. Containers in the area are never highlighted. Ender chests do not count.

### Limits

- Items are matched by display name, as in the exported list. Different items with the same name count as one.
- Chest minecarts and chest boats are not tracked.
- Servers behind one proxy address share their remembered containers.

## Groups

Groups are saved at `~/.config/stackSquing/groups.json` by default. An item belongs to a group when it matches the group's terms. Multiple `include` terms match if **any** term appears in the item name (e.g. `include:iron,anvil` matches both Iron Chain and Anvil). Terms may contain spaces (`include:light blue,blue wool`); commas separate terms. `exclude` terms still disqualify a match, unless a longer matching include term contains the exclude term (e.g. `include:light blue exclude:light` keeps Light Blue Wool).

A term that starts with `=` matches one whole name only: `=Oak Planks` does not match Dark Oak Planks. Dragging items uses these terms, and they win over the others.

When groups are enabled, matching items are shown in consecutive blocks with a summary row at the top of each group. Items that are not in any enabled group appear first. Items can appear in multiple groups; fulfilling any listing marks all copies as fulfilled and removes their quantity from group totals. Fully fulfilled groups are hidden by default. Groups that belong to an enabled supergroup are only shown inside that supergroup.

Supergroups nest matching groups under one total (each item counted once, fulfilled items excluded). Their terms match **group names**, not item names.

## Optional command line

Turn on **Command line** in the settings to get a prompt at the bottom of the book instead of the buttons, and numbered items. The mouse still works. Type `help` for the full list, Up/Down recall history, `q` closes the book.

### Files

- `reload` — re-read the current file, or switch to a newer `material_list_*.txt` in the same folder
- `latest` — load the newest `material_list_*.txt` in the list folder
- `files` — list material lists in the list folder, newest first
- `open <n>` — open file n from the `files` list
- `open <path>` — open a file or directory (relative paths use the list folder)

### Quantity column

- `total` — show Total column
- `missing` — show Missing column (default)
- `available` — show Available column
- `need` — show still need after inventory (`max(0, missing − available)`)

### Quantity format

- `raw` — plain item counts
- `css` — chests/stacks/items, using each item's real max stack size (`5c+5s+10` for 8970 of a 64-stack item; signs/eggs/etc. use 16 per stack; unstackable items use chest slots of 27 with no `s` component)

### Groups

- `groups` — list saved groups and on/off state
- `group add Deepslate include:deepslate`
- `group edit Deepslate include:brick exclude:cracked`
- `group add Oak include:oak exclude:dark`
- `group add Blues include:light blue,blue wool`
- `group on Deepslate` / `group off Deepslate`
- `group rename Deepslate DeepslateBlocks`
- `group remove Deepslate`
- `group order Deepslate 0`

### Supergroups

- `supergroups` — list saved supergroups and on/off state
- `supergroup add smelting include:glass,terracotta,nether`
- `supergroup edit wood include:oak,birch exclude:dark`
- `supergroup on Stone` / `supergroup off Stone`
- `supergroup rename Stone Rock`
- `supergroup remove Stone`
- `supergroup order Stone 0`

### Fulfillment

Items are numbered in display order. Mark an item fulfilled (strikes through in the book and appends `a` to the line in the file):

- `fulfill 3` or `a 3`
- `fulfill 14-24` or `a 14-24` — mark items 14 through 24 inclusive
- `unfulfill 3` or `u 3`
- `unfulfill 14-24` or `u 14-24` — clear fulfillment for a range

Partial fulfillment subtracts an amount from the Missing (and Need) column and writes `a <raw count>` at the end of the row. Amounts may be raw counts or use stacks/chests for that item (`2s`, `1c`, `2s+3`, `2s 3`). Repeated partials add up; once the amount reaches the item's Missing count the row becomes a plain `a`.

- `a 4, 450` — mark 450 of item 4 gathered
- `a 4, 2s+3` — mark 2 stacks + 3 gathered
- `u 4, 100` — un-add 100 (from a fully fulfilled item this leaves `a <missing − 100>`)
- `u 4` — clears both full and partial fulfillment

### Display

- `overview` — show every saved supergroup and group (on/off state, include/exclude terms, membership) without any items
- `hidefulfilled on` — hide groups/supergroups when all their items are fulfilled (default)
- `hidefulfilled off` — keep showing fully fulfilled groups
- `up` / `down` — scroll one row

## Settings

Open Litematica's settings and choose the **stackSquing** tab.

- Highlight containers, highlight color, highlight ender chests
- Auto-take needed items, and how many to keep per stack
- Single page or two-page spread (falls back to single page on narrow windows)
- Quantity column and format
- Hide finished groups
- Command line
- List folder (default `.minecraft/config/litematica`)
- Groups file (default `~/.config/stackSquing/groups.json`)

Settings are saved in `config/stacksquing.json`, remembered container contents and areas in `config/stacksquing/storage/`.

## Example

`examples/sample_material_list.txt` is a sample Litematica export. Copy it into the list folder and open it from the book.
