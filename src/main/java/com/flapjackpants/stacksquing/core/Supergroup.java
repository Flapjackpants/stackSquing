package com.flapjackpants.stacksquing.core;

import java.util.List;

/** Same filter as an item group, but its terms match group names. */
public final class Supergroup extends ItemGroup {
    public Supergroup() {
    }

    public Supergroup(String name, List<String> include, List<String> exclude, boolean enabled, int order) {
        super(name, include, exclude, enabled, order);
    }
}
