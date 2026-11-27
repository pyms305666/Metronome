package com.practice.metronome.ui;

import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.practice.metronome.data.*;
import com.practice.metronome.domain.MetronomeConfig;
import java.util.ArrayList;
import java.util.List;

/** 设置、细分及预设面板；所有配置修改最终走 Activity 的统一人声校验入口。 */
final class PracticeSheets {
    private PracticeSheets() { }
    static void divisions(MainActivity activity) {
        MetronomeConfig current = activity.model.current();
        SheetUi ui = new SheetUi(activity, "音符细分");
        ui.label("当前一拍 = " + current.beatUnit() + "。细分不会改变主拍 BPM。");
        for (int count : MetronomeConfig.DIVISIONS) {
            MetronomeConfig candidate = current.withDivision(count);
            ui.button((current.subdivision == count ? "✓  " : "") + candidate.divisionName()
                    + (current.denominator == 4 && !current.compound ? " · 一拍 " + count + " 响" : ""), view -> {
                activity.submit(candidate); ui.dialog.dismiss();
            });
        }
        ui.show();
    }
    static void options(MainActivity activity) {
        MetronomeConfig current = activity.model.current();
        SheetUi ui = new SheetUi(activity, "练习设置");
        SeekBar master = ui.slider("总音量", current.volume);
        SeekBar sub = ui.slider("细分音量", current.subdivisionVolume);
        CheckBox countIn = ui.check("开始前预备一小节", current.countIn);
        CheckBox screen = ui.check("播放时保持屏幕常亮", current.keepScreen);
        CheckBox automatic = ui.check("人声过快时自动使用电子短音", current.autoShort);
        ui.label("关闭屏幕后仍可播放，通知栏可停止。来电、音频焦点丢失或耳机断开时停止。\n"
                + "中英文报数均为离线合成语音；高速时可能无法读清长数字。");
        ui.button("保存设置", view -> {
            activity.submit(current.withOptions(master.getProgress() / 100f, sub.getProgress() / 100f,
                    countIn.isChecked(), screen.isChecked(), automatic.isChecked())); ui.dialog.dismiss();
        });
        ui.button("恢复本拍号默认强弱", view -> {
            activity.submit(current.withMeter(current.numerator, current.denominator, current.compound,
                    current.groups(), current.bpm).withDivision(current.subdivision)); ui.dialog.dismiss();
        });
        ui.show();
    }
    static void presets(MainActivity activity) {
        SheetUi ui = new SheetUi(activity, "练习预设");
        EditText name = ui.input("预设名称", "", false);
        List<Preset> latest = new ArrayList<>();
        ui.button("保存当前练习", view -> {
            String text = name.getText().toString().trim();
            if (text.isEmpty() || text.length() > 40) { name.setError("请输入 1—40 字的名称"); return; }
            Runnable save = () -> activity.model.presets.save(text, activity.model.current());
            boolean exists = false;
            for (Preset preset : latest) if (preset.name.equals(text)) exists = true;
            if (exists) new AlertDialog.Builder(activity).setTitle("覆盖同名预设？").setMessage(text)
                    .setNegativeButton("取消", null).setPositiveButton("覆盖", (a,b) -> save.run()).show();
            else save.run();
        });
        LinearLayout list = new LinearLayout(activity); list.setOrientation(LinearLayout.VERTICAL); ui.body.addView(list);
        androidx.lifecycle.LiveData<List<Preset>> data = activity.model.presets.observe();
        androidx.lifecycle.Observer<List<Preset>> observer = values -> {
            latest.clear(); latest.addAll(values); list.removeAllViews();
            if (values.isEmpty()) {
                TextView empty = new TextView(activity); empty.setText("还没有预设，保存常练曲目的参数吧。");
                empty.setPadding(0, ui.dp(16), 0, ui.dp(16)); list.addView(empty);
            }
            for (Preset preset : values) {
                Button button = new Button(activity);
                button.setText(activity.getString(com.practice.metronome.R.string.preset_label_format, preset.name));
                button.setAllCaps(false); button.setOnClickListener(v -> {
                    try { activity.submit(ConfigCodec.decode(preset.config)); ui.dialog.dismiss(); }
                    catch (IllegalArgumentException error) { SheetUi.toast(activity, "这个预设无法读取：" + error.getMessage()); }
                });
                button.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(activity).setTitle("删除预设？").setMessage(preset.name)
                            .setNegativeButton("取消", null).setPositiveButton("删除", (a,b) -> activity.model.presets.delete(preset.name)).show();
                    return true;
                }); list.addView(button);
            }
        };
        data.observe(activity, observer);
        ui.dialog.setOnDismissListener(dialog -> data.removeObserver(observer));
        ui.label("点击预设载入；长按可删除。预设保存全部节拍参数与练习设置。"); ui.show();
    }
}
