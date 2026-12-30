package com.flapjackpants.stacksquing.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class DisplayOrder {
    private DisplayOrder() {
    }

    private static final class Counters {
        int item = 1;
        int group = 1;
        int supergroup = 1;
    }

    private static DisplayRow separator() {
        return new DisplayRow(DisplayRowKind.SEPARATOR, 0, "", 0, -1, false, null, null);
    }

    private static int sumQuantity(Iterable<Integer> indices, MaterialList list, QuantityColumn column) {
        int total = 0;
        for (int idx : indices) {
            MaterialItem item = list.items.get(idx);
            if (item.done()) {
                continue;
            }
            total += Format.quantityFor(item, column);
        }
        return total;
    }

    private static List<Integer> matchingIndices(MaterialList list, GroupStore groups, ItemGroup group) {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < list.items.size(); i++) {
            if (groups.matches(group, list.items.get(i).name)) {
                indices.add(i);
            }
        }
        return indices;
    }

    private static boolean fullyFulfilled(Iterable<Integer> indices, MaterialList list) {
        boolean any = false;
        for (int idx : indices) {
            any = true;
            if (!list.items.get(idx).done()) {
                return false;
            }
        }
        return any;
    }

    private static boolean appendGroupBlock(List<DisplayRow> rows, MaterialList list, GroupStore groups,
                                            ItemGroup group, Supergroup supergroup, QuantityColumn column,
                                            boolean hideFulfilled, Set<String> pinned, Counters n) {
        List<Integer> members = matchingIndices(list, groups, group);
        if (members.isEmpty()) {
            return false;
        }
        if (hideFulfilled && fullyFulfilled(members, list)) {
            return false;
        }
        rows.add(new DisplayRow(DisplayRowKind.GROUP_HEADER, n.group++, group.name,
                sumQuantity(members, list, column), -1, false, group, supergroup));
        for (int idx : members) {
            MaterialItem item = list.items.get(idx);
            if (pinned.contains(item.name)) {
                continue;
            }
            rows.add(new DisplayRow(DisplayRowKind.ITEM, n.item++, item.name,
                    Format.quantityFor(item, column), idx, item.done(), group, supergroup));
        }
        return true;
    }

    private static boolean itemInEnabledGroups(MaterialList list, GroupStore groups, int itemIndex) {
        for (ItemGroup g : groups.enabledGroupsSorted()) {
            if (groups.matches(g, list.items.get(itemIndex).name)) {
                return true;
            }
        }
        return false;
    }

    private static boolean itemInEnabledSupergroups(MaterialList list, GroupStore groups, int itemIndex) {
        for (Supergroup s : groups.enabledSupergroupsSorted()) {
            for (ItemGroup member : groups.matchingMemberGroups(s)) {
                if (groups.matches(member, list.items.get(itemIndex).name)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** pinned: item names listed first instead of in their usual place; group totals still count them. */
    public static List<DisplayRow> build(MaterialList list, GroupStore groups, QuantityColumn column,
                                         boolean hideFulfilledGroups, Set<String> pinned) {
        List<DisplayRow> rows = new ArrayList<>();
        Counters n = new Counters();

        for (int i = 0; i < list.items.size(); i++) {
            MaterialItem item = list.items.get(i);
            if (pinned.contains(item.name)) {
                rows.add(new DisplayRow(DisplayRowKind.ITEM, n.item++, item.name,
                        Format.quantityFor(item, column), i, item.done(), null, null));
            }
        }
        if (!rows.isEmpty()) {
            rows.add(separator());
        }

        List<Supergroup> enabledSupergroups = groups.enabledSupergroupsSorted();
        List<ItemGroup> enabledGroups = groups.enabledGroupsSorted();
        Set<String> claimed = new HashSet<>();
        for (Supergroup s : enabledSupergroups) {
            for (ItemGroup member : groups.matchingMemberGroups(s)) {
                claimed.add(member.name);
            }
        }
        boolean anyBlocks = !enabledSupergroups.isEmpty() || !enabledGroups.isEmpty();

        boolean anyUngrouped = false;
        for (int i = 0; i < list.items.size(); i++) {
            if (pinned.contains(list.items.get(i).name) || itemInEnabledGroups(list, groups, i)
                    || itemInEnabledSupergroups(list, groups, i)) {
                continue;
            }
            MaterialItem item = list.items.get(i);
            rows.add(new DisplayRow(DisplayRowKind.ITEM, n.item++, item.name,
                    Format.quantityFor(item, column), i, item.done(), null, null));
            anyUngrouped = true;
        }

        if (anyUngrouped && anyBlocks) {
            rows.add(separator());
        }

        for (Supergroup s : enabledSupergroups) {
            List<ItemGroup> members = groups.matchingMemberGroups(s);
            Set<Integer> unique = new TreeSet<>();
            for (ItemGroup member : members) {
                unique.addAll(matchingIndices(list, groups, member));
            }
            if (unique.isEmpty()) {
                continue;
            }
            if (hideFulfilledGroups && fullyFulfilled(unique, list)) {
                continue;
            }

            int start = rows.size();
            rows.add(new DisplayRow(DisplayRowKind.SUPERGROUP_HEADER, n.supergroup++, s.name,
                    sumQuantity(unique, list, column), -1, false, null, s));

            boolean anyMemberShown = false;
            for (ItemGroup member : members) {
                if (appendGroupBlock(rows, list, groups, member, s, column, hideFulfilledGroups, pinned, n)) {
                    anyMemberShown = true;
                }
            }

            if (!anyMemberShown) {
                rows.subList(start, rows.size()).clear();
                n.supergroup--;
                continue;
            }
            if (anyBlocks) {
                rows.add(separator());
            }
        }

        for (ItemGroup g : enabledGroups) {
            if (claimed.contains(g.name)) {
                continue;
            }
            if (!appendGroupBlock(rows, list, groups, g, null, column, hideFulfilledGroups, pinned, n)) {
                continue;
            }
            if (anyBlocks) {
                rows.add(separator());
            }
        }

        if (!rows.isEmpty() && rows.get(rows.size() - 1).kind() == DisplayRowKind.SEPARATOR) {
            rows.remove(rows.size() - 1);
        }
        return rows;
    }
}
