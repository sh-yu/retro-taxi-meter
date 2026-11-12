package io.github.shyu.retrotaxi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;
import java.util.Random;

public class MainActivity extends Activity {
    static final int INK = 0xffe9f1f2, MUTED = 0xffa5b3bc, BG = 0xff0c1117;
    private final Meter meter = new Meter();
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private SharedPreferences settings;
    private FrameLayout viewport;
    private MeterDisplay display;
    private TextView guide;
    private Button challenge, result;
    private final Button[] modeKeys = new Button[5], speedKeys = new Button[5];
    private Era era;
    private boolean wide;
    private int screenDp = 400, heightDp = 800, lastDisplayedBest;
    private long lastTick;

    protected boolean parkedGame() { return false; }

    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            int oldMode = meter.mode;
            if (meter.running()) meter.tick((now - lastTick) / 1000.0);
            lastTick = now;
            if (oldMode != meter.mode) updateControls();
            if (meter.running() && display != null) display.invalidate();
            clock.postDelayed(this, 75);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("arcade", MODE_PRIVATE);
        int ordinal = settings.getInt("era", 1);
        era = Era.values()[Math.max(0, Math.min(ordinal, Era.values().length - 1))];
        meter.best = lastDisplayedBest = settings.getInt("best", 0);
        if (state != null) {
            meter.mode = state.getInt("mode"); meter.speed = state.getInt("speed", 2);
            meter.target = state.getInt("target"); meter.score = state.getInt("score");
            meter.seconds = state.getDouble("seconds"); meter.km = state.getDouble("km");
            meter.waiting = state.getDouble("waiting");
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        viewport = new FrameLayout(this);
        root.addView(viewport, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            } else v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        viewport.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r <= l || b <= t) return;
            int width = Math.round((r - l) / getResources().getDisplayMetrics().density);
            int height = Math.round((b - t) / getResources().getDisplayMetrics().density);
            boolean landscape = width >= 620 && r - l > (b - t) * 1.16f;
            if (display == null || landscape != wide || Math.abs(width - screenDp) >= 16
                    || (landscape && Math.abs(height - heightDp) >= 16)) {
                screenDp = width; heightDp = height; wide = landscape; render();
            }
        });
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        lastTick = SystemClock.elapsedRealtime();
        clock.post(pulse);
    }

    @Override protected void onPause() { clock.removeCallbacks(pulse); super.onPause(); }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("mode", meter.mode); out.putInt("speed", meter.speed);
        out.putInt("target", meter.target); out.putInt("score", meter.score);
        out.putDouble("seconds", meter.seconds); out.putDouble("km", meter.km);
        out.putDouble("waiting", meter.waiting);
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private TextView label(String value, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable surface(int top, int bottom, int line, float radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        d.setCornerRadius(dp(radius)); d.setStroke(dp(1), line); return d;
    }

    private Button key(String value, int top, int bottom, int border, int fg, float radius) {
        Button b = new Button(this);
        b.setAllCaps(false); b.setText(value); b.setTextColor(fg); b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD); b.setGravity(Gravity.CENTER);
        b.setPadding(dp(3), 0, dp(3), 0);
        b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x6668f2cb), surface(top, bottom, border, radius), null));
        if (Build.VERSION.SDK_INT >= 26) b.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        return b;
    }

    private void gap(LinearLayout parent, int height) { parent.addView(new View(this), -1, dp(height)); }

    private void render() {
        viewport.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setClipToPadding(false);
        viewport.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout wrapper = column(); wrapper.setGravity(Gravity.CENTER);
        boolean shortWide = wide && heightDp < 400;
        wrapper.setPadding(dp(wide ? 18 : 15), dp(shortWide ? 3 : wide ? 6 : 18),
                dp(wide ? 18 : 15), dp(shortWide ? 3 : wide ? 6 : 18));
        scroll.addView(wrapper, -1, -2);
        LinearLayout frame = column();
        wrapper.addView(frame, Math.min(dp(wide ? 1060 : 550), dp(screenDp - (wide ? 36 : 30))), -2);

        LinearLayout header = row();
        LinearLayout title = column();
        TextView eyebrow = label("RETRO TAXI  /  ARCADE", 10, era.accent, true);
        eyebrow.setLetterSpacing(.15f);
        if (!wide) { title.addView(eyebrow); gap(title, 6); }
        title.addView(label("택시미터 아케이드", wide ? 21 : 25, INK, true));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button help = key("?", 0xff1b2630, 0xff121c25, 0xff304151, INK, 12);
        help.setContentDescription("사용 방법"); help.setOnClickListener(v -> showHelp());
        header.addView(help, dp(48), dp(48)); frame.addView(header);
        gap(frame, wide ? 5 : 15);

        LinearLayout themes = row();
        for (Era item : Era.values()) {
            boolean active = era == item;
            Button tab = key(item.year + "년대", active ? 0xff1d3a3b : 0xff1b2630,
                active ? 0xff112527 : 0xff121a22, active ? era.accent : 0xff303c47,
                active ? era.accent : INK, 9);
            tab.setSelected(active);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (item != Era.NINETIES) p.setMarginStart(dp(6));
            themes.addView(tab, p);
            tab.setOnClickListener(v -> {
                if (era == item) return;
                era = item; settings.edit().putInt("era", era.ordinal()).apply(); render();
            });
        }
        frame.addView(themes);
        gap(frame, wide ? 6 : 13);

        LinearLayout shell = column();
        shell.setPadding(dp(10), dp(7), dp(10), dp(10));
        shell.setBackground(surface(era.shellTop, era.shellBottom, era.trim, 16));
        LinearLayout badge = row();
        int badgeInk = era == Era.NOUGHTS ? 0xff14252c : 0xffeef2f3;
        TextView model = label(era.model, 11, badgeInk, true); model.setLetterSpacing(.12f);
        badge.addView(model, new LinearLayout.LayoutParams(0, dp(22), 1)); model.setGravity(Gravity.CENTER_VERTICAL);
        badge.addView(label(era.name + "   ◉", 11, badgeInk, true));
        shell.addView(badge);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        display = new MeterDisplay(this, meter, era);
        int displayHeight = wide ? (shortWide ? 144 : 172) : screenDp < 370 ? 188 : 215;
        panel.addView(display, wide ? new LinearLayout.LayoutParams(0, dp(displayHeight), 1)
                : new LinearLayout.LayoutParams(-1, dp(displayHeight)));

        LinearLayout controls = column();
        if (wide) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(screenDp >= 820 ? 330 : 270), -2);
            p.setMarginStart(dp(9)); panel.addView(controls, p);
        } else { gap(panel, 9); panel.addView(controls, -1, -2); }

        LinearLayout modes = row();
        for (int i = 0; i < modeKeys.length; i++) {
            int which = i;
            Button b = key(Meter.LABELS[i], era.keys[i], shade(era.keys[i], .73f), 0x8affffff, 0xff121921,
                era == Era.TENS ? 4 : 20);
            b.setOnClickListener(v -> mode(which));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (i > 0) p.setMarginStart(dp(4)); modes.addView(b, p); modeKeys[i] = b;
        }
        controls.addView(modes);
        gap(controls, 7);
        TextView speedLabel = label("가상 속도  /  km/h", 10, badgeInk, true); speedLabel.setLetterSpacing(.12f);
        controls.addView(speedLabel); gap(controls, 5);
        LinearLayout speeds = row();
        for (int i = 0; i < speedKeys.length; i++) {
            int which = i;
            Button b = key(Integer.toString(Meter.SPEEDS[i]), 0xff26323a, 0xff111920, 0xff566872, INK, 7);
            b.setContentDescription("가상 속도 " + Meter.SPEEDS[i] + "킬로미터 매시");
            b.setOnClickListener(v -> { meter.speed = which; updateControls(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
            if (i > 0) p.setMarginStart(dp(4)); speeds.addView(b, p); speedKeys[i] = b;
        }
        controls.addView(speeds);
        if (wide) controls.setGravity(Gravity.CENTER_VERTICAL);
        shell.addView(panel); frame.addView(shell);

        gap(frame, wide ? 7 : 13);
        LinearLayout actions = row();
        challenge = key("목표 요금 게임", 0xff193638, 0xff102326, era.accent, era.accent, 9);
        challenge.setOnClickListener(v -> {
            if (meter.target != 0 && meter.running()) meter.reset();
            else {
                int index = random.nextInt(Meter.TARGETS.length);
                if (Meter.TARGETS[index] == meter.target) index++;
                meter.challenge(index); lastTick = SystemClock.elapsedRealtime();
            }
            updateControls();
        });
        result = key("요금표", 0xff1b2630, 0xff121a22, 0xff303c47, INK, 9);
        result.setOnClickListener(v -> showReceipt());
        actions.addView(challenge, new LinearLayout.LayoutParams(0, dp(48), 2));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(48), 1);
        rp.setMarginStart(dp(6)); actions.addView(result, rp); frame.addView(actions);
        gap(frame, wide ? 6 : 12);
        guide = label("", 12, MUTED, false); guide.setLineSpacing(dp(3), 1f);
        guide.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        frame.addView(guide);
        updateControls();
    }

    private static int shade(int color, float k) {
        return Color.rgb((int)(Color.red(color)*k), (int)(Color.green(color)*k), (int)(Color.blue(color)*k));
    }

    private void mode(int which) {
        if (which == 4 && meter.visibleMode() == 4) { showReceipt(); return; }
        if (parkedGame() && !meter.running() && which >= 1 && which <= 3) return;
        meter.select(which); lastTick = SystemClock.elapsedRealtime();
        updateControls();
    }

    private void updateControls() {
        if (guide == null) return;
        boolean settled = meter.visibleMode() == 4;
        for (int i = 0; i < modeKeys.length; i++) {
            boolean active = meter.visibleMode() == i;
            modeKeys[i].setSelected(active);
            modeKeys[i].setAlpha(active ? 1f : .82f);
            modeKeys[i].setEnabled(i == 0 || (i == 4 ? meter.running() || settled : !parkedGame() || meter.running()));
        }
        for (int i = 0; i < speedKeys.length; i++) {
            speedKeys[i].setSelected(meter.speed == i);
            speedKeys[i].setTextColor(meter.speed == i ? era.accent : INK);
        }
        if (meter.best != lastDisplayedBest) {
            settings.edit().putInt("best", meter.best).apply(); lastDisplayedBest = meter.best;
        }
        challenge.setText(meter.target == 0 ? "목표 요금 게임" : settled ? "다시 도전" : "게임 그만두기");
        result.setText(settled ? "영수증" : "요금표");
        if (meter.target != 0) guide.setText(settled ? "이번 점수 " + meter.score + "점  ·  최고 " + meter.best + "점"
                : "45초 안에 목표 금액을 맞추고 ‘지불’을 누르세요.");
        else guide.setText(parkedGame() ? "주차 중 게임  ·  목표 요금에 맞춰 정산하세요."
                : "가상 주행 체험  ·  실제 요금이나 위치를 측정하지 않습니다.");
        display.invalidate();
    }

    private void showHelp() {
        new AlertDialog.Builder(this).setTitle("택시미터 사용 방법")
            .setMessage("빈차: 초기화\n주행: 기본 요금\n할증: 기본 요금에 20% 추가\n복합: 기본 요금에 40% 추가\n지불: 요금 확정\n\n"
                + "속도 버튼은 가상 속도를 바꿉니다. 목표 요금 게임에서는 45초 안에 목표에 맞춰 지불하세요. 정확히 맞추면 100점입니다.")
            .setPositiveButton("확인", null).show();
    }

    private void showReceipt() {
        boolean settled = meter.visibleMode() == 4;
        String message = settled ? String.format(Locale.KOREA,
                "가상 거리  %.2f km\n경과 시간  %d초\n미터 요금  %,d원\n할증 금액  %,d원\n합계  %,d원",
                meter.km, (int)meter.seconds, meter.fare(), meter.total() - meter.fare(), meter.total())
            : "기본 2,400원 (1km 포함)\n추가 125m마다 100원\n정차 중 4초마다 100원\n할증 +20% / 복합 +40%\n\n아케이드용 가상 요금입니다.";
        new AlertDialog.Builder(this).setTitle(settled ? "가상 영수증" : "시뮬레이션 요금표")
            .setMessage(message).setPositiveButton("확인", null).show();
    }
}
