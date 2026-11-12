package io.github.shyu.retrotaxi;

final class Meter {
    static final int BASE = 2400;
    static final int ROUND_SECONDS = 45;
    static final int[] SPEEDS = {0, 20, 40, 60, 80};
    static final int[] TARGETS = {3400, 3900, 4700, 5200, 5800, 6300, 7200};
    static final String[] LABELS = {"빈차", "주행", "할증", "복합", "지불"};
    static final int STEP = 100;

    int mode, speed = 2, target, score, best;
    double seconds, km, waiting;

    void reset() {
        mode = target = score = 0;
        speed = 2;
        seconds = km = waiting = 0;
    }

    void challenge(int index) {
        reset();
        target = TARGETS[(index % TARGETS.length + TARGETS.length) % TARGETS.length];
        mode = 1;
    }

    boolean running() { return mode >= 1 && mode <= 3; }
    int velocity() { return running() ? SPEEDS[speed] : 0; }

    int fare() {
        if (mode == 0) return 0;
        int steps = (int) (Math.max(0, km - 1.0) / 0.125 + waiting / 4.0);
        return BASE + STEP * steps;
    }

    int total() {
        int surcharge = mode == 2 || mode == 5 ? 20 : mode == 3 || mode == 6 ? 40 : 0;
        int base = fare();
        return base + base * surcharge / 100;
    }
    int visibleMode() { return Math.min(4, mode); }
    int countdown() { return (int) Math.ceil(Math.max(0, ROUND_SECONDS - seconds)); }

    void select(int key) {
        if (key == 0) { reset(); return; }
        if (key == 4) { settle(); return; }
        if (!running()) reset();
        mode = key;
    }

    void tick(double deltaSeconds) {
        if (!running() || deltaSeconds <= 0) return;
        double elapsed = target == 0 ? deltaSeconds : Math.min(deltaSeconds, ROUND_SECONDS - seconds);
        seconds += elapsed;
        if (velocity() == 0) waiting += elapsed;
        else km += velocity() * elapsed / 450.0; // 8x arcade pace; no GPS or real tariff.
        if (target != 0 && seconds >= ROUND_SECONDS) settle();
    }

    void settle() {
        if (!running()) return;
        mode += 3; // Retain the chosen surcharge on the receipt.
        if (target != 0) {
            score = Math.max(0, 100 - (Math.abs(total() - target) + 9) / 10);
            best = Math.max(score, best);
        }
    }
}
