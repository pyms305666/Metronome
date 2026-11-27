package com.practice.metronome.audio;

import com.practice.metronome.domain.MetronomeConfig;

/**
 * 单写单读的固定环形队列：写入“排入音频”的主拍，界面按“实际播放帧”查询。
 * 发布序号是 volatile，确保读者看见已经写完的一整条记录；音频路径不分配事件对象。
 */
public final class PlaybackTimeline {
    private static final int CAPACITY = 1024;
    private final long[] frames = new long[CAPACITY];
    private final int[] beats = new int[CAPACITY];
    private final boolean[] preRoll = new boolean[CAPACITY];
    private final MetronomeConfig[] configs = new MetronomeConfig[CAPACITY];
    private volatile long published;

    public void add(long frame, int beat, boolean countIn, MetronomeConfig config) {
        long index = published;
        int slot = (int) (index % CAPACITY);
        frames[slot] = frame; beats[slot] = beat; preRoll[slot] = countIn; configs[slot] = config;
        published = index + 1;
    }
    /** 每次界面刷新最多分配一个小快照，分配不发生在实时音频线程。 */
    public Position at(long playedFrame) {
        long end = published;
        for (long i = end - 1; i >= Math.max(0, end - CAPACITY); i--) {
            int slot = (int) (i % CAPACITY);
            if (frames[slot] <= playedFrame)
                return new Position(beats[slot], preRoll[slot], configs[slot], frames[slot]);
        }
        return null;
    }
    public static final class Position {
        public final int beat;
        public final boolean countIn;
        public final MetronomeConfig config;
        public final long frame;
        Position(int beat, boolean countIn, MetronomeConfig config, long frame) {
            this.beat = beat; this.countIn = countIn; this.config = config; this.frame = frame;
        }
    }
}
