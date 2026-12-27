package com.he.vantuz.module.movement;

/** Isolated JavaExec: the pure enable rule of Sprint, without a running client. */
public final class SprintCheck {
    private SprintCheck() {
    }

    public static void main(String[] args) {
        // Disabled module never injects the sprint bit.
        check(false, false, true, false, false, false, 20f, 6, false);
        // Forward mode mirrors the vanilla start condition: only forward and only above the threshold.
        check(true, false, true, false, false, false, 10f, 6, true);
        check(true, false, false, false, false, false, 10f, 6, false);
        check(true, false, true, true, false, false, 10f, 6, true);
        check(true, false, true, false, false, false, 6f, 6, false);
        check(true, false, true, false, false, false, 20f, 20, false);
        // AllDirections: any WASD axis counts, zero input and low food still do not.
        check(true, true, false, true, false, false, 10f, 6, true);
        check(true, true, false, false, true, false, 10f, 6, true);
        check(true, true, false, false, false, true, 10f, 6, true);
        check(true, true, true, false, false, false, 10f, 6, true);
        check(true, true, false, false, false, false, 10f, 6, false);
        check(true, true, true, false, false, false, 5f, 6, false);
        check(false, true, true, false, false, false, 20f, 0, false);
        System.out.println("SprintCheck: 13 enable-rule scenarios passed");
    }

    private static void check(boolean enabled, boolean allDirections,
                              boolean forward, boolean backward, boolean left, boolean right,
                              float food, double threshold, boolean expected) {
        boolean actual = Sprint.wantsSprint(enabled, allDirections, forward, backward, left, right, food, threshold);
        if (actual != expected) {
            throw new AssertionError("Sprint.wantsSprint(" + enabled + ", " + allDirections + ", "
                    + forward + ", " + backward + ", " + left + ", " + right + ", "
                    + food + ", " + threshold + ") = " + actual + ", wanted " + expected);
        }
    }
}
