package com.garrettpetersen.desk;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.content.Intent;

public class Setup extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        ComponentName widget = new ComponentName(this, DeskWidget.class);
        boolean pinned = manager.getAppWidgetIds(widget).length > 0;
        if (pinned) sendBroadcast(new Intent(this, DeskWidget.class).setAction(DeskWidget.REFRESH));
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
            .setTitle("Project Desk · 1.2")
            .setMessage(pinned
                ? "Refreshing your home screen. Look for the white widget with coloured tiles and a green finished pile."
                : "To add the widget manually, touch and hold an empty spot on your home screen, then choose Widgets → Project Desk.")
            .setNegativeButton("Open Desk", (d, button) -> startActivity(DeskWidget.openDesk()))
            .setOnDismissListener(d -> finish());
        if (!pinned && manager.isRequestPinAppWidgetSupported()) {
            dialog.setPositiveButton("Add widget", (d, button) ->
                manager.requestPinAppWidget(widget, null, null));
        }
        if (pinned) dialog.setPositiveButton("Done", null);
        dialog.show();
    }
}
