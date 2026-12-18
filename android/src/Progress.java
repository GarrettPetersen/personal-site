package com.garrettpetersen.desk;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

final class Progress {
    final LocalDate today;
    final LocalDate monday;
    final int[] week = new int[7];
    final List<String> labels = new ArrayList<>();
    LocalDate latest;

    Progress(LocalDate today) {
        this.today = today;
        monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    void add(LocalDate date, String label) {
        if (date.isAfter(today)) return;
        if (!date.isBefore(monday)) week[(int) ChronoUnit.DAYS.between(monday, date)]++;
        if (latest == null || date.isAfter(latest)) {
            labels.clear();
            latest = date;
        }
        if (date.equals(latest)) labels.add(label);
    }

    int visibleCount(int height) {
        // Reserve 58dp for the header and padding, 114 for tiles and 30 for the count.
        int rows = Math.min(3, Math.max(0, (height - 202) / 26));
        return Math.min(labels.size(), rows * 2);
    }
}
