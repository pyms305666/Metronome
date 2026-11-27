package com.practice.metronome.ui;

import android.widget.*;
import com.practice.metronome.domain.MetronomeConfig;

/** 先选择并可试听三档，再确认应用音色，避免列表点击误改练习参数。 */
final class SoundSheet {
    static void show(MainActivity activity) {
        SheetUi ui = new SheetUi(activity, "节拍音色");
        RadioGroup choices = new RadioGroup(activity); int[] ids = new int[MetronomeConfig.SOUNDS.length];
        for (int i = 0; i < ids.length; i++) {
            RadioButton radio = new RadioButton(activity); ids[i] = android.view.View.generateViewId();
            radio.setId(ids[i]); radio.setText(MetronomeConfig.SOUNDS[i]); radio.setMinHeight(ui.dp(48));
            choices.addView(radio);
            if (activity.model.current().sound == i) choices.check(ids[i]);
        }
        ui.body.addView(choices);
        ui.label("试听依次播放强、中、弱。中英文报数只读主拍，细分使用电子短音。\n"
                + "木鱼、机械和鼓边为离线合成敲击音；中英文报数为离线系统合成语音，支持 1—32。");
        ui.button("试听强、中、弱", view -> {
            int selected = selected(ids, choices);
            activity.preview(selected);
        });
        ui.button("使用所选音色", view -> {
            activity.preview.stop(); activity.submit(activity.model.current().withSound(selected(ids, choices)));
            ui.dialog.dismiss();
        });
        ui.dialog.setOnDismissListener(dialog -> activity.preview.stop()); ui.show();
    }
    private static int selected(int[] ids, RadioGroup group) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == group.getCheckedRadioButtonId()) return i;
        return 0;
    }
}
