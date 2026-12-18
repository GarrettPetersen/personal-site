package com.garrettpetersen.desk;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;

public class Setup extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
            .setTitle("Project Desk")
            .setMessage("To add the widget manually, touch and hold an empty spot on your home screen, then choose Widgets → Project Desk.")
            .setNegativeButton("Open Desk", (d, button) -> startActivity(DeskWidget.openDesk()))
            .setOnDismissListener(d -> finish());
        if (manager.isRequestPinAppWidgetSupported()) {
            dialog.setPositiveButton("Add widget", (d, button) ->
                manager.requestPinAppWidget(new ComponentName(this, DeskWidget.class), null, null));
        }
        dialog.show();
    }
}
