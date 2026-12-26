package com.he.vantuz.module.combat;

import java.util.List;

record PlacementRank(double distance, double dealt, double self) {
    static boolean inRange(double distance, double limit) {
        return Double.isFinite(distance) && Double.isFinite(limit) && distance >= 0 && distance <= limit;
    }

    double value(String mode) {
        return switch (mode) {
            case "Closest" -> -distance;
            case "Damage" -> dealt;
            default -> dealt - self - distance;
        };
    }

    static int select(List<PlacementRank> options, String mode, boolean preferNearest) {
        double top = Double.NEGATIVE_INFINITY;
        for (var option : options) {
            double value = option.value(mode);
            if (Double.isFinite(value)) top = Math.max(top, value);
        }
        // Keep the tolerance relative to the global best, independent of scan order.
        double tolerance = preferNearest && !"Closest".equals(mode) ? 1 : 0;
        int best = -1;
        for (int i = 0; i < options.size(); i++) {
            var next = options.get(i);
            double value = next.value(mode);
            if (!Double.isFinite(value) || value < top - tolerance) continue;
            if (best < 0 || next.betterThan(options.get(best), mode, preferNearest)) best = i;
        }
        return best;
    }

    private boolean betterThan(PlacementRank other, String mode, boolean preferNearest) {
        if (preferNearest && distance != other.distance) return distance < other.distance;
        if (value(mode) != other.value(mode)) return value(mode) > other.value(mode);
        return dealt - self > other.dealt - other.self;
    }
}
