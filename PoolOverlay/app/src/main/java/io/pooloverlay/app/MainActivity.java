package io.pooloverlay.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ScrollView;

public class MainActivity extends Activity {
    private static final int CAPTURE_REQUEST = 20;
    private TextView status;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (p, key) -> { if ("status".equals(key)) refreshStatus(); };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("launch", MODE_PRIVATE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 16, 24, 16);
        TextView title = new TextView(this);
        title.setText("Pool Overlay 0.1.4-dev • прогноз тренировки\nДля офлайн-тренировки на синем столе.");
        title.setTextSize(17);
        layout.addView(title);
        addButton(layout, "1. Разрешить показ поверх окон", this::openOverlaySettings);
        addButton(layout, "2. Запустить панель без захвата", () -> launch(null));
        addButton(layout, "Запустить с захватом для автонастройки", this::requestCapture);
        addButton(layout, "Остановить", () -> {
            stopService(new Intent(this, OverlayService.class));
            setStatus("Панель остановлена.");
        });
        status = new TextView(this);
        status.setTextSize(15);
        status.setPadding(0, 12, 0, 0);
        layout.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        refreshStatus();
    }

    private void addButton(LinearLayout layout, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v -> action.run());
        layout.addView(button);
    }

    private void refreshStatus() {
        if (status == null) return;
        String permission = Settings.canDrawOverlays(this) ? "Разрешение на показ: есть." : "Разрешение на показ: нет.";
        status.setText(permission + "\n" + prefs.getString("status", "Панель пока не запущена."));
    }

    private void setStatus(String message) {
        prefs.edit().putString("status", message).apply();
        refreshStatus();
    }

    private void openOverlaySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException e) {
            setStatus("Откройте настройки телефона и разрешите показ поверх окон для Pool Overlay Test.");
        }
    }

    private boolean hasOverlayPermission() {
        if (Settings.canDrawOverlays(this)) return true;
        setStatus("Сначала разрешите показ поверх окон, затем вернитесь к кнопке запуска.");
        openOverlaySettings();
        return false;
    }

    private void requestCapture() {
        if (!hasOverlayPermission()) return;
        try {
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            Intent request = Build.VERSION.SDK_INT >= 34
                    ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                    : manager.createScreenCaptureIntent();
            startActivityForResult(request, CAPTURE_REQUEST);
        } catch (RuntimeException e) {
            setStatus("Не удалось открыть запрос захвата (" + e.getClass().getSimpleName() + "). Попробуйте запуск без захвата.");
        }
    }

    private void launch(Intent captureData) {
        if (!hasOverlayPermission()) return;
        setStatus("Запускаю панель…");
        Intent service = new Intent(this, OverlayService.class);
        if (captureData != null) service.putExtra("code", RESULT_OK).putExtra("data", captureData);
        try {
            startForegroundService(service);
        } catch (RuntimeException e) {
            setStatus("Android не запустил сервис: " + e.getClass().getSimpleName() + ".");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != CAPTURE_REQUEST) return;
        if (result == RESULT_OK && data != null) launch(data);
        else setStatus("Захват не разрешён. Ручную панель можно открыть без захвата.");
    }

    @Override protected void onResume() {
        super.onResume();
        prefs.registerOnSharedPreferenceChangeListener(listener);
        refreshStatus();
    }

    @Override protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
        super.onPause();
    }
}
