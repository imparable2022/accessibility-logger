package com.davidebove.android.accessibilitylogger;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private final Set<String> selected = new LinkedHashSet<>();
    private CheckBox all, labels, interactions, notifications;
    private TextView status, summary;
    private Button picker;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { showState(); status.postDelayed(this, 750); }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(20 * getResources().getDisplayMetrics().density);
        body.setPadding(p, p, p, p);
        scroll.addView(body);
        setContentView(scroll);

        TextView intro = new TextView(this);
        intro.setText("Registrador de foco de accesibilidad");
        intro.setTextSize(24);
        if (android.os.Build.VERSION.SDK_INT >= 28) intro.setAccessibilityHeading(true);
        body.addView(intro);
        status = new TextView(this);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(status);
        button(body, "Abrir ajustes de accesibilidad", () ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button(body, "Ayuda para leer gestos y voz de TalkBack", this::showTalkBackHelp);
        all = check(body, "Todas las apps (todos los eventos de accesibilidad)");
        picker = button(body, "Elegir aplicaciones", this::chooseApps);
        summary = new TextView(this);
        summary.setText("Ninguna app seleccionada");
        body.addView(summary);
        labels = check(body, "Incluir nombres de controles (solo con datos de prueba)");
        interactions = check(body, "Incluir activaciones y desplazamientos");
        notifications = check(body, "Incluir título y texto de las notificaciones");
        button(body, "Abrir permiso de acceso a notificaciones", this::openNotificationSettings);
        all.setOnCheckedChangeListener((b, checked) -> {
            picker.setEnabled(!checked);
            labels.setEnabled(!checked);
            interactions.setEnabled(!checked);
            if (checked) labels.setChecked(false);
        });
        button(body, "Iniciar captura de 10 minutos", this::begin);
        button(body, "Detener captura", () -> {
            if (LoggerService.active != null) LoggerService.active.stop("manual");
            showState();
        });
        if (saved != null) {
            ArrayList<String> savedApps = saved.getStringArrayList("apps");
            if (savedApps != null) selected.addAll(savedApps);
            all.setChecked(saved.getBoolean("all"));
            labels.setChecked(!all.isChecked() && saved.getBoolean("labels"));
            interactions.setChecked(saved.getBoolean("interactions"));
            notifications.setChecked(saved.getBoolean("notifications"));
            summary.setText(selected.size() + " aplicaciones seleccionadas");
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("apps", new ArrayList<>(selected));
        out.putBoolean("all", all.isChecked());
        out.putBoolean("labels", labels.isChecked());
        out.putBoolean("interactions", interactions.isChecked());
        out.putBoolean("notifications", notifications.isChecked());
    }

    @Override protected void onResume() {
        super.onResume();
        refresh.run();
        android.content.SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        if (!prefs.getBoolean("talkback_hint_shown", false)) {
            prefs.edit().putBoolean("talkback_hint_shown", true).apply();
            showTalkBackHelp();
        }
    }

    @Override protected void onPause() {
        status.removeCallbacks(refresh);
        super.onPause();
    }

    private void showState() {
        LoggerService service = LoggerService.active;
        String next = service == null ? "Servicio de accesibilidad desactivado" :
                service.recording() ? "Captura en marcha" : "Captura detenida";
        if (!next.contentEquals(status.getText())) status.setText(next);
    }

    private void begin() {
        if (LoggerService.active == null) {
            explain("Activá Accessibility Logger en los ajustes de accesibilidad. No desactives TalkBack.");
        } else if (!all.isChecked() && selected.isEmpty()) {
            explain("Elegí una o varias aplicaciones, o activá el modo de todas las apps.");
        } else if (notifications.isChecked() && !NotificationCaptureService.connected()) {
            new AlertDialog.Builder(this).setTitle("Falta el permiso de notificaciones")
                    .setMessage("Permití el acceso en Android y volvé a iniciar la captura, "
                            + "o desmarcá la opción para capturar sin notificaciones.")
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Abrir permiso", (d, w) -> openNotificationSettings()).show();
        } else if (all.isChecked() || labels.isChecked() || notifications.isChecked()) {
            new AlertDialog.Builder(this).setTitle("Las etiquetas pueden incluir datos privados")
                    .setMessage("El registro puede incluir texto privado de controles o notificaciones. Usá datos de prueba y no compartas registros sin revisarlos. Nada se envía automáticamente.")
                    .setNegativeButton("Cancelar", null).setPositiveButton("Iniciar", (d, w) -> start()).show();
        } else {
            start();
        }
    }

    private void start() {
        if (LoggerService.active == null) { showState(); return; }
        if (notifications.isChecked() && !NotificationCaptureService.connected()) {
            explain("El permiso de notificaciones no está activo.");
            return;
        }
        LoggerService.active.start(selected, all.isChecked(), labels.isChecked(), interactions.isChecked(),
                notifications.isChecked());
        showState();
    }

    private void openNotificationSettings() {
        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    private void showTalkBackHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Registro detallado de TalkBack")
                .setMessage("Este APK no puede leer ni cambiar el ajuste de TalkBack. "
                        + "Para incluir gestos y texto de voz, abrí los ajustes de TalkBack, buscá "
                        + "Ajustes para desarrolladores y, si aparece Nivel de registro, elegí "
                        + "Detallado (Verbose). Después iniciá una captura con el lector de la PC. "
                        + "Si no aparece esa opción, podés seguir registrando el foco. "
                        + "Desactivá el registro detallado al terminar la prueba.")
                .setNegativeButton("Cerrar", null)
                .setPositiveButton("Abrir ajustes de accesibilidad", (d, w) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .show();
    }

    private void explain(String msg) {
        new AlertDialog.Builder(this).setMessage(msg).setPositiveButton("Entendido", null).show();
    }

    private void chooseApps() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = new ArrayList<>(getPackageManager().queryIntentActivities(launcher, 0));
        Collections.sort(found, (a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                a.loadLabel(getPackageManager()).toString(), b.loadLabel(getPackageManager()).toString()));
        Map<String, String> unique = new LinkedHashMap<>();
        for (ResolveInfo app : found) {
            if (app.activityInfo != null && !getPackageName().equals(app.activityInfo.packageName)) {
                if (!unique.containsKey(app.activityInfo.packageName)) {
                    unique.put(app.activityInfo.packageName, app.loadLabel(getPackageManager()).toString());
                }
            }
        }
        String[] pkgs = unique.keySet().toArray(new String[0]);
        String[] names = new String[pkgs.length];
        boolean[] checked = new boolean[pkgs.length];
        for (int i=0; i<pkgs.length; i++) {
            names[i] = unique.get(pkgs[i]) + " (" + pkgs[i] + ")";
            checked[i] = selected.contains(pkgs[i]);
        }
        new AlertDialog.Builder(this).setTitle("Aplicaciones de la prueba")
                .setMultiChoiceItems(names, checked, (d, i, on) -> checked[i] = on)
                .setNegativeButton("Cancelar", null).setPositiveButton("Aceptar", (d, w) -> {
                    selected.clear();
                    for (int i=0; i<pkgs.length; i++) if (checked[i]) selected.add(pkgs[i]);
                    summary.setText(selected.size() + " aplicaciones seleccionadas");
                }).show();
    }

    private Button button(LinearLayout body, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        body.addView(b);
        return b;
    }

    private CheckBox check(LinearLayout body, String text) {
        CheckBox c = new CheckBox(this);
        c.setText(text);
        body.addView(c);
        return c;
    }
}
