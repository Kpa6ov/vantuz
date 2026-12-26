package com.he.vantuz.module.extras;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;

/** State for one physically-held brush. No pending clicks, queues or global slot IDs. */
final class TransferDrag {
    record Cell(int id, int left, int top) {}
    record Hit(int id, double entry, double probe) {}
    interface Sample { void at(int id, double x, double y); }

    record Frame(Object screen, Object handler, Object player, Object world,
                 int originX, int originY, int width, int height) {
        boolean matches(Frame other) {
            return other != null && screen == other.screen && handler == other.handler
                    && player == other.player && world == other.world && originX == other.originX
                    && originY == other.originY && width == other.width && height == other.height;
        }
    }

    private Object source;
    private List<Cell> cells = List.of();
    private final BitSet visited = new BitSet();
    private double lastX, lastY;
    private long epoch;

    void start(Object source, int first, double x, double y, List<Cell> cells) {
        clear();
        if (source == null || first < 0 || !Double.isFinite(x) || !Double.isFinite(y)) return;
        this.source = source;
        this.cells = List.copyOf(cells);
        lastX = x;
        lastY = y;
        visited.set(first); // The press has already produced its one vanilla QUICK_MOVE.
    }

    boolean claim(Object inventory, int id) {
        if (source == null || source != inventory || id < 0 || visited.get(id)) return false;
        visited.set(id);
        return true;
    }

    boolean visit(double x, double y, Sample callback) {
        if (source == null) return false;
        double dx = x - lastX, dy = y - lastY;
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || Math.max(Math.abs(dx), Math.abs(dy)) > 1024) {
            clear();
            return false;
        }
        if (dx == 0 && dy == 0) return true;
        double ox = lastX, oy = lastY;
        lastX = x;
        lastY = y;
        var hits = new ArrayList<Hit>();
        for (Cell cell : cells) {
            if (visited.get(cell.id)) continue;
            // Clip the segment against vanilla's 18x18 half-open hit rectangle. Unlike
            // equidistant sampling, this catches even a very short slice across a corner.
            double lo = 0, hi = 1;
            if (dx == 0) {
                if (ox < cell.left || ox >= cell.left + 18) continue;
            } else {
                double a = (cell.left - ox) / dx, b = (cell.left + 18 - ox) / dx;
                lo = Math.max(lo, Math.min(a, b)); hi = Math.min(hi, Math.max(a, b));
            }
            if (dy == 0) {
                if (oy < cell.top || oy >= cell.top + 18) continue;
            } else {
                double a = (cell.top - oy) / dy, b = (cell.top + 18 - oy) / dy;
                lo = Math.max(lo, Math.min(a, b)); hi = Math.min(hi, Math.max(a, b));
            }
            if (lo > hi) continue;
            double mid = (lo + hi) / 2, px = ox + mid * dx, py = oy + mid * dy;
            if (px >= cell.left && px < cell.left + 18 && py >= cell.top && py < cell.top + 18) {
                hits.add(new Hit(cell.id, lo, mid));
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::entry).thenComparingDouble(Hit::probe));
        long token = epoch;
        for (Hit hit : hits) {
            if (token != epoch) return false;
            callback.at(hit.id, ox + hit.probe * dx, oy + hit.probe * dy);
        }
        return token == epoch;
    }

    void clear() {
        epoch++;
        source = null;
        cells = List.of();
        visited.clear();
    }
}
