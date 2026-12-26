package com.he.vantuz.module.render;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.config.ConfigManager;
import com.he.vantuz.gui.UiFont;
import com.he.vantuz.gui.statistics.CenterData.Counts;
import com.he.vantuz.module.ModuleManager;
import com.he.vantuz.setting.ModeSetting;
import com.he.vantuz.statistics.Statistics;
import com.he.vantuz.statistics.Statistics.Summary;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;

import static com.he.vantuz.module.render.StatisticsHudLayout.*;

/** Runs headless with the real profile serializer and Inter metrics, without starting collection. */
public final class StatisticsHudCheck {
    private static void require(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    private static final int ALL = (1 << FIELDS.length) - 1;
    private static final Summary REFERENCE = new Summary(
            new Counts(1247,384,186,58,900,37,1000,264,100,21,5,96,0,0,
                    1600,213,1042,318,200,0,0,0,0,37), 12, 326 * 3_600_000L + 14 * 60_000L, true);
    // Eight actual values from the approved HTML, supplied by a synthetic summary, not by the renderer.
    private static final Summary MOCK = new Summary(
            new Counts(110,64,127,43,0,9,0,0,0,0,0,406,0,0,1000,463,0,0,0,0,0,0,0,537),4,0,true);
    private static final Summary EMPTY = new Summary(
            new Counts(0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0), 0, 0, true);
    private static final long BIG = Long.MAX_VALUE;
    private static final Summary WIDE = new Summary(
            new Counts(BIG,1,BIG,BIG,BIG,BIG,BIG,5e18,BIG,0,0,BIG,BIG,BIG,BIG,BIG,
                    BIG,BIG,BIG,0,0,0,0,BIG), BIG, BIG, true);

    public static void main(String[] args) throws Exception {
        require(!Statistics.summary(false).available(), "headless collector unexpectedly active");
        values(REFERENCE, "1 247","384","3,25","186","12","76,23%","37","326 ч 14 мин","96",
                "85,2%","≈ 2,64 м","1 042","318");
        values(EMPTY,"0","0","—","0","0","—","0","0 ч 0 мин","0","—","—","0","0");
        var missing = new Summary(new Counts(-1,-1,-1,-1,-1,-1,-1,Double.NaN,-1,Double.NaN,-1,-1,-1,-1,
                -1,-1,-1,-1,-1,Double.NaN,-1,-1,-1,-1),-1,-1,true);
        for (Field f : FIELDS) {
            require(f.value(missing).equals("—"), "unknown " + f);
            require(f.value(new Summary(REFERENCE.counts(), 15, 0, false)).equals("—"), "unavailable " + f);
        }
        require(Field.WIN_RATE.value(WIDE).equals("50,00%") && Field.ACCURACY.value(WIDE).equals("50,0%"),
                "denominator overflow");
        require(Field.KD.value(WIDE).equals("9223372036854775807,00"), "large K/D rounded through double");
        require(Field.KILLS.value(WIDE).equals("9 223 372 036 854 775 807"), "lost digits");
        final int mock = 831;
        int[][] css = {{474,136},{748,79},{348,93}};
        for (int mode = 0; mode < 3; mode++) {
            var ref = measure(MOCK,mode,mock,960,505,2,1,12,false,false);
            require(ref.width() == css[mode][0] && ref.height() == css[mode][1],"eight-field CSS mismatch: "+ref);
            require(Math.abs(2*ref.widgetWidth()-css[mode][0]) <= 1 && Math.abs(2*ref.widgetHeight()-css[mode][1]) <= 1,
                    "quantized reference box mismatch");
            require(ref.cells().stream().map(Cell::value).toList().equals(java.util.List.of("110","64","1,72","127","4","74,71%","406","46,3%")),
                    "genuine example values");
            require(measure(WIDE,mode,mock,1920,1080,2,1,12,false,false).width()>ref.width(),"long values must grow the box");
            var sequence = ref.cells().stream().map(Cell::field).toList();
            require(sequence.equals(java.util.List.of(Field.KILLS,Field.DEATHS,Field.KD,Field.WINS,Field.STREAK,
                    Field.WIN_RATE,Field.TOTEMS,Field.ACCURACY)),"order of eight sample fields");
            require(ref.cells().getLast().row() == (mode==ROW ? 0 : 1),"reference row");
            require(measure(REFERENCE,mode,0,980,600,1,1,12,false,true).scope().equals("Текущий сервер"),"server scope");
        }
        require(measure(REFERENCE,GRID,0,980,600,1,1,12,false,false).cells().size() == 1, "invalid saved mask");
        int cases = 0;
        for (int mode = 0; mode < 3; mode++) {
            for (int mask = 1; mask <= ALL; mask++) {
                check(REFERENCE, mode, mask, 980, 600, 1);
                cases++;
            }
            for (int mask : new int[]{1, 31, 128, 4096, ALL}) {
                for (int[] screen : new int[][]{{320,240},{632,341},{980,600},{960,540},{640,360},{480,270}}) {
                    for (float scale : new float[]{.5f,.6f,.75f,1,1.25f,1.6f,2}) {
                        for (var input : new Summary[]{EMPTY, REFERENCE, WIDE, missing}) {
                            check(input, mode, mask, screen[0], screen[1], scale);
                            cases++;
                        }
                    }
                }
            }
        }
        profile();
        require(!Statistics.summary(false).available(), "settings started collector");
        System.out.println("StatisticsHudCheck PASS: geometry=" + cases
                + " (8191 masks x 3 + viewport/scale extremes), 13 fields, unknown/empty/large values, profiles.");
    }

    private static void values(Summary sample, String... expected) {
        String[] actual = Arrays.stream(FIELDS).map(f -> f.value(sample)).toArray(String[]::new);
        require(Arrays.equals(expected, actual), Arrays.toString(actual));
    }

    private static void check(Summary sample, int mode, int mask, int width, int height, float scale) {
        int gui = width <= 480 ? 3 : width == 980 ? 1 : 2;
        Plan p = measure(sample,mode,mask,width,height,gui,scale,12,true,false);
        require(p.cells().size() == Integer.bitCount(mask), "hidden row");
        require(p.widgetWidth()>0 && p.widgetHeight()>0 && Math.round(p.widgetWidth()*scale) <= width
                && Math.round(p.widgetHeight()*scale) <= height, "screen overflow");
        require(p.scope().equals("Все аккаунты · 12 · неполно"), "scope label");
        require(p.padding()+14+HEAD.width(null,TITLE)<p.scopeX() && p.scopeX()+LABEL.width(null,p.scope())<=p.width()-p.padding(),"header collision");
        int bits = 0, lastX=0,lastY=-1;
        int[] counts = new int[FIELDS.length];
        int rows=0;
        for (Cell c : p.cells()) {
            int flag=1 << c.field().ordinal();
            require((bits & flag)==0,"duplicated field"); bits |= flag;
            counts[c.row()]++; rows=Math.max(rows,c.row()+1);
            require(c.x()>=p.padding() && c.y()>p.headY()+15 && c.x()+c.w()<=p.width()-p.padding()
                    && c.y()+c.h()<p.height(),"cell outside frame");
            require(c.row()!=lastY || c.x()>=lastX,"overlapping cells");
            require(c.row()>=lastY,"row order"); lastX=c.x()+c.w(); lastY=c.row();
            require(c.label().isEmpty()==(mode==ICONS),"label visibility");
            require(c.value().equals(c.field().value(sample)),"clipped/missing data");
            if (!c.label().isEmpty()) {
                require(c.labelX()>=c.x() && c.labelX()+LABEL.width(null,c.label())<c.x()+c.w(),"label clipping");
                require(c.labelY()-LABEL.capHeight()>=c.y()-1 && c.labelY()+LABEL.descent()<=c.y()+c.h(),"label height");
            }
            UiFont.setScale(valueScale(mode));
            try {
                require(c.valueX()>=c.x() && c.valueX()+VALUE.width(null,c.value())<c.x()+c.w(),"value clipped");
                require(c.valueY()-VALUE.capHeight()>=c.y()-1 && c.valueY()+VALUE.descent()<=c.y()+c.h()+1,"value height");
                if(mode!=ICONS) require(c.valueY()-VALUE.capHeight()>c.labelY()+1,"stacked text collision");
            } finally { UiFont.setScale(1); }
            if (mode!=ROW) {
                require(c.iconX()>=c.x() && c.iconX()+ICON<c.valueX() && c.iconY()>=c.y() && c.iconY()+ICON<=c.y()+c.h(),"icon collision");
                if(mode==GRID) require(c.iconX()+ICON<c.labelX(),"icon/label collision");
            }
        }
        require(bits == mask, "changed mask");
        require(counts[0]-counts[rows-1]<=1,"unbalanced rows");
        for (int j=1;j<rows;j++) require(counts[j-1]>=counts[j] && counts[j]>0,"empty middle row");
    }

    private static void profile() throws Exception {
        Path dir = Files.createTempDirectory("statistics-hud-");
        var previous = VantuzClient.MODULES;
        try {
            var ctor = ConfigManager.class.getDeclaredConstructor(Path.class);
            ctor.setAccessible(true);
            var hud = new StatisticsHud();
            require(hud.mask() == 31 && !hud.isEnabled() && !hud.currentOnly.get()
                    && hud.bind.get() == GLFW.GLFW_KEY_UNKNOWN && hud.centerKey.get() == GLFW.GLFW_KEY_UNKNOWN,
                    "initial state");
            require(hud.layout.get().equals("4 × 2") && hud.layout.toJson().getAsString().equals("Classic"),"default/absent field");
            String[] ids={"Classic","Horizontal","Minimal"};
            String[] display={"4 × 2","В один ряд","Иконки"};
            require(Arrays.equals(hud.layout.modes(),display),"mode order visible");
            for(int i=0;i<ids.length;i++){
                for(String spelling:new String[]{ids[i],display[i]}){
                    hud.layout.fromJson(new com.google.gson.JsonPrimitive(spelling));
                    require(hud.layout.get().equals(display[i]) && hud.layout.displayValue().equals(display[i])
                            && hud.layout.is(ids[i]) && hud.layout.index()==i && hud.layout.toJson().getAsString().equals(ids[i]),"mode migration "+spelling);
                }
                hud.layout.cycle();
                require(hud.layout.get().equals(display[(i+1)%3]),"cycle mode");
            }
            hud.layout.set("garbage"); require(hud.layout.is("Classic"),"unknown mode");
            require(ModuleManager.isHudElement(hud) && ModuleManager.isHudElement(new HudStats()), "HUD grouping");
            VantuzClient.MODULES = new ModuleManager();
            VantuzClient.MODULES.all().add(hud);
            var config = ctor.newInstance(dir);
            config.load();
            for (int i = 0; i < 5; i++) hud.rows[i].toggle();
            require(hud.mask() == 16, "last visible field");
            for (var row : hud.rows) row.fromJson(new com.google.gson.JsonPrimitive(false));
            require(hud.mask() == 1 && hud.rows[0].get() && hud.rows[0].toJson().getAsBoolean(),
                    "empty profile: HUD shows Kills but editor and saved settings are empty");
            hud.rows[8].fromJson(new com.google.gson.JsonPrimitive(true));
            require(hud.mask() == (1 << 8), "late selected row in sparse profile");
            for (var option : hud.rows) {
                require(StatisticsHud.hint(option.name) != null, "missing hint");
                option.set(true);
            }
            hud.layout.set("Horizontal");
            hud.currentOnly.set(true);
            hud.setScale(1.37f);
            hud.appearance.opacity.set(63d);
            hud.setOffset(-29,-14);
            ((ModeSetting)hud.settings.get("HUD Anchor")).set("Bottom Right");
            hud.centerKey.set(GLFW.GLFW_KEY_U);
            hud.setEnabled(true);
            Path file = dir.resolve("vantuz/profiles/hud09.json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"kind\":\"hud\",\"modules\":{}}");
            require(config.saveProfile("hud09").startsWith("Saved profile"), "save HUD profile");
            hud.layout.cycle();
            hud.setEnabled(false);
            hud.rows[8].toggle();
            hud.currentOnly.toggle();
            hud.setScale(.55f);
            hud.setOffset(1,2);
            hud.appearance.opacity.set(99d);
            hud.centerKey.set(GLFW.GLFW_KEY_UNKNOWN);
            require(config.loadProfile("hud09").startsWith("Loaded profile"), "restore HUD profile");
            restored(hud);
            config.save();
            VantuzClient.MODULES = new ModuleManager();
            var fresh = new StatisticsHud();
            VantuzClient.MODULES.all().add(fresh);
            ctor.newInstance(dir).load();
            restored(fresh);
        } finally {
            VantuzClient.MODULES = previous;
            try (var files = Files.walk(dir)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }

    private static void restored(StatisticsHud hud) {
        require(hud.isEnabled() && hud.mask() == ALL && hud.layout.is("Horizontal") && hud.currentOnly.get()
                && Math.abs(hud.scale()-1.37f) < .001f && hud.appearance.opacity.get() == 63d
                && hud.offsetX() == -29 && hud.offsetY() == -14
                && hud.settings.get("HUD Anchor").get().equals("Bottom Right")
                && hud.centerKey.get() == GLFW.GLFW_KEY_U, "settings not restored");
    }
}
