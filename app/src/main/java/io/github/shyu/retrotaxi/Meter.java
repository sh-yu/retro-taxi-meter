package io.github.shyu.retrotaxi;

import java.time.Instant;
import java.time.ZoneId;

final class Meter {
    static final double BASE_METERS = 1600, STEP_METERS = 131, STEP_SECONDS = 30;
    static final double LOW_KMH = 15.72;
    static final String[] LABELS = {"빈차", "주행", "할증", "복합", "지불"};
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    boolean active, settled, hasFix, cityOutside, incomplete;
    int base, added, band;
    double kmh, meters, lowSeconds, seconds, effectiveMeters, stepProgress, stepWon;

    static int nightBand(long epochMillis) {
        int hour = Instant.ofEpochMilli(epochMillis).atZone(SEOUL).getHour();
        return hour >= 23 || hour < 2 ? 40 : hour == 22 || hour < 4 ? 20 : 0;
    }

    void start(long epochMillis) {
        reset(); active = true; band = nightBand(epochMillis);
        base = band == 40 ? 6700 : band == 20 ? 5800 : 4800;
    }

    void reset() {
        active = settled = hasFix = cityOutside = incomplete = false;
        base = added = band = 0;
        kmh = meters = lowSeconds = seconds = effectiveMeters = stepProgress = stepWon = 0;
    }

    void observe(double distance, double seconds, double speedKmh, long sampleTime) {
        if (!active) return;
        hasFix = true; kmh = speedKmh; band = nightBand(sampleTime);
        boolean low = speedKmh < LOW_KMH;
        meters += distance;
        if (low) lowSeconds += seconds;
        double effective = distance + (low ? seconds * STEP_METERS / STEP_SECONDS : 0);
        double before = Math.max(0, effectiveMeters - BASE_METERS);
        effectiveMeters += effective;
        double increment = Math.max(0, effectiveMeters - BASE_METERS) - before;
        int rate = 100 + band + (cityOutside ? 20 : 0);
        while (increment > 1e-8) {
            double part = Math.min(STEP_METERS - stepProgress, increment);
            stepProgress += part;
            stepWon += part / STEP_METERS * rate;
            increment -= part;
            if (stepProgress >= STEP_METERS - 1e-8) {
                added += (int) Math.round(stepWon);
                stepProgress = stepWon = 0;
            }
        }
    }

    void loseFix() {
        if (hasFix) incomplete = true;
        hasFix = false; kmh = 0;
    }

    void finish() {
        if (active) { incomplete |= !hasFix; active = false; settled = true; kmh = 0; }
    }
    int fare() { return base + added; }
    int total() { return settled ? ((fare() + 5) / 10) * 10 : fare(); }
    int visibleMode() { return settled ? 4 : !active ? 0 : cityOutside && band != 0 ? 3 : cityOutside || band != 0 ? 2 : 1; }
}
