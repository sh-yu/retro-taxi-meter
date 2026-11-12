package io.github.shyu.retrotaxi;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Locale;

public final class TrackingService extends Service implements LocationListener {
    static final String START = "start", FINISH = "finish", CANCEL = "cancel";
    static final String ARM = "arm", DISARM = "disarm";
    static final Meter METER = new Meter(); // Activity and service run on the same main thread.
    static String error;
    private static TrackingService current;
    private static final String CHANNEL = "taxi_gps";
    private static final int ID = 501;
    private static final long MAX_GAP_NS = 8_000_000_000L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LocationManager gps;
    private Location previous;
    private long startElapsed;
    private boolean armed;

    static boolean isArmed() { return current != null && current.armed; }

    static void startFromCar() {
        if (isArmed()) current.startRide();
    }

    static void finishFromCar() {
        if (current != null && METER.active) current.endRide(false);
    }

    private final Runnable status = new Runnable() {
        @Override public void run() {
            if (!METER.active) return;
            updateElapsed();
            if (previous != null && SystemClock.elapsedRealtimeNanos() - previous.getElapsedRealtimeNanos() > MAX_GAP_NS) {
                previous = null; METER.loseFix();
            }
            getSystemService(NotificationManager.class).notify(ID, notification());
            handler.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (CANCEL.equals(action) || FINISH.equals(action)) {
            endRide(CANCEL.equals(action));
            return START_NOT_STICKY;
        }
        if (DISARM.equals(action)) {
            armed = false;
            if (METER.active) publishNotification(); else stopSelf();
            return START_NOT_STICKY;
        }
        boolean prepare = BuildConfig.CAR_PREVIEW && ARM.equals(action);
        if (!START.equals(action) && !prepare) { stopSelf(); return START_NOT_STICKY; }
        error = null;
        gps = getSystemService(LocationManager.class);
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                throw new SecurityException("Precise location not granted");
            NotificationChannel channel = new NotificationChannel(CHANNEL, "택시미터 GPS 측정", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
            armed |= prepare;
            enterForeground();
            current = this;
            if (!prepare) startRide();
        } catch (SecurityException | IllegalArgumentException e) {
            error = "GPS를 시작할 수 없습니다. 정확한 위치 권한을 확인해 주세요.";
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @SuppressLint("ForegroundServiceType") // The merged preview manifest also declares this service as location.
    private void enterForeground() {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(ID, notification());
        }
    }

    private void startRide() {
        if (METER.active) return;
        error = null;
        if (!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            error = "휴대폰 설정에서 위치를 켜 주세요.";
            if (!armed) stopSelf();
            return;
        }
        try {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper());
            METER.start(System.currentTimeMillis());
            startElapsed = SystemClock.elapsedRealtime();
            handler.post(status);
        } catch (SecurityException | IllegalArgumentException e) {
            error = "GPS를 시작할 수 없습니다. 정확한 위치 권한을 확인해 주세요.";
            if (!armed) stopSelf();
        }
    }

    private void endRide(boolean cancel) {
        stopLocationUpdates();
        if (cancel) { METER.reset(); error = null; }
        else if (METER.active) { updateElapsed(); METER.finish(); }
        if (armed) publishNotification(); else stopSelf();
    }

    private void stopLocationUpdates() {
        handler.removeCallbacks(status);
        if (gps != null) gps.removeUpdates(this);
        previous = null;
    }

    private void publishNotification() {
        getSystemService(NotificationManager.class).notify(ID, notification());
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
            new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        boolean active = METER.active;
        PendingIntent finish = PendingIntent.getService(this, active ? 1 : 2,
            new Intent(this, TrackingService.class).setAction(active ? FINISH : DISARM), PendingIntent.FLAG_IMMUTABLE);
        String detail = !active ? "Android Auto 화면에서 주행을 시작할 수 있습니다."
            : !METER.hasFix ? "GPS 신호 대기 · 거리 및 시간 요금 적산 일시 정지"
            : String.format(Locale.KOREA, "%,d원 · %.2f km", METER.total(), METER.meters / 1000);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(active ? "서울 택시미터 측정 중" : "서울 택시미터 차량 조작 준비됨")
            .setContentText(detail).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(null, active ? "지불 · 측정 종료" : "준비 해제", finish).build()).build();
    }

    private void updateElapsed() { METER.seconds = (SystemClock.elapsedRealtime() - startElapsed) / 1000.0; }

    @Override public void onLocationChanged(Location fix) {
        if (!METER.active) return;
        long elapsed = fix.getElapsedRealtimeNanos(), age = SystemClock.elapsedRealtimeNanos() - elapsed;
        if (!fix.hasAccuracy() || fix.getAccuracy() > 30f || age > MAX_GAP_NS || age < 0) {
            previous = null; METER.loseFix(); return;
        }
        Location prior = previous;
        if (prior != null && elapsed <= prior.getElapsedRealtimeNanos()) return;
        previous = fix;
        long wall = System.currentTimeMillis() - age / 1_000_000L;
        double speed = speed(fix);
        if (prior == null) { METER.observe(0, 0, Math.max(0, speed) * 3.6, wall); return; }
        long gap = elapsed - prior.getElapsedRealtimeNanos();
        if (gap > MAX_GAP_NS) {
            METER.loseFix(); METER.observe(0, 0, Math.max(0, speed) * 3.6, wall); return;
        }
        double dt = gap / 1e9, oldSpeed = speed(prior), distance;
        if (speed >= 0 && oldSpeed >= 0) {
            distance = (speed + oldSpeed) * .5 * dt;
        } else {
            double delta = prior.distanceTo(fix);
            double noise = Math.max(2, Math.hypot(prior.getAccuracy(), fix.getAccuracy()));
            distance = delta <= noise || delta / dt > 70 ? 0 : delta;
            if (speed < 0) speed = distance / dt;
        }
        METER.observe(distance, dt, speed * 3.6, wall);
    }

    private static double speed(Location fix) {
        if (!fix.hasSpeed() || (fix.hasSpeedAccuracy() && fix.getSpeedAccuracyMetersPerSecond() > 2f)) return -1;
        double mps = fix.getSpeed();
        if (!Double.isFinite(mps) || mps < 0 || mps > 70) return -1;
        return mps < .35 ? 0 : mps;
    }

    @Override public void onProviderDisabled(String provider) { previous = null; METER.loseFix(); }
    @Override public void onProviderEnabled(String provider) { }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }

    @Override public void onDestroy() {
        if (current == this) current = null;
        stopLocationUpdates();
        if (METER.active) { updateElapsed(); METER.loseFix(); METER.finish(); }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
