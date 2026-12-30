package com.flapjackpants.stacksquing.core;

public final class MaterialItem {
    public String name = "";
    public int total, missing, available;
    /** Raw items already gathered; 0 whenever fulfilled. */
    public int partial;
    public boolean fulfilled;
    /** Items counted in the fulfillment area; never written to the file. */
    public int stored;
    public int lineIndex = -1;
    public String originalLine = "";

    public int remaining() {
        return fulfilled ? 0 : Math.max(0, missing - partial - stored);
    }

    public boolean done() {
        return fulfilled || missing > 0 && remaining() == 0;
    }
}
