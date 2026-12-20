package de.duckclient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class Waypoints {
    public record Point(int x, int y, int z) {
        @Override public String toString() { return x + ", " + y + ", " + z; }
    }

    private static final List<Point> POINTS = new ArrayList<>();
    private Waypoints() {}

    public static void add(int x, int y, int z) { POINTS.add(new Point(x, y, z)); }
    public static void removeLast() {
        if (!POINTS.isEmpty()) POINTS.remove(POINTS.size() - 1);
    }
    public static List<Point> all() { return Collections.unmodifiableList(POINTS); }
}
