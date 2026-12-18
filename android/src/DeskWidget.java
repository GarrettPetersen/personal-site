package com.garrettpetersen.desk;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import java.time.ZoneId;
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
    private static final int[] PROJECTS = {R.id.project1, R.id.project2, R.id.project3};
    private static final int[] TILES = {R.id.lead, R.id.middle, R.id.last};
    private static final int[] PIECES = {R.drawable.mint, R.drawable.fern, R.drawable.lime};
    private static final String REFRESH = "com.garrettpetersen.desk.REFRESH";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH);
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

    private static RemoteViews panel(Context context) {
        RemoteViews view = new RemoteViews(context.getPackageName(), R.layout.desk);
        view.setOnClickPendingIntent(R.id.panel, PendingIntent.getActivity(context, 0, openDesk(), PendingIntent.FLAG_IMMUTABLE));
        Intent refresh = new Intent(context, DeskWidget.class).setAction(REFRESH);
        view.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(context, 1, refresh, PendingIntent.FLAG_IMMUTABLE));
        return view;
    }

    private static void tile(RemoteViews view, int index, JSONObject task) throws JSONException {
        int background;
        int ink;
        switch (task.getString("tone")) {
            case "blue": background = R.drawable.blue; ink = 0xffffffff; break;
            case "coral": background = R.drawable.coral; ink = 0xff532d28; break;
            case "sage": background = R.drawable.sage; ink = 0xff1e3e31; break;
            case "gold": background = R.drawable.gold; ink = 0xff42361b; break;
            default: throw new JSONException("Unknown Desk color");
        }
        view.setInt(TILES[index], "setBackgroundResource", background);
        String project = task.getString("project");
        if (index > 0 && project.equals("Marque & Reprisal")) project = "M&R";
        view.setTextViewText(PROJECTS[index], project);
        view.setTextColor(PROJECTS[index], ink);
        view.setTextViewText(ROWS[index], task.optString("label", task.getString("title")));
        view.setTextColor(ROWS[index], ink);
        view.setContentDescription(ROWS[index], task.getString("title") + ", " + task.getString("effort"));
        if (index == 0) {
            view.setTextViewText(R.id.effort, task.getString("effort"));
            view.setTextColor(R.id.effort, ink);
        }
    }

    private static void finished(RemoteViews view, Progress progress, int height) {
        boolean show = progress.latest != null;
        view.setViewVisibility(R.id.finished, show ? View.VISIBLE : View.GONE);
        view.removeAllViews(R.id.pile);
        if (show) {
            String period = progress.latest.equals(progress.today) ? "today"
                : progress.latest.equals(progress.today.minusDays(1)) ? "yesterday"
                : progress.latest.format(DATE);
            view.setTextViewText(R.id.period, "Finished " + period);
            view.setTextViewText(R.id.count, progress.labels.size() + " done");
            int visible = progress.visibleCount(height);
            for (int i = 0; i < visible; i += 2) {
                RemoteViews row = new RemoteViews(view.getPackage(), R.layout.pair);
                for (int j = i; j < i + 2; j++) {
                    int cell = j == i ? R.id.left : R.id.right;
                    if (j == visible) {
                        row.setViewVisibility(cell, View.GONE);
                    } else {
                        row.setTextViewText(cell, "✓  " + progress.labels.get(j));
                        row.setInt(cell, "setBackgroundResource", PIECES[j % PIECES.length]);
                    }
                }
                view.addView(R.id.pile, row);
            }
        }
        boolean expanded = height >= 420;
        view.setViewVisibility(R.id.week, expanded ? View.VISIBLE : View.GONE);
        if (expanded) WeekChart.show(view, progress);
    }

    private static RemoteViews render(Context context, JSONObject plan, boolean saved, int height) throws JSONException {
        RemoteViews view = panel(context);
        JSONArray tasks = plan.getJSONArray("tasks");
        LocalDate date = LocalDate.parse(plan.getString("date"));
        view.setTextViewText(R.id.date, (saved ? "Saved · " : "") + date.format(DATE));
        view.setViewVisibility(R.id.side, tasks.length() > 1 ? View.VISIBLE : View.GONE);
        view.setViewVisibility(R.id.last, tasks.length() > 2 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < Math.min(tasks.length(), ROWS.length); i++) tile(view, i, tasks.getJSONObject(i));
        if (tasks.length() == 0) view.setTextViewText(R.id.first, "No priorities posted");

        Progress progress = new Progress(LocalDate.now(ZoneId.of("America/Vancouver")));
        // The first APK's offline cache only contains the priority list.
        JSONArray history = plan.has("finished") ? plan.getJSONArray("finished") : new JSONArray();
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.getJSONObject(i);
            progress.add(LocalDate.parse(item.getString("date")), item.getString("label"));
        }
        finished(view, progress, height);
        return view;
    }

    private static void update(Context context, String json, boolean saved) throws JSONException {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        JSONObject plan = new JSONObject(json);
        for (int id : manager.getAppWidgetIds(new ComponentName(context, DeskWidget.class))) {
            Bundle sizes = manager.getAppWidgetOptions(id);
            int portrait = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 300);
            int landscape = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, portrait);
            RemoteViews upright = render(context, plan, saved, portrait);
            RemoteViews views = landscape == portrait ? upright :
                new RemoteViews(render(context, plan, saved, landscape), upright);
            manager.updateAppWidget(id, views);
        }
    }

    private static void restore(Context context, SharedPreferences cache, boolean offline) {
        String saved = cache.getString("plan", null);
        if (saved != null) {
            try {
                update(context, saved, offline);
                return;
            } catch (JSONException | DateTimeParseException error) {
                Log.e("Desk", "Invalid saved plan", error);
                cache.edit().remove("plan").apply();
            }
        }
        RemoteViews view = panel(context);
        view.setTextViewText(R.id.first, "Tap ↻ to retry or open Desk ↗");
        view.setViewVisibility(R.id.side, View.GONE);
        AppWidgetManager.getInstance(context).updateAppWidget(new ComponentName(context, DeskWidget.class), view);
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        SharedPreferences cache = context.getSharedPreferences("desk", Context.MODE_PRIVATE);
        if (AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED.equals(action) && cache.contains("plan")) {
            restore(context, cache, cache.getBoolean("offline", false));
            return;
        }
        if (!AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(action) && !REFRESH.equals(action)
                && !AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            super.onReceive(context, intent);
            return;
        }
        if (!updating.compareAndSet(false, true)) return;
        PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                String json = fetch();
                update(context, json, false);
                cache.edit().putString("plan", json).putBoolean("offline", false).apply();
            } catch (IOException | JSONException | DateTimeParseException error) {
                Log.w("Desk", "Could not refresh priorities", error);
                cache.edit().putBoolean("offline", true).apply();
                restore(context, cache, true);
            } finally {
                updating.set(false);
                pending.finish();
            }
        }).start();
    }
}
