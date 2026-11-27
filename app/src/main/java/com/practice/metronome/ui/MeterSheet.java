package com.practice.metronome.ui;

import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.practice.metronome.domain.MetronomeConfig;
import java.util.Arrays;
import java.util.function.Consumer;

/** 拍号、分组和计拍单位一起预览、一起提交，避免只改柱数却保留旧拍号。 */
final class MeterSheet {
    static void show(MainActivity activity, MetronomeViewModel model, Consumer<MetronomeConfig> apply) {
        MetronomeConfig current = model.current();
        SheetUi ui = new SheetUi(activity, "拍号与计拍方式");
        ui.label("支持自定义拍号；分组用 + 连接，例如 2+2+3。\n每根主柱对应一个 BPM 计拍单位。");
        EditText numerator = ui.input("拍号分子（1—32）", String.valueOf(current.numerator), true);
        ui.label("拍号分母");
        Spinner denominator = new Spinner(activity);
        String[] denominators = {"2", "4", "8", "16"};
        denominator.setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item, denominators));
        denominator.setSelection(Arrays.asList(denominators).indexOf(String.valueOf(current.denominator)));
        denominator.setContentDescription("拍号分母"); ui.body.addView(denominator);
        StringBuilder groupText = new StringBuilder();
        for (int group : current.groups()) { if (groupText.length() > 0) groupText.append('+'); groupText.append(group); }
        EditText groups = ui.input("重音分组（总和等于分子）", groupText.toString(), false);
        CheckBox big = ui.check("按附点四分音符大拍计数（6/8、9/8 等）", current.compound);
        ui.label("常用拍号：复拍子默认大拍、每拍三响；分母慢练可取消大拍勾选。");
        HorizontalScrollView presets = new HorizontalScrollView(activity);
        LinearLayout row = new LinearLayout(activity);
        for (int[] meter : new int[][]{{2,4},{3,4},{4,4},{3,8},{6,8},{9,8},{12,8},{5,4},{5,8},{7,8}}) {
            Button button = new Button(activity);
            button.setText(String.format(java.util.Locale.ROOT, "%d/%d", meter[0], meter[1]));
            button.setOnClickListener(view -> {
                numerator.setText(String.valueOf(meter[0]));
                denominator.setSelection(Arrays.asList(denominators).indexOf(String.valueOf(meter[1])));
                big.setChecked(MetronomeConfig.canCompound(meter[0], meter[1]));
                groups.setText(meter[0] == 7 ? "2+2+3" : defaultGroups(meter[0], meter[1]));
            }); row.addView(button);
        }
        presets.addView(row); ui.body.addView(presets);
        ui.button("应用拍号", view -> {
            try {
                int n = Integer.parseInt(numerator.getText().toString().trim());
                int d = Integer.parseInt(denominator.getSelectedItem().toString());
                String text = groups.getText().toString().trim();
                if (text.isEmpty()) text = defaultGroups(n, d);
                String[] parts = text.split("\\+", -1); int[] grouping = new int[parts.length];
                for (int i = 0; i < parts.length; i++) grouping[i] = Integer.parseInt(parts[i].trim());
                boolean compound = big.isChecked();
                // 先构造验证范围、分组总和等；错误时保留面板与用户输入。
                MetronomeConfig candidate = current.withMeter(n, d, compound, grouping, current.bpm);
                Consumer<Integer> finish = bpm -> {
                    MetronomeConfig next = candidate.withBpm(bpm);
                    MetronomeConfig remembered = model.settings.remembered(n, d, compound);
                    if (remembered != null && Arrays.equals(remembered.groups(), grouping)) {
                        next = new MetronomeConfig(bpm, n, d, compound, remembered.subdivision, current.sound,
                                remembered.accents(), remembered.muted(), grouping, current.volume, current.subdivisionVolume,
                                current.countIn, current.keepScreen, current.autoShort);
                    }
                    apply.accept(next); ui.dialog.dismiss();
                };
                if (current.numerator == n && current.denominator == d && current.compound != compound) {
                    double exact = current.bpm * (double) candidate.beats() / current.beats();
                    int rounded = (int) Math.round(exact);
                    if (rounded >= 1 && rounded <= 320 && Math.abs(exact - rounded) < 1e-8) finish.accept(rounded);
                    else {
                        AlertDialog.Builder dialog = new AlertDialog.Builder(activity).setTitle("计拍单位发生变化")
                                .setMessage("保持同样小节速度需要 " + String.format(java.util.Locale.ROOT, "%.3f", exact)
                                        + " BPM。当前版本使用 1—320 的整数速度。保留原数字会改变小节速度。")
                                .setNegativeButton("取消", null).setNeutralButton("保留原数字", (a, b) -> finish.accept(current.bpm));
                        if (rounded >= 1 && rounded <= 320) dialog.setPositiveButton("使用近似 " + rounded, (a,b) -> finish.accept(rounded));
                        dialog.show();
                    }
                } else finish.accept(current.bpm);
            } catch (RuntimeException error) {
                SheetUi.toast(activity, error instanceof NumberFormatException ? "请输入有效的整数与 + 分组" : error.getMessage());
            }
        });
        ui.show();
    }
    private static String defaultGroups(int n, int d) {
        if (MetronomeConfig.canCompound(n, d)) {
            StringBuilder text = new StringBuilder("3");
            for (int i = 3; i < n; i += 3) text.append("+3");
            return text.toString();
        }
        return String.valueOf(n);
    }
}
