package com.he.vantuz.module.combat;

/** Action is released once, only after vanilla reconciles the predicted block with the server. */
final class AnchorSequence {
    enum Step { IDLE, WAIT_EMPTY, CHARGE, WAIT_CHARGED, USE }
    private Step step = Step.IDLE;
    private int remaining;

    void start() {
        step = Step.WAIT_EMPTY;
        remaining = 20;
    }

    void confirm(int charges) {
        step = switch (step) {
            case WAIT_EMPTY, CHARGE -> charges == 0 ? Step.CHARGE : Step.IDLE;
            case WAIT_CHARGED, USE -> charges == 1 ? Step.USE : Step.IDLE;
            case IDLE -> Step.IDLE;
        };
    }

    Step tick() {
        if (--remaining < 0) step = Step.IDLE;
        Step result = step;
        if (step == Step.CHARGE) {
            step = Step.WAIT_CHARGED;
            remaining = 20;
        } else if (step == Step.USE) {
            step = Step.IDLE;
        }
        return result;
    }

    void cancel() {
        step = Step.IDLE;
    }
}
