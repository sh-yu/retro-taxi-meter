package io.github.shyu.retrotaxi;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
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
import android.location.LocationManager;
import android.provider.Settings;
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

public class MainActivity extends Activity {
    static final int INK = 0xffe9f1f2, MUTED = 0xffa5b3bc, BG = 0xff0c1117;
    private static final int GPS_PERMISSION = 11, NOTIFICATION_PERMISSION = 12;
    private final Meter meter = TrackingService.METER;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private SharedPreferences settings;
    private FrameLayout viewport;
    private MeterDisplay display;
    private TextView guide, gpsStatus;
    private Button fareTable, result, carReady;
    private final Button[] modeKeys = new Button[5];
    private Era era;
    private boolean wide;
    private int screenDp = 400, heightDp = 800;
    private boolean starting;
    private String requestedServiceAction = TrackingService.START;

    private final Runnable pulse = new Runnable() {
        @Override public void run() {
            if (meter.active || TrackingService.isArmed() || TrackingService.error != null) starting = false;
            updateControls();
            clock.postDelayed(this, 300);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) requestedServiceAction = state.getString("serviceAction", TrackingService.START);
        settings = getSharedPreferences("meter_settings", MODE_PRIVATE);
        int ordinal = settings.getInt("era", 1);
        era = Era.values()[Math.max(0, Math.min(ordinal, Era.values().length - 1))];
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
        clock.post(pulse);
    }

    @Override protected void onPause() { clock.removeCallbacks(pulse); super.onPause(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("serviceAction", requestedServiceAction);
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
        b.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, TypedValue.COMPLEX_UNIT_SP);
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
        TextView eyebrow = label("RETRO TAXI  /  SEOUL", 10, era.accent, true);
        eyebrow.setLetterSpacing(.15f);
        if (!wide) { title.addView(eyebrow); gap(title, 6); }
        title.addView(label("서울 택시미터", wide ? 21 : 25, INK, true));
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
        gap(controls, 9);
        LinearLayout gps = column();
        gps.setPadding(dp(12), dp(9), dp(12), dp(9));
        gps.setBackground(surface(0xff202b33, 0xff141d25, 0xff526270, 8));
        TextView profile = label("서울 중형  /  GPS", 10, era.accent, true); profile.setLetterSpacing(.10f);
        gps.addView(profile); gap(gps, 4);
        gpsStatus = label("", 12, INK, false);
        gpsStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        gps.addView(gpsStatus); controls.addView(gps, -1, -2);
        if (wide) controls.setGravity(Gravity.CENTER_VERTICAL);
        shell.addView(panel); frame.addView(shell);

        gap(frame, wide ? 7 : 13);
        LinearLayout actions = row();
        fareTable = key("서울 중형 요금표", 0xff193638, 0xff102326, era.accent, era.accent, 9);
        fareTable.setOnClickListener(v -> showFareTable());
        result = key("정산 내역", 0xff1b2630, 0xff121a22, 0xff303c47, INK, 9);
        result.setOnClickListener(v -> showReceipt());
        actions.addView(fareTable, new LinearLayout.LayoutParams(0, dp(48), 2));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, dp(48), 1);
        rp.setMarginStart(dp(6)); actions.addView(result, rp); frame.addView(actions);
        if (BuildConfig.CAR_PREVIEW) {
            gap(frame, 6);
            carReady = key("차량 조작 준비", 0xff1b2630, 0xff121a22, 0xff303c47, INK, 9);
            carReady.setOnClickListener(v -> {
                if (TrackingService.isArmed()) serviceAction(TrackingService.DISARM);
                else requestStart(TrackingService.ARM);
            });
            frame.addView(carReady, -1, dp(48));
        }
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
        switch (which) {
            case 0:
                if (meter.active) new AlertDialog.Builder(this).setTitle("현재 측정을 취소할까요?")
                    .setMessage("‘지불’을 누르면 요금을 정산할 수 있습니다.")
                    .setNegativeButton("계속 측정", null)
                    .setPositiveButton("빈차로 변경", (d, w) -> serviceAction(TrackingService.CANCEL)).show();
                else { meter.reset(); TrackingService.error = null; }
                break;
            case 1:
                if (meter.active) meter.cityOutside = false;
                else requestStart(TrackingService.START);
                break;
            case 2:
            case 3:
                if (meter.active && !meter.cityOutside) new AlertDialog.Builder(this).setTitle("시계외 할증 +20%")
                    .setMessage("서울 택시의 사업구역을 벗어난 할증 대상 구간에서만 켜세요. 구역으로 돌아오면 ‘주행’을 눌러 끕니다.")
                    .setNegativeButton("취소", null)
                    .setPositiveButton("할증 시작", (d, w) -> { meter.cityOutside = true; updateControls(); }).show();
                break;
            case 4:
                if (meter.active) serviceAction(TrackingService.FINISH);
                else if (meter.settled) showReceipt();
                break;
        }
        updateControls();
    }

    private void requestStart(String action) {
        if (starting) return;
        requestedServiceAction = action;
        if (!getSystemService(LocationManager.class).isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            new AlertDialog.Builder(this).setTitle("GPS 위치를 켜 주세요")
                .setMessage("서울 택시미터는 휴대폰의 GPS로 속도와 거리를 측정합니다.")
                .setNegativeButton("취소", null)
                .setPositiveButton("위치 설정", (d, w) -> startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))).show();
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, GPS_PERMISSION);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !settings.getBoolean("asked_notifications", false)) {
            settings.edit().putBoolean("asked_notifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
            return;
        }
        startTracking(action);
    }

    private void startTracking(String action) {
        starting = true; TrackingService.error = null;
        try { startForegroundService(new Intent(this, TrackingService.class).setAction(action)); }
        catch (IllegalStateException | SecurityException e) {
            starting = false; TrackingService.error = "GPS를 시작할 수 없습니다. 앱을 열고 다시 시도해 주세요.";
        }
        updateControls();
    }

    private void serviceAction(String action) {
        startService(new Intent(this, TrackingService.class).setAction(action));
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == GPS_PERMISSION) {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                requestStart(requestedServiceAction);
            else new AlertDialog.Builder(this).setTitle("정확한 위치 권한이 필요합니다")
                .setMessage("앱 권한에서 정확한 위치를 허용해야 GPS 속도와 거리를 측정할 수 있습니다.")
                .setNegativeButton("닫기", null).setPositiveButton("앱 설정", (d, w) -> startActivity(new Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + getPackageName())))).show();
        } else if (requestCode == NOTIFICATION_PERMISSION) startTracking(requestedServiceAction);
    }

    private void updateControls() {
        if (guide == null) return;
        int visible = meter.visibleMode();
        for (int i = 0; i < modeKeys.length; i++) {
            boolean active = visible == i;
            modeKeys[i].setSelected(active);
            modeKeys[i].setAlpha(active ? 1f : .82f);
            modeKeys[i].setEnabled(i == 0 || (i == 1 ? !starting : i == 4 ? meter.active || meter.settled
                    : meter.active && !meter.cityOutside && (i == 2 || meter.band != 0)));
        }
        result.setEnabled(meter.settled);
        if (carReady != null) {
            String readiness = TrackingService.isArmed() ? "차량 조작 준비 해제" : "차량 조작 준비";
            if (!readiness.contentEquals(carReady.getText())) carReady.setText(readiness);
            carReady.setEnabled(!starting);
        }
        String gps = TrackingService.error != null ? TrackingService.error : starting ? "GPS 시작 중"
                : meter.active ? meter.hasFix ? "수신 중 · 실제 속도 및 거리 측정" : "신호 대기 · 요금 적산 일시 정지"
                : meter.settled ? "측정 종료" : "대기 중 · ‘주행’으로 측정 시작";
        if (!gps.contentEquals(gpsStatus.getText())) gpsStatus.setText(gps);
        String message = meter.incomplete ? "GPS 미수신 구간이 제외되었습니다. 정산 금액을 확인하세요."
                : meter.active && meter.cityOutside ? "시계외 +20% 적용 중 · 돌아오면 ‘주행’을 누르세요."
                : meter.active && meter.band != 0 ? "한국시간 기준 심야 " + meter.band + "% 적용 중"
                : "서울 중형택시 요금 기준 · 지인 간 정산 참고용";
        if (!message.contentEquals(guide.getText())) guide.setText(message);
        display.invalidate();
    }

    private void showHelp() {
        new AlertDialog.Builder(this).setTitle("택시미터 사용 방법")
            .setMessage("빈차: 초기화\n주행: GPS 측정 시작 또는 시계외 할증 끄기\n할증: 대상 구간의 시계외 할증 켜기\n복합: 심야 운행 중 시계외 할증 켜기\n지불: 측정 종료 및 정산\n\n"
                + "심야는 한국 시각으로 자동 적용됩니다. GPS 수신이 약한 구간은 요금에 포함하지 않습니다. 위치 정보는 저장하거나 전송하지 않습니다.")
            .setPositiveButton("확인", null).show();
    }

    private void showReceipt() {
        if (!meter.settled) return;
        String message = String.format(Locale.KOREA,
                "측정 거리  %.2f km\n경과 시간  %d초\n측정된 저속 시간  %d초\n기본 요금  %,d원\n추가 요금  %,d원\n정산 금액  %,d원",
                meter.meters / 1000, (int)meter.seconds, (int)meter.lowSeconds, meter.base, meter.added, meter.total());
        if (meter.incomplete || !meter.hasFix) message += "\n\nGPS가 수신되지 않은 구간은 제외했습니다.";
        new AlertDialog.Builder(this).setTitle("정산 내역")
            .setMessage(message).setPositiveButton("확인", null).show();
    }

    private void showFareTable() {
        new AlertDialog.Builder(this).setTitle("서울 중형택시 요금표")
            .setMessage("주간 04–22시: 기본 4,800원, 추가 단가 100원\n심야 22–23시·02–04시: 기본 5,800원, 추가 단가 120원\n심야 23–02시: 기본 6,700원, 추가 단가 140원\n\n"
                + "기본 1.6km · 거리 131m당 · 시속 15.72km 미만 시간 30초당\n할증 대상 시계외 구간 +20% (수동), 심야 중복 최대 60%\n통행료·호출료 별도. 서울특별시 공개 요금표 기준입니다.")
            .setPositiveButton("확인", null).show();
    }
}
