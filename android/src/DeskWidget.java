package com.garrettpetersen.desk;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class DeskWidget extends AppWidgetProvider {
    private static final String SITE = "https://garrettpetersen.com";
    private static final int[] ROWS = {R.id.first, R.id.second, R.id.third};
    private static final AtomicBoolean updating = new AtomicBoolean();

    static Intent openDesk() {
        return new Intent(Intent.ACTION_VIEW, Uri.parse(SITE + "/desk/"));
    }

    private static String fetch() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(SITE + "/desk-widget.json").openConnection();
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(4000);
        connection.setUseCaches(false);
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Desk HTTP " + connection.getResponseCode());
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                return response.toString();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static int accent(String tone) {
        switch (tone) {
            case "blue": return 0xff91bfff;
            case "coral": return 0xffffb49f;
            case "gold": return 0xffffd687;
            case "sage": return 0xffb1e4c6;
            default: throw new IllegalArgumentException("Unknown Desk color " + tone);
        }
    }

    private static RemoteViews panel(Context context) {
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.desk);
        view.setOnClickPendingIntent(R.id.panel, PendingIntent.getActivity(context, 0, openDesk(), PendingIntent.FLAG_IMMUTABLE));
        Intent refresh = new Intent(context, DeskWidget.class).setAction("com.garrettpetersen.desk.REFRESH");
        view.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(context, 1, refresh, PendingIntent.FLAG_IMMUTABLE));

        return view;
    }

    private static RemoteViews retry(Context context) {
        RemoteViews view = panel(context);
        view.setTextViewText(R.id.date, "Refresh failed");
        view.setTextViewText(R.id.first, "Tap ↻ to retry or open Desk ↗");
        view.setViewVisibility(R.id.second, View.GONE);
        view.setViewVisibility(R.id.third, View.GONE);
        return view;
    }

    private static RemoteViews render(Context context, String json, String status) throws JSONException {
        RemoteViews view = panel(context);
        JSONObject plan = new JSONObject(json);
        LocalDate date = LocalDate.parse(plan.getString("date"));
        status += date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH));
        JSONArray tasks = plan.getJSONArray("tasks");
        view.setTextViewText(R.id.date, status);
        for (int i = 0; i < ROWS.length; i++) {
            view.setViewVisibility(ROWS[i], i < tasks.length() || i == 0 ? View.VISIBLE : View.GONE);
            if (i >= tasks.length()) continue;
            JSONObject task = tasks.getJSONObject(i);
            String label = task.getString("project") + "   ·   ~" + task.getString("effort");
            SpannableString text = new SpannableString(label + "\n" + task.getString("title"));
            text.setSpan(new ForegroundColorSpan(accent(task.getString("tone"))), 0, label.length(), 0);
            text.setSpan(new RelativeSizeSpan(0.82f), 0, label.length(), 0);
            view.setTextViewText(ROWS[i], text);
        }
        if (tasks.length() == 0) {
            view.setTextViewText(R.id.first, "No priorities posted");
        }
        return view;
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (!AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(action) && !"com.garrettpetersen.desk.REFRESH".equals(action)) {
            super.onReceive(context, intent);
            return;
        }
        if (!updating.compareAndSet(false, true)) return;
        PendingResult pending = goAsync();
        new Thread(() -> {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            ComponentName widget = new ComponentName(context, DeskWidget.class);
            SharedPreferences cache = context.getSharedPreferences("desk", Context.MODE_PRIVATE);
            try {
                String json = fetch();
                RemoteViews views = render(context, json, "");
                cache.edit().putString("plan", json).apply();
                manager.updateAppWidget(widget, views);
            } catch (IOException | JSONException | DateTimeParseException | IllegalArgumentException error) {
                Log.w("Desk", "Could not refresh priorities", error);
                String saved = cache.getString("plan", null);
                try {
                    manager.updateAppWidget(widget, saved == null ? retry(context) : render(context, saved, "Saved · "));
                } catch (JSONException | DateTimeParseException | IllegalArgumentException invalidCache) {
                    Log.e("Desk", "Invalid saved plan", invalidCache);
                    cache.edit().remove("plan").apply();
                    manager.updateAppWidget(widget, retry(context));
                }
            } finally {
                updating.set(false);
                pending.finish();
            }
        }).start();
    }
}
