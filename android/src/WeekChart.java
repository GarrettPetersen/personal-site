package com.garrettpetersen.desk;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.widget.RemoteViews;
import java.util.Arrays;

final class WeekChart {
    private static final String[] DAYS = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    static void show(RemoteViews view, Progress progress) {
        Bitmap chart = Bitmap.createBitmap(900, 276, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(chart);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(38);
        paint.setColor(0xff19202c);
        canvas.drawText("Finished this week", 0, 36, paint);
        int total = Arrays.stream(progress.week).sum();
        paint.setColor(0xff24745a);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(total + " done", 898, 36, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(32);
        int peak = Math.max(5, Arrays.stream(progress.week).max().getAsInt());
        float step = 154f / peak;
        StringBuilder description = new StringBuilder(total + " finished this week.");
        for (int i = 0; i < DAYS.length; i++) {
            float x = 60 + i * 130;
            int count = progress.week[i];
            boolean today = i == progress.today.getDayOfWeek().getValue() - 1;
            paint.setColor(today ? 0xff24745a : 0xffb8cebf);
            for (int j = 0; j < count; j++) {
                float bottom = 218 - j * step;
                canvas.drawRoundRect(x - 49, bottom - step * .83f, x + 49, bottom, 4, 4, paint);
            }
            paint.setColor(today ? 0xff24745a : 0xff646c78);
            canvas.drawText(DAYS[i], x, 263, paint);
            description.append(" ").append(DAYS[i]).append(" ").append(count);
        }
        view.setImageViewBitmap(R.id.week, chart);
        view.setContentDescription(R.id.week, description);
    }
}
