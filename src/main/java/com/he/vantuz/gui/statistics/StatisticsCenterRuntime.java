package com.he.vantuz.gui.statistics;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.render.FightTracker;
import com.he.vantuz.statistics.Statistics;
import net.minecraft.client.MinecraftClient;

/** Binds the screen to the existing ledger and the registered tracker's settings. */
public final class StatisticsCenterRuntime {
    private static long saveAt;

    private StatisticsCenterRuntime() {}
    public static void install() {
        CenterData.bind(new CenterData.Source() {
            @Override public CenterData.Snapshot snapshot() { return Statistics.allSnapshot(); }
            @Override public long sessionEpoch() { return Statistics.sessionEpoch(); }
            @Override public CenterData.Settings settings() {
                FightTracker tracker=tracker();
                return tracker==null?null:tracker.centerSettings();
            }
            @Override public boolean settings(CenterData.Settings value) {
                MinecraftClient client=MinecraftClient.getInstance();
                FightTracker tracker=tracker();
                if (client==null || !client.isOnThread() || value==null || tracker==null) return false;
                if (!value.equals(tracker.centerSettings())) {
                    tracker.centerSettings(value);
                    saveAt=System.nanoTime()+350_000_000L;
                }
                return true;
            }
            @Override public CenterData.Style style() {
                FightTracker tracker=tracker();
                return tracker==null?CenterData.Source.super.style():tracker.centerStyle();
            }
        });
    }
    private static FightTracker tracker() {
        return VantuzClient.MODULES==null?null:VantuzClient.MODULES.get(FightTracker.class);
    }
    public static void tick() {
        if (saveAt!=0 && System.nanoTime()-saveAt>=0 && VantuzClient.CONFIG!=null) {
            saveAt=0;
            VantuzClient.CONFIG.save();
        }
    }
}
