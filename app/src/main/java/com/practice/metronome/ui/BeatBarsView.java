package com.practice.metronome.ui;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import com.practice.metronome.domain.MetronomeConfig;

/**
 * 横向节拍编辑器：柱高只表达强弱，当前拍另画描边。
 * 每根柱子都是独立可访问 View，读屏、自动化和触摸使用同一套点击/长按入口。
 */
public final class BeatBarsView extends HorizontalScrollView {
    private static final float[] HEIGHTS = {1f, .67f, .34f};
    public interface OnBeatEdit { void edit(int index, boolean mute); }
    private final LinearLayout row;
    private MetronomeConfig config = MetronomeConfig.defaults();
    private int current = -1;
    private OnBeatEdit listener;
    public BeatBarsView(Context context, AttributeSet attributes) {
        super(context, attributes); setHorizontalScrollBarEnabled(false); setFillViewport(true);
        row = new LinearLayout(context); row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        rebuild();
    }
    public void setOnBeatEdit(OnBeatEdit value) { listener = value; }
    public void setConfig(MetronomeConfig value) {
        boolean countChanged = config.beats() != value.beats(); config = value;
        if (countChanged) rebuild();
        for (int i = 0; i < row.getChildCount(); i++) {
            row.getChildAt(i).setContentDescription("第" + (i + 1) + "拍，"
                    + (config.muted(i) ? "静音" : new String[]{"强", "中", "弱"}[config.accent(i)])
                    + "，点击切换强弱，长按静音");
            row.getChildAt(i).invalidate();
        }
    }
    public void highlight(int index) {
        if (current == index) return;
        current = index; row.invalidate();
        for (int i = 0; i < row.getChildCount(); i++) row.getChildAt(i).invalidate();
        if (index >= 0 && index < row.getChildCount() && config.beats() > 8) {
            View child = row.getChildAt(index);
            smoothScrollTo(Math.max(0, child.getLeft() - getWidth() / 2 + child.getWidth() / 2), 0);
        }
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void rebuild() {
        row.removeAllViews();
        for (int i = 0; i < config.beats(); i++) {
            final int index = i;
            View column = new Column(getContext(), index);
            LinearLayout.LayoutParams params = config.beats() <= 8
                    ? new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1)
                    : new LinearLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT);
            column.setOnClickListener(view -> { if (listener != null) listener.edit(index, false); });
            column.setOnLongClickListener(view -> { if (listener != null) listener.edit(index, true); return true; });
            column.setFocusable(true); row.addView(column, params);
        }
    }
    private final class Column extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int index;
        Column(Context context, int index) { super(context); this.index = index; }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(5), right = getWidth() - dp(5), top = dp(12), bottom = getHeight() - dp(37);
            float radius = dp(9);
            rect.set(left, top, right, bottom); paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.rgb(228, 227, 238)); canvas.drawRoundRect(rect, radius, radius, paint);
            if (!config.muted(index)) {
                float fraction = HEIGHTS[config.accent(index)];
                rect.top = bottom - (bottom - top) * fraction;
                paint.setColor(Color.rgb(78, 99, 158)); canvas.drawRoundRect(rect, radius, radius, paint);
            }
            if (current == index) {
                rect.set(left - dp(2), top - dp(3), right + dp(2), bottom + dp(3));
                paint.setColor(Color.rgb(139, 150, 211)); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2));
                canvas.drawRoundRect(rect, radius + dp(3), radius + dp(3), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(Color.rgb(104, 115, 152)); paint.setTextSize(dp(13)); paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(config.muted(index) ? "×" : String.valueOf(index + 1), getWidth() / 2f, getHeight() - dp(12), paint);
            if (config.compound) {
                paint.setColor(Color.rgb(139, 150, 190));
                for (int dot = -1; dot <= 1; dot++) canvas.drawCircle(getWidth() / 2f + dot * dp(7), getHeight() - dp(2), dp(1.5f), paint);
            } else {
                int start = 0;
                for (int group : config.groups()) {
                    if (index == start && start > 0) {
                        paint.setColor(Color.rgb(191, 191, 212)); paint.setStrokeWidth(dp(1));
                        canvas.drawLine(dp(1), top, dp(1), bottom, paint);
                    }
                    start += group;
                }
            }
        }
    }
}
