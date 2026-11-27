package com.practice.metronome.domain;

import java.util.Arrays;

/** 使用单调时钟的点击间隔估速，中位数剔除偶发误触；超过 4 秒重新采样。 */
public final class TapTempo {
    private final long[] intervals = new long[7];
    private int size, cursor;
    private long previous;

    public int tap(long nanos) {
        long gap = nanos - previous;
        if (previous == 0 || gap > 4_000_000_000L) {
            previous = nanos; size = cursor = 0; return -1;
        }
        if (gap < 100_000_000L) return -1;
        previous = nanos;
        intervals[cursor] = gap; cursor = (cursor + 1) % intervals.length;
        size = Math.min(size + 1, intervals.length);
        if (size < 2) return -1;
        long[] sorted = Arrays.copyOf(intervals, size); Arrays.sort(sorted);
        double median = sorted[size / 2], total = 0; int used = 0;
        for (long value : sorted) if (Math.abs(value - median) <= median * .3) {
            total += value; used++;
        }
        return Math.max(1, Math.min(320, (int) Math.round(60_000_000_000.0 / (total / used))));
    }
}
