package io.github.shyu.retrotaxi;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.car.app.CarAppService;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.model.Action;
import androidx.car.app.model.Pane;
import androidx.car.app.model.PaneTemplate;
import androidx.car.app.model.Row;
import androidx.car.app.model.Template;
import androidx.car.app.validation.HostValidator;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import java.util.Locale;

public final class MeterCarAppService extends CarAppService {
    @SuppressLint("PrivateResource") // AndroidX documents this allowlist for production host validation.
    @NonNull @Override public HostValidator createHostValidator() {
        return new HostValidator.Builder(this)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
            .build();
    }

    @NonNull @Override public Session onCreateSession() {
        return new Session() {
            @NonNull @Override public Screen onCreateScreen(@NonNull Intent intent) {
                return new MeterScreen(getCarContext());
            }
        };
    }

    private static final class MeterScreen extends Screen implements DefaultLifecycleObserver {
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Panel displayed;
        private final Runnable refresh = new Runnable() {
            @Override public void run() {
                if (!panel().equals(displayed)) invalidate();
                handler.postDelayed(this, 1000);
            }
        };

        MeterScreen(CarContext context) {
            super(context);
            getLifecycle().addObserver(this);
        }

        @Override public void onStart(@NonNull LifecycleOwner owner) { handler.post(refresh); }
        @Override public void onStop(@NonNull LifecycleOwner owner) { handler.removeCallbacks(refresh); }

        @NonNull @Override public Template onGetTemplate() {
            displayed = panel();
            // Keep row titles fixed so fare and GPS updates are refreshes of the same template.
            Pane pane = new Pane.Builder()
                .addRow(new Row.Builder().setTitle("미터 요금").addText(displayed.fare()).build())
                .addRow(new Row.Builder().setTitle("GPS 상태").addText(displayed.status()).build())
                .addAction(new Action.Builder().setTitle("주행").setEnabled(displayed.canStart())
                    .setOnClickListener(() -> { TrackingService.startFromCar(); invalidate(); }).build())
                .addAction(new Action.Builder().setTitle("지불").setEnabled(displayed.canFinish())
                    .setOnClickListener(() -> { TrackingService.finishFromCar(); invalidate(); }).build())
                .build();
            return new PaneTemplate.Builder(pane).setTitle("서울 택시미터").setHeaderAction(Action.APP_ICON).build();
        }

        private static Panel panel() {
            Meter meter = TrackingService.METER;
            boolean armed = TrackingService.isArmed();
            String status;
            if (TrackingService.error != null) status = TrackingService.error;
            else if (meter.active && meter.hasFix) status = String.format(Locale.KOREA, "수신 중 · %.0f km/h", meter.kmh);
            else if (meter.active) status = "GPS 신호 대기 · 요금 적산 일시 정지";
            else if (meter.settled && meter.incomplete) status = "정산 완료 · GPS 미수신 구간 제외";
            else if (meter.settled) status = "정산 완료";
            else status = armed ? "측정 준비 완료" : "정차 후 휴대폰에서 ‘차량 조작 준비’를 누르세요.";
            return new Panel(String.format(Locale.KOREA, "%,d원", meter.total()), status, armed && !meter.active, meter.active);
        }

        private record Panel(String fare, String status, boolean canStart, boolean canFinish) { }
    }
}
