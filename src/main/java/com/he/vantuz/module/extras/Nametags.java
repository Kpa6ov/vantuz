package com.he.vantuz.module.extras;

import com.he.vantuz.gui.Nameplate;
import com.he.vantuz.module.Category;
import com.he.vantuz.module.Module;
import com.he.vantuz.setting.BoolSetting;
import com.he.vantuz.setting.NumberSetting;
import com.he.vantuz.setting.ModeSetting;
import com.he.vantuz.util.Friends;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;

/** Collects the labelled player's current data (invisible players included). OverheadHud owns the shared head anchor. */
public class Nametags extends Module {
    public final ModeSetting nameplateMode = add(new ModeSetting("NameplateMode", "Компакт", "Компакт", "Без пинга", "Мини"));
    public final BoolSetting serverSuffix = add(new BoolSetting("ServerSuffix", false));
    public final NumberSetting nameplateScale = add(new NumberSetting("NameplateScale", 100, 75, 125, 5) {
        @Override public void set(Double percent) {
            if (percent != null && Double.isFinite(percent))
                super.set(5d * Math.round(Math.clamp(percent, min, max) / 5d));
        }
    });
    public final NumberSetting range = add(new NumberSetting("Range", 64, 8, 128, 4));
    public final BoolSetting health = add(new BoolSetting("Health", true));
    public final BoolSetting distance = add(new BoolSetting("Distance", true));
    public final BoolSetting ping = add(new BoolSetting("Ping", true));
    public final BoolSetting prefix = add(new BoolSetting("Prefix", true));
    public final NumberSetting plateOpacity = add(new NumberSetting("PlateOpacity", 82, 0, 100, 1));

    public Nametags() {
        super("Nametags", "Custom player labels with health and distance", Category.RENDER);
        serverSuffix.visibleWhen(() -> nameplateMode.index() != 2);
    }

    /** Mask the presentation without writing over explicitly saved field switches. */
    public Nameplate.Options plateOptions() {
        return new Nameplate.Options(nameplateMode.index(), prefix.get(), serverSuffix.get(),
                nameplateScale.get().floatValue() / 100f);
    }

    /** TargetHUD and vanilla replacement must agree on who is eligible. */
    public boolean labelsPlayer(AbstractClientPlayerEntity player) {
        return isEnabled() && player != null && mc.player != null && mc.world != null
                && player != mc.player && player.isAlive() && !player.isSpectator()
                && mc.player.distanceTo(player) <= range.get();
    }

    public Nameplate.Data nameplate(AbstractClientPlayerEntity player) {
        if (!labelsPlayer(player)) return null;

        // Yarn 1.21.11: getNameForScoreboard() is the unmodified profile name.
        // Look up TAB even if the scoreboard already supplies a rank: the two can
        // carry different pieces of the visible label, including custom-font badges.
        String name = player.getNameForScoreboard();
        var team = player.getScoreboardTeam();
        var teamDecorated = team == null ? null : team.decorateName(player.getName());
        PlayerListEntry entry = mc.getNetworkHandler() == null ? null
                : mc.getNetworkHandler().getPlayerListEntry(player.getUuid());
        return Nameplate.Data.styled(name, player.getDisplayName(), teamDecorated,
                entry == null ? null : entry.getDisplayName(), plateOptions(),
                ping.get() && entry != null ? entry.getLatency() : null,
                health.get() ? player.getHealth() + player.getAbsorptionAmount() : null,
                distance.get() ? (double) mc.player.distanceTo(player) : null, Friends.contains(name));
    }
}
