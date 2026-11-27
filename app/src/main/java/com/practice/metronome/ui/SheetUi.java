package com.practice.metronome.ui;

import android.content.Context;
import android.graphics.Color;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/** 小型表单工具，统一底部面板留白和触摸尺寸；不包含业务或保存逻辑。 */
final class SheetUi {
    final Context context;
    final BottomSheetDialog dialog;
    final LinearLayout body;
    SheetUi(Context context, String title) {
        this.context = context; dialog = new BottomSheetDialog(context);
        ScrollView scroll = new ScrollView(context);
        body = new LinearLayout(context); body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(20), dp(24), dp(32));
        scroll.addView(body); dialog.setContentView(scroll);
        TextView heading = label(title); heading.setTextSize(23); heading.setTextColor(Color.rgb(57, 67, 105));
    }
    int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    TextView label(String text) {
        TextView view = new TextView(context); view.setText(text); view.setTextSize(14);
        view.setTextColor(Color.rgb(101, 109, 138)); view.setPadding(0, dp(8), 0, dp(8));
        body.addView(view, new LinearLayout.LayoutParams(-1, -2)); return view;
    }
    EditText input(String name, String value, boolean number) {
        label(name); EditText edit = new EditText(context); edit.setSingleLine(true);
        edit.setContentDescription(name); edit.setText(value);
        if (number) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        body.addView(edit, new LinearLayout.LayoutParams(-1, dp(52))); return edit;
    }
    CheckBox check(String name, boolean value) {
        CheckBox check = new CheckBox(context); check.setText(name); check.setChecked(value);
        check.setMinHeight(dp(48)); body.addView(check); return check;
    }
    Button button(String text, View.OnClickListener listener) {
        Button button = new Button(context); button.setText(text); button.setAllCaps(false);
        button.setOnClickListener(listener); body.addView(button, new LinearLayout.LayoutParams(-1, dp(54)));
        return button;
    }
    SeekBar slider(String label, float value) {
        TextView text = label(context.getString(com.practice.metronome.R.string.volume_percent_format, label, Math.round(value * 100)));
        SeekBar slider = new SeekBar(context); slider.setMax(100); slider.setProgress(Math.round(value * 100));
        slider.setContentDescription(label); body.addView(slider, new LinearLayout.LayoutParams(-1, dp(48)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                text.setText(context.getString(com.practice.metronome.R.string.volume_percent_format, label, progress));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        return slider;
    }
    void show() { dialog.show(); }
    static void toast(Context context, String message) { Toast.makeText(context, message, Toast.LENGTH_LONG).show(); }
}
