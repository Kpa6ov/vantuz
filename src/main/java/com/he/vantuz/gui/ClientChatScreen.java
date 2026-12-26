package com.he.vantuz.gui;

import com.he.vantuz.VantuzClient;
import com.he.vantuz.module.extras.ClientChat;
import com.he.vantuz.relay.ClientChatPresence;
import com.he.vantuz.relay.RelayClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.he.vantuz.gui.ClientChatFormatting.*;

/** One client-only conversation. No Minecraft chat screen, commands, or chat network calls. */
public final class ClientChatScreen extends VantuzGlassScreen {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final String[] COLORS_RU = {
            "Чёрный", "Тёмно-синий", "Тёмно-зелёный", "Бирюзовый",
            "Тёмно-красный", "Фиолетовый", "Золотой", "Серый",
            "Тёмно-серый", "Синий", "Зелёный", "Голубой",
            "Красный", "Розовый", "Жёлтый", "Белый"};
    private static final String[] LABELS = {"?", "B", "S", "U", "I"};
    private static final String[] EFFECTS_RU = {
            "Мерцание", "Полужирный", "Зачёркнутый", "Подчёркнутый", "Курсив"};
    private static final String SHARE_LABEL = "Показывать сервер";
    private static final String SHARE_HINT = "Участники общего чата и групп увидят название,"
            + "\nадрес и значок вашего публичного сервера.";
    private static final String PUBLIC = RelayClient.PUBLIC;
    private final RelayClient relay = RelayClient.INSTANCE;
    private final Screen parent;
    private final ClientChatPeers peers = new ClientChatPeers();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, String> drafts = new HashMap<>();
    private final Map<String, Anim> transitions = new HashMap<>();
    private final Anim open = new Anim(0, 150);
    private final Map<RelayClient.Line, Message> layout = new LinkedHashMap<>(256, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<RelayClient.Line, Message> entry) {
            return size() > 200;
        }
    };
    private record Message(String time, String author, int bubbleWidth, List<Row> rows) {}
    private record Hit(int left, int top, int right, int bottom, Runnable action) {
        boolean contains(double x, double y) {
            return x >= left && x < right && y >= top && y < bottom;
        }
    }

    private GuiMetrics m;
    private TextFieldWidget field;
    private ClientChatBody body;
    private Style style = DEFAULT;
    private String room;
    private long session;
    private boolean chooseRoom;
    /** Rail and composer tools can fold away; the underlying room, editor, drafts and relay stay the same. */
    private boolean toolsVisible;
    // The full conversation list may be entered from the shell or be the F7 landing page.
    // These are view-local return targets. They never join/leave a group or survive a relay reset.
    private final RoomTrail roomTrail = new RoomTrail();
    private final EscapeGesture escape = new EscapeGesture();
    private boolean readingFromTools;
    private String feedback = "", tooltip = "";
    private long feedbackUntil;
    private int panelX, panelY;
    private int mouseX, mouseY;
    private int roomScroll, roomMax, maxScroll, target;
    private float scroll;
    private int newCount;
    private long countUntil;
    private boolean firstView = true;
    private boolean tooSmall;

    public ClientChatScreen() { this(null); }

    public ClientChatScreen(Screen parent) {
        super(Text.literal("Чат клиента"));
        this.parent = parent;
        toolsVisible=parent==null;
        // The global F7 shortcut keeps its lobby behavior; a page opened from the shell
        // does not change the selected conversation or room subscriptions.
        if (parent == null) relay.selectRoom(PUBLIC);
        room = relay.activeRoom();
        session = relay.sessionVersion();
        open.target(1);
    }

    private ClientChat module() {
        return VantuzClient.MODULES == null ? null : VantuzClient.MODULES.get(ClientChat.class);
    }

    @Override protected void init() {
        String draft = field == null ? "" : field.getText();
        int cursor = field == null ? 0 : field.getCursor();
        m = GuiMetrics.of(LiquidWindow.defaultScale(width, height, client.getWindow().getScaleFactor(), Theme.uiScale));
        tooSmall = m.u * client.getWindow().getScaleFactor() < .8f;
        panelX = (width - dp(980)) / 2;
        panelY = (height - dp(600)) / 2;
        body = new ClientChatBody(textRenderer);
        hits.clear();
        layout.clear();
        ClientChat chat = module();
        style = restored(chat == null ? "" : chat.messageStyle.get());
        field = new ClientChatField(textRenderer, x(238), y(532), dp(409), dp(28), m.u,
                this::error, () -> feedbackUntil = 0);
        field.setText(draft);
        field.setCursor(cursor, false);
        addDrawableChild(field);
        syncRoom();
    }

    @Override protected void setInitialFocus() {
        setInitialFocus(field);
    }

    private int dp(int value) { return m.dp(value); }
    private int x(int value) { return panelX + dp(value); }
    private int y(int value) { return panelY + dp(value); }
    private int radius() { return m.radius(11); }

    private void toggleTools() {
        toolsVisible=!toolsVisible;
        peers.dismiss(); layout.clear(); hits.clear();
        // Keep the text, selection, style and active room; only the geometry changes.
        setFocused(field);
    }

    private void error(String reason) {
        feedback = reason;
        feedbackUntil = System.nanoTime() + 3_000_000_000L;
    }

    private void changeStyle(char code) {
        style = style.toggle(code);
        feedbackUntil = 0;
        ClientChat chat = module();
        if (chat != null) {
            chat.messageStyle.set(style.prefix());
            if (VantuzClient.CONFIG != null) VantuzClient.CONFIG.save();
        }
        setFocused(field);
    }

    String readingRoom() {
        return !tooSmall && !chooseRoom && target == 0 && scroll < .5f && room.equals(relay.activeRoom())
                && session == relay.sessionVersion() ? room : null;
    }

    private boolean syncRoom() {
        synchronized (relay) {
            return syncRoom(relay.sessionVersion(), relay.activeRoom());
        }
    }

    /** Never move a private draft (including pasted content) to another room. */
    private boolean syncRoom(long version, String selected) {
        return syncRoom(version, selected, true);
    }

    private boolean syncRoom(long version, String selected, boolean rememberPrevious) {
        boolean lost = session != version;
        if (!lost && selected.equals(room)) return false;
        if (lost) {
            drafts.clear();
            roomTrail.clear();
            // The lobby is now a different destination, not a fallback for group input.
            if (!PUBLIC.equals(room) && PUBLIC.equals(selected)) chooseRoom = !relay.lastChangeWasLeave();
        } else {
            if (rememberPrevious) roomTrail.push(room);
            if (field.getText().isEmpty()) drafts.remove(room);
            else drafts.put(room, field.getText());
        }
        session = version;
        room = selected;
        if (!PUBLIC.equals(room)) chooseRoom = false;
        field.setText(drafts.getOrDefault(room, ""));
        layout.clear();
        transitions.clear();
        hits.clear();
        peers.dismiss();
        scroll = target = 0;
        feedbackUntil = 0;
        firstView = true;
        return true;
    }

    private void select(String id) {
        if (relay.selectRoom(id)) {
            chooseRoom = false;
            syncRoom();
            setFocused(field);
        } else error("Эта беседа уже недоступна");
    }

    private void send() {
        if (syncRoom() || chooseRoom || peers.menuOpen()) return;
        if (!allowed(field.getText())) {
            error("Не отправлено: уберите переносы и скрытые символы");
            return;
        }
        String message = wire(style, field.getText());
        if (message == null) {
            error(style.prefix().length() + field.getText().strip().length() > LIMIT
                    ? "Сократите текст: лимит 256 вместе с оформлением" : "Введите текст сообщения");
            return;
        }
        ClientChat chat = module();
        if (chat == null || !chat.isEnabled() || !chat.currentRelaySettings()
                || session != relay.sessionVersion() || !relay.sendChat(room, message)) {
            error("Не отправлено. Проверьте подключение и выбранную беседу");
            return;
        }
        drafts.remove(room);
        field.setText("");
        scroll = target = 0;
        feedbackUntil = 0;
        setFocused(field);
    }

    @Override public void render(DrawContext ctx, int mx, int my, float delta) {
        // Consume unread only through the very same snapshot that we render.
        // Frames arriving afterwards remain unread, even while the screen opens.
        RelayClient.View view = client.currentScreen == this && readingRoom() != null
                ? relay.viewReading(room, session) : relay.view();
        syncRoom(view.version(), view.roomId());
        hits.clear();
        tooltip = "";
        float previousScale = UiFont.scale();
        try {
            mouseX = mx;
            mouseY = my;
            float appear = open.value();
            if (tooSmall) ctx.fill(0, 0, width, height, 0x66000000);
            if (tooSmall) {
                UiFont.setScale(1f);
                UiFont.BODY.drawCenteredY(ctx, textRenderer, "Увеличьте окно", width / 2, height / 2, Theme.TEXT);
                return;
            }
            UiFont.setScale(m.u);
            panelY = (height - dp(600)) / 2 + Math.round((1 - appear) * dp(10));
            int fieldX=toolsVisible?238:58, fieldY=toolsVisible?532:484;
            field.setX(x(fieldX)); field.setY(y(fieldY));
            field.setWidth(dp(toolsVisible?409:736)); field.setHeight(dp(toolsVisible?28:38));
            LiquidSurface.draw(ctx,panelX,panelY,dp(980),dp(600),m.radius(LiquidAppearance.snapshot().radius()),mx,my,m.u);
            int separator=0x26f4fbff;
            ctx.fill(x(1),y(70),x(979),y(70)+1,separator);
            if(toolsVisible){
                ctx.fill(x(1),y(572),x(979),y(572)+1,separator);
                ctx.fill(x(214),y(70),x(214)+1,y(572),separator);
                ctx.fill(x(766),y(70),x(766)+1,y(572),separator);
                Theme.rounded(ctx,x(221),y(114),dp(538),dp(452),m.radius(17),0x310c1827);
                Theme.border(ctx,x(221),y(114),dp(538),dp(452),m.radius(17),0x22f4fbff);
            } else {
                Theme.rounded(ctx,x(30),y(144),dp(920),dp(395),m.radius(17),0x430c1827);
                Theme.border(ctx,x(30),y(144),dp(920),dp(395),m.radius(17),0x26f4fbff);
            }
            header(ctx);
            List<RelayClient.Room> rooms = view.rooms();
            RelayClient.Room current = rooms.stream().filter(r -> r.id().equals(room)).findFirst().orElse(null);
            if (firstView) {
                newCount = current == null ? 0 : current.unread();
                countUntil = System.nanoTime() + 4_000_000_000L;
                firstView = false;
            }
            if(toolsVisible) {
                rooms(ctx,rooms,current);
                log(ctx,composer(ctx),view.lines());
                footer(ctx);
                button(ctx,"back",backLabel(),120,81,82,24,false,backHint(),this::backOneLevel);
                // At the F7 landing page or inside a selected room, reading is a distinct
                // action from Back. From the shell's ordinary tools Back already folds it.
                if (parent == null || !roomTrail.isEmpty())
                    button(ctx,"read","Читать",488,81,76,24,false,"Скрыть панели и читать эту беседу",() -> {
                        readingFromTools = true;
                        toggleTools();
                    });
            } else {
                label(ctx,UiFont.CROSS_TITLE,"ClientChat",72,92,405,36,Theme.TEXT);
                boolean backHover = hit(29,93,33,33,this::backOneLevel);
                if (backHover) {
                    Theme.pill(ctx,x(29),y(93),dp(33),dp(33),0x18ffffff);
                    tooltip = backHint();
                }
                UiFont.CROSS_ICON.drawCenteredY(ctx,textRenderer,"\uE5C4",
                        x(29)+dp(33)/2,y(93)+dp(33)/2,LiquidControls.DIM);
                if (!readingFromTools) button(ctx,"tools","Беседы и оформление",756,94,194,30,false,
                        "Комнаты, участники, палитра и предпросмотр",this::toggleTools);
                label(ctx,UiFont.CENTER_16,current==null || PUBLIC.equals(room)?"Общий чат":current.name(),
                        47,161,620,20,Theme.TEXT);
                log(ctx,composer(ctx),view.lines());
                if(System.nanoTime()<feedbackUntil)
                    label(ctx,UiFont.CENTER_12,feedback,47,547,885,25,Theme.WARNING);
            }
            if (!chooseRoom) super.render(ctx, mx, my, delta);
            if(toolsVisible) peers.render(ctx,textRenderer,mx,my,x(767),y(112),dp(212),dp(459),view);
            if (!tooltip.isEmpty() && !peers.menuOpen()) drawTooltip(ctx);
        } finally {
            UiFont.setScale(previousScale);
        }
    }

    private void header(DrawContext ctx) {
        ClickGuiScreen.drawLiquidBrand(ctx, textRenderer, m, panelX, panelY);
        Theme.circle(ctx,x(234),y(35),dp(3), relay.connected()?Theme.ACCENT:Theme.DANGER);
        label(ctx,UiFont.CENTER_12,relay.status(),246,21,298,28,Theme.TEXT_DIM);
        ClientChat chat = module();
        if (chat != null) shareToggle(ctx, chat);
        String self = relay.selfNick();
        String display = self.isBlank() ? "Вы" : "Вы  ·  " + self;
        UiFont.TAB_BOLD.drawRightBaseline(ctx, textRenderer, UiFont.TAB_BOLD.trim(textRenderer, display, dp(176)),
                x(922), UiFont.TAB_BOLD.baselineInBox(y(15), dp(21)), Theme.TEXT);
        if (chat != null) {
            String state = chat.isEnabled() ? ClientChatPresence.localStatus() : "Чат выключен";
            UiFont.SMALL.drawRightBaseline(ctx, textRenderer, UiFont.SMALL.trim(textRenderer, state, dp(176)),
                    x(922), UiFont.SMALL.baselineInBox(y(37), dp(18)), Theme.TEXT_DIM);
            if (mouseX >= x(750) && mouseX < x(928) && mouseY >= y(37) && mouseY < y(55)) tooltip = state;
        }
    }

    private void shareToggle(DrawContext ctx, ClientChat chat) {
        final int left = 560, top = 22, w = 178, h = 24;
        boolean selected = chat.showServer.get();
        boolean hovered = hit(left, top, w, h, () -> {
            chat.setShareServer(!chat.showServer.get());
            if (VantuzClient.CONFIG != null) VantuzClient.CONFIG.save();
        });
        float fade = anim("share-hover", hovered, 120);
        Anim toggle = transitions.computeIfAbsent("share-active", key -> new Anim(selected ? 1f : 0f, 160));
        toggle.target(selected ? 1f : 0f);
        float active = toggle.value();
        Theme.rounded(ctx, x(left), y(top), dp(w), dp(h), radius(), Theme.SURFACE);
        Theme.border(ctx, x(left), y(top), dp(w), dp(h), radius(), Theme.mix(Theme.BORDER, Theme.ACCENT, .55f * fade));
        label(ctx, UiFont.BODY, SHARE_LABEL, left + 10, top, w - 56, h, Theme.TEXT);
        final int trackLeft = left + w - 42, trackTop = top + 4;
        int track = Theme.mix(Theme.SURFACE_ALT, Theme.ACCENT, active);
        boolean square = Theme.RADIUS <= 2;
        int trackW = dp(32), trackH = dp(17), knob = dp(11);
        int trackX = x(trackLeft), trackY = y(trackTop);
        int border = Theme.mix(Theme.BORDER, Theme.ACCENT, active);
        if (square) {
            Theme.rounded(ctx, trackX, trackY, trackW, trackH, m.radius(2), track);
            Theme.border(ctx, trackX, trackY, trackW, trackH, m.radius(2), border);
        } else {
            Theme.pillOutlined(ctx, trackX, trackY, trackW, trackH, track, border);
        }
        int knobX = trackX + dp(2) + Math.round((trackW - knob - 2 * dp(2)) * active);
        int knobY = trackY + (trackH - knob) / 2;
        int knobColor = Theme.mix(Theme.TEXT_DIM, Theme.BACKGROUND, active);
        if (square) Theme.rounded(ctx, knobX, knobY, knob, knob, m.radius(1), knobColor);
        else Theme.circle(ctx, knobX + knob / 2f, knobY + knob / 2f, knob / 2f, knobColor);
        if (hovered) tooltip = SHARE_HINT;
    }

    private void rooms(DrawContext ctx, List<RelayClient.Room> rooms, RelayClient.Room current) {
        label(ctx, UiFont.CENTER_16, "ClientChat", 18, 81, 98, 24, Theme.TEXT);
        label(ctx, UiFont.CENTER_16, current == null ? "Общий чат" : current.name(), 228, 81, parent == null || !roomTrail.isEmpty() ? 250 : 340, 24, Theme.TEXT);
        String scope = current != null && current.privateRoom() ? "Закрытая группа" : "Публичная беседа";
        if (newCount > 0 && System.nanoTime() < countUntil) scope = "Непрочитанных: " + newCount;
        UiFont.BODY.drawRightBaseline(ctx, textRenderer, UiFont.BODY.trim(textRenderer, scope, dp(172)),
                x(752), UiFont.BODY.baselineInBox(y(81), dp(24)), Theme.ACCENT);
        label(ctx, UiFont.BODY, "ПКМ по игроку · Присоединиться", 780, 81, 187, 24, Theme.TEXT_DIM);
        int visible = 11;
        roomMax = Math.max(0, rooms.size() - visible);
        roomScroll = Math.min(roomMax, roomScroll);
        for (int i = roomScroll; i < Math.min(rooms.size(), roomScroll + visible); i++) {
            RelayClient.Room item = rooms.get(i);
            int top = 116 + (i - roomScroll) * 34;
            boolean selected = item.id().equals(room) && !chooseRoom;
            boolean hovered = hit(10, top, 194, 32, () -> select(item.id()));
            float active = anim("room:" + item.id(), selected, 150);
            float hover = anim("room-hover:" + item.id(), hovered, 120);
            Theme.rounded(ctx, x(10), y(top), dp(194), dp(32), radius(),
                    Theme.alpha(Theme.ACCENT, Math.round(36 * active + 16 * hover)));
            if (active > 0) ctx.fill(x(10), y(top+7), x(10) + Math.max(1, dp(2)), y(top+25),
                    Theme.alpha(Theme.ACCENT, Math.round(255 * active)));
            int color = selected ? Theme.ACCENT : Theme.TEXT_DIM;
            UiFont.ICONS.drawCenteredY(ctx, textRenderer, item.privateRoom() ? "\ue897" : "\ue0cb",
                    x(26), y(top+16), color);
            label(ctx, UiFont.NAV, item.name(), 40, top, 126, 32, selected ? Theme.TEXT : Theme.TEXT_DIM);
            if (item.unread() > 0) {
                String count = item.unread() > 99 ? "99+" : String.valueOf(item.unread());
                Theme.pill(ctx, x(170), y(top+7), dp(28), dp(18), Theme.alpha(Theme.ACCENT, 40));
                UiFont.SMALL_BOLD.drawCenteredY(ctx, textRenderer, count, x(184), y(top+16), Theme.ACCENT);
            }
            if (hovered) tooltip = item.name();
        }
        if (roomMax > 0) {
            int thumb = Math.max(8, visible * 374 / rooms.size());
            int offset = (374 - thumb) * roomScroll / roomMax;
            Theme.pill(ctx, x(208), y(116 + offset), Math.max(1, dp(2)), dp(thumb), Theme.TEXT_DIM);
        }
        button(ctx, "groups", "Группы  +", 10, 532, 194, 28, false,
                "Создать группу, войти или выйти", () -> client.setScreen(new ClientChatRooms(this)));
        if (!relay.groupsAvailable()) {
            label(ctx, UiFont.HUD, "Группы недоступны на этом сервере", 12, 506, 190, 22, Theme.WARNING);
        }
    }

    private Message measure(RelayClient.Line line) {
        String author=line.system()?"Система":UiFont.SMALL_BOLD.trim(textRenderer,line.from(),dp(238));
        String time=TIME.format(Instant.ofEpochMilli(line.time()));
        List<Run> runs=line.system()?List.of(new Run(line.text(),DEFAULT)):parse(line.text());
        int wrapWidth=toolsVisible?364:664;
        List<Row> rows=wrap(runs,dp(wrapWidth),body::width);
        int width=UiFont.SMALL_BOLD.width(textRenderer,author)+dp(12)+UiFont.SMALL.width(textRenderer,time);
        for(Row row:rows) {
            int advance=0;
            for(var run:row.runs()) advance+=body.width(run.text(),run.style());
            width=Math.max(width,advance);
        }
        return new Message(time,author,Math.min(dp(wrapWidth+24),width+dp(24)),rows);
    }

    private int bubbleHeight(Message message,int rowH) {
        return dp(25)+message.rows.size()*rowH+dp(6);
    }

    private void log(DrawContext ctx, int bottom, List<RelayClient.Line> lines) {
        int top=y(toolsVisible?124:197), left=x(toolsVisible?234:47), right=x(toolsVisible?744:933), rowH=Math.max(1,dp(17)), gap=dp(8);
        if(bottom<=top) return;
        if (lines.isEmpty()) {
            int mid = (top + bottom) / 2;
            UiFont.ICONS.drawCenteredY(ctx, textRenderer, "\ue0cb", x(490), mid - dp(21), Theme.ACCENT);
            UiFont.NAME_BOLD.drawCenteredY(ctx, textRenderer, relay.connected() ? "Здесь пока тихо" : "Нет подключения",
                    x(490), mid, Theme.TEXT);
            UiFont.BODY.drawCenteredY(ctx, textRenderer, relay.connected() ? "Отправьте первое сообщение" : "Проверьте настройки ClientChat",
                    x(490), mid + dp(18), Theme.TEXT_DIM);
            maxScroll = target = 0;
            scroll = 0;
            return;
        }
        int total = 0;
        for (var line : lines) total += bubbleHeight(layout.computeIfAbsent(line,this::measure),rowH)+gap;
        total=Math.max(0,total-gap); // spacing is between bubbles, never before the first one
        maxScroll = Math.max(0, total - (bottom - top));
        target = Math.min(target, maxScroll);
        if(LiquidAppearance.snapshot().animationMs()==0) scroll=target;
        else scroll += (target - scroll) * .25f;
        if (Math.abs(scroll - target) < .5f) scroll = target;
        int cursor = (toolsVisible?bottom:Math.min(bottom,top+total)) + Math.round(scroll);
        ctx.enableScissor(left,top,right,bottom);
        try {
            for (int i = lines.size() - 1; i >= 0 && cursor > top; i--) {
                RelayClient.Line line = lines.get(i);
                Message message = layout.get(line);
                // computeIfAbsent also handles older messages evicted by the bounded LRU.
                if(message==null) message=layout.computeIfAbsent(line,this::measure);
                int h=bubbleHeight(message,rowH);
                cursor-=h;
                if(cursor<bottom) {
                    boolean mine=!relay.selfId().isEmpty() && relay.selfId().equals(line.senderId());
                    int bx=mine?right-message.bubbleWidth:left;
                    int bw=message.bubbleWidth, pad=dp(12);
                    Theme.rounded(ctx,bx,cursor,bw,h,m.radius(14),mine?Theme.alpha(Theme.ACCENT,45):0x19ffffff);
                    Theme.border(ctx,bx,cursor,bw,h,m.radius(14),mine?Theme.alpha(Theme.ACCENT,65):0x1bffffff);
                    int meta=UiFont.SMALL_BOLD.baselineInBox(cursor+dp(4),dp(17));
                    UiFont.SMALL_BOLD.drawBaseline(ctx,textRenderer,message.author,bx+pad,meta,
                            mine?Theme.ACCENT:Theme.TEXT_DIM);
                    UiFont.SMALL.drawRightBaseline(ctx,textRenderer,message.time,bx+bw-pad,meta,Theme.TEXT_DIM);
                    int baseline=UiFont.NAME.baselineInBox(cursor+dp(24),rowH);
                    for(Row row:message.rows){
                        if(baseline-rowH>bottom) break;
                        if(baseline+rowH>=top) body.draw(ctx,row,bx+pad,baseline);
                        baseline+=rowH;
                    }
                }
                cursor -= gap;
            }
        } finally {
            ctx.disableScissor();
        }
        if (maxScroll > 0) {
            int thumb = Math.max(dp(12), (bottom - top) * (bottom - top) / total);
            int at = bottom - thumb - Math.round((bottom - top - thumb) * scroll / maxScroll);
            Theme.pill(ctx, x(toolsVisible?748:937), at, Math.max(1, dp(3)), thumb, Theme.BORDER);
        }
    }

    private int composer(DrawContext ctx) {
        if (chooseRoom) {
            button(ctx, "lost", "Группа больше не открыта. Перейти в «Общий»", toolsVisible?228:47,
                    toolsVisible?532:484,toolsVisible?524:886,toolsVisible?28:38,
                    false, "Приватный черновик удалён", () -> select(PUBLIC));
            return y(toolsVisible?520:468);
        }
        if(!toolsVisible){
            Theme.rounded(ctx,x(47),y(484),dp(759),dp(38),m.radius(10),0x430b1637);
            Theme.border(ctx,x(47),y(484),dp(759),dp(38),m.radius(10),
                    field.isFocused()?Theme.alpha(Theme.ACCENT,155):0x30ffffff);
            button(ctx,"send","Отправить",819,484,114,38,true,"Отправить в эту беседу · Enter",this::send);
            return y(468);
        }
        String prefix = style.prefix();
        String draft = field.getText().strip();
        List<Row> preview = wrap(parse(prefix + (draft.isEmpty() ? "Пример сообщения" : draft)),
                dp(502), body::width);
        int rowH = dp(18);
        int previewTop = y(519) - rowH * preview.size();
        int toolY = 519 - 18 * preview.size() - 48;
        int divider = y(toolY - 12);
        ctx.fill(x(228), divider, x(752), divider + 1, Theme.BORDER);
        int swatch = dp(16);
        // UiShape rounds each circle's origin. Snap once and keep both diameters
        // and the selection bar the same parity, including at fractional UI scales.
        float snap = (swatch & 1) * .5f;
        float outerRadius = swatch * .5f;
        float innerRadius = outerRadius - m.radius(2);
        int markerInset = dp(3);
        for (int i = 0; i < COLORS.length(); i++) {
            int left = 228 + i * 18;
            char code = COLORS.charAt(i);
            boolean hovered = hit(left, toolY, 18, 24, () -> changeStyle(code));
            float glow = anim("color-hover-" + code, hovered, 120);
            float active = anim("color-" + code, style.color() == i, 160);
            float mid = x(left + 9) + snap, center = y(toolY + 12) + snap;
            Theme.circle(ctx, mid, center, outerRadius,
                    Theme.mix(Theme.BORDER, Theme.TEXT, Math.max(active, glow * .65f)));
            Theme.circle(ctx, mid, center, innerRadius, ClientChatBody.PALETTE[i]);
            if (active > 0) {
                int start = (int) (mid - outerRadius);
                int markerY = Math.max(y(toolY + 22), (int) (center + outerRadius));
                ctx.fill(start + markerInset, markerY, start + swatch - markerInset, markerY + 1,
                        Theme.alpha(Theme.ACCENT, Math.round(255 * active)));
            }
            if (hovered) tooltip = COLORS_RU[i] + " · &" + code + "  ·  Повторно: убрать цвет";
        }
        for (int i = 0; i < EFFECTS.length(); i++) {
            char code = EFFECTS.charAt(i);
            int left = 528 + i * 30;
            button(ctx, "effect-" + code, LABELS[i], left, toolY, 26, 24, style.has(code),
                    EFFECTS_RU[i] + " · &" + code, () -> changeStyle(code));
            if (code == 'm' || code == 'n') {
                int lineY = y(toolY + (code == 'm' ? 12 : 18));
                ctx.fill(x(left+9), lineY, x(left+17), lineY+1, style.has(code) ? Theme.ACCENT : Theme.TEXT);
            }
        }
        button(ctx, "reset", "Сброс", 684, toolY, 68, 24, false, "Сбросить сохранённое оформление · &r",
                () -> changeStyle('r'));
        label(ctx, UiFont.HUD, "ПРЕДПРОСМОТР", 228, toolY + 28, 180, 18, Theme.TEXT_DIM);
        int size = prefix.length() + draft.length();
        UiFont.HUD.drawRightBaseline(ctx, textRenderer, size + " / " + LIMIT, x(752),
                UiFont.HUD.baselineInBox(y(toolY+28), dp(18)), size > LIMIT ? Theme.DANGER : Theme.TEXT_DIM);
        ctx.enableScissor(x(228), previewTop, x(752), y(523));
        try {
            int baseline = UiFont.NAME.baselineInBox(previewTop, rowH);
            for (Row row : preview) {
                body.draw(ctx, row, x(228), baseline);
                baseline += rowH;
            }
        } finally {
            ctx.disableScissor();
        }
        Theme.rounded(ctx, x(228), y(532), dp(429), dp(28), radius(), Theme.SURFACE);
        Theme.border(ctx, x(228), y(532), dp(429), dp(28), radius(),
                Theme.alpha(Theme.ACCENT, field.isFocused() ? 130 : 50));
        button(ctx, "send", "Отправить", 663, 532, 89, 28, true, "Отправить в эту беседу · Enter", this::send);
        return divider - dp(10);
    }

    private void footer(DrawContext ctx) {
        boolean warning = System.nanoTime() < feedbackUntil;
        String hint = warning ? feedback : "Кнопки сохраняют стиль  ·  Коды &a &l &r действуют в сообщении  ·  && печатает &";
        label(ctx, UiFont.HUD, hint, 12, 572, 722, 28, warning ? Theme.WARNING : Theme.TEXT_DIM);
        UiFont.HUD.drawRightBaseline(ctx, textRenderer, "Enter  ·  Отправить      Esc  ·  " + backLabel(), x(968),
                UiFont.HUD.baselineInBox(y(572), dp(28)), Theme.TEXT_DIM);
    }

    private void label(DrawContext ctx, UiFont font, String text, int left, int top, int width, int height, int color) {
        font.drawBaseline(ctx, textRenderer, font.trim(textRenderer, text, dp(width)),
                x(left), font.baselineInBox(y(top), dp(height)), color);
    }

    private boolean hit(int left, int top, int w, int h, Runnable action) {
        Hit hit = new Hit(x(left), y(top), x(left+w), y(top+h), action);
        hits.add(hit);
        return hit.contains(mouseX, mouseY) && !peers.menuOpen();
    }

    private float anim(String key, boolean active, int duration) {
        Anim anim = transitions.computeIfAbsent(key, k -> new Anim(0, duration));
        anim.target(active ? 1f : 0f);
        return anim.value();
    }

    private void button(DrawContext ctx, String id, String label, int left, int top, int w, int h,
                        boolean selected, String hint, Runnable action) {
        boolean hovered = hit(left, top, w, h, action);
        float highlight = anim("hover-" + id, hovered, 120);
        float active = anim("active-" + id, selected, 160);
        int border = Theme.mix(Theme.BORDER, Theme.ACCENT, Math.max(active, highlight * .65f));
        Theme.rounded(ctx, x(left), y(top), dp(w), dp(h), radius(),
                Theme.mix(Theme.alpha(Theme.SURFACE,94), Theme.alpha(Theme.ACCENT,135), .40f * active + .16f * highlight));
        Theme.border(ctx, x(left), y(top), dp(w), dp(h), radius(), border);
        UiFont font = "close".equals(id) ? UiFont.CLOSE : UiFont.TAB_BOLD;
        font.drawCenteredY(ctx, textRenderer, font.trim(textRenderer, label, dp(w-8)),
                x(left + w / 2), y(top + h / 2), selected ? Theme.ACCENT : Theme.TEXT);
        if (hovered) tooltip = hint;
    }

    private void drawTooltip(DrawContext ctx) {
        final int pad = dp(10), lineHeight = Math.max(1, dp(13)), maxText = Math.min(dp(360), width - 2 * pad - 2);
        if (maxText <= 0) return;
        List<String> lines = tooltip.lines()
                .map(line -> UiFont.SMALL.trim(textRenderer, line, maxText)).toList();
        if (lines.isEmpty()) return;
        int w = lines.stream().mapToInt(line -> UiFont.SMALL.width(textRenderer, line)).max().orElse(0) + 2 * pad;
        int h = lines.size() * lineHeight + 2 * dp(6);
        int left = Math.clamp(mouseX - w / 2, 1, Math.max(1, width - w - 1));
        int preferred = SHARE_HINT.equals(tooltip) ? y(71) : mouseY > h + pad ? mouseY - h - dp(8) : mouseY + pad;
        int top = Math.clamp(preferred, 1, Math.max(1, height - h - 1));
        ctx.createNewRootLayer();
        LiquidSurface.drawCompact(ctx, left, top, w, h, radius(), 1f);
        for (int i = 0; i < lines.size(); i++) {
            int baseline = UiFont.SMALL.baselineInBox(top + dp(6) + i * lineHeight, lineHeight);
            UiFont.SMALL.drawBaseline(ctx, textRenderer, lines.get(i), left + pad, baseline, Theme.TEXT);
        }
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        if (tooSmall || syncRoom()) return true;
        if (toolsVisible && peers.mouseClicked(click)) return true;
        if (click.button() == 0) {
            for (Hit hit : hits) {
                if (hit.contains(click.x(), click.y())) {
                    hit.action.run();
                    return true;
                }
            }
        }
        if (!chooseRoom && field.isMouseOver(click.x(), click.y())) return super.mouseClicked(click, doubled);
        return true;
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if(tooSmall || syncRoom() || (toolsVisible && (peers.mouseScrolled(mx,my,vertical)||peers.menuOpen()))) return true;
        if(!toolsVisible){
            if(mx>=x(47) && mx<x(933) && my>=y(197) && my<y(468)){
                target=Math.clamp(target+(int)Math.signum(vertical)*dp(54),0,maxScroll);
                return true;
            }
            return false;
        }
        if (my < y(112) || my >= y(572)) return false;
        int ticks = (int) Math.signum(vertical);
        if (mx >= panelX && mx < x(214)) roomScroll = Math.clamp(roomScroll - ticks, 0, roomMax);
        else if (mx >= x(214) && mx < x(766)) target = Math.clamp(target + ticks * dp(54), 0, maxScroll);
        else return false;
        return true;
    }

    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            escape.press();
            return true;
        }
        if (tooSmall || syncRoom() || chooseRoom || peers.menuOpen()) return true;
        if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER) {
            send();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override public boolean keyReleased(KeyInput input) {
        if (input.isEscape()) {
            if (escape.release()) backOneLevel();
            return true;
        }
        return super.keyReleased(input);
    }

    @Override public boolean charTyped(CharInput input) {
        if (tooSmall || syncRoom() || chooseRoom || peers.menuOpen()) return true;
        return super.charTyped(input);
    }

    @Override public void removed() {
        escape.clear();
        peers.close();
        super.removed();
    }

    /** Press and autorepeat enter the same Yarn Screen callback. Pop on release so
     * the remainder of a held Escape cannot reach a parent screen or the game menu. */
    static final class EscapeGesture {
        private boolean armed;
        void press() { armed = true; }
        boolean release() { boolean pending = armed; armed = false; return pending; }
        void clear() { armed = false; }
    }

    static final class RoomTrail {
        private final ArrayDeque<String> rooms = new ArrayDeque<>();
        void push(String room) {
            if (rooms.size() == 64) rooms.removeFirst();
            rooms.addLast(room);
        }
        String pop() { return rooms.pollLast(); }
        boolean isEmpty() { return rooms.isEmpty(); }
        void clear() { rooms.clear(); }
    }

    enum BackTarget {
        READER_TO_TOOLS("К инструментам беседы"), PREVIOUS_ROOM("К предыдущей беседе"),
        TOOLS_TO_READER("К сообщению"), SHELL("Назад в Vantuz"), GAME("Закрыть чат");

        final String hint;
        BackTarget(String hint) { this.hint = hint; }

        static BackTarget forState(boolean hasParent, boolean tools, boolean reading, boolean previousRoom) {
            if (reading) return READER_TO_TOOLS;
            if (previousRoom) return PREVIOUS_ROOM;
            if (tools && hasParent) return TOOLS_TO_READER;
            return hasParent ? SHELL : GAME;
        }
    }

    private BackTarget backTarget() {
        return BackTarget.forState(parent != null, toolsVisible, readingFromTools, !roomTrail.isEmpty());
    }

    private String backLabel() { return backTarget() == BackTarget.GAME ? "Закрыть" : "Назад"; }
    private String backHint() { return backTarget().hint + " · Esc"; }

    private void backOneLevel() {
        if (client == null || client.currentScreen != this) return;
        if (peers.dismiss()) { setFocused(field); return; }
        BackTarget target;
        synchronized (relay) {
            if (syncRoom(relay.sessionVersion(), relay.activeRoom())) return;
            target = backTarget();
            if (target == BackTarget.PREVIOUS_ROOM) {
                // Both the epoch and local membership must still match. No leave or network action.
                for (String id; (id = roomTrail.pop()) != null; ) {
                    if (!id.equals(room) && relay.selectRoom(id)) {
                        syncRoom(session, id, false);
                        break;
                    }
                }
                setFocused(field);
                return;
            }
        }
        if (target == BackTarget.READER_TO_TOOLS || target == BackTarget.TOOLS_TO_READER) {
            readingFromTools = false;
            toggleTools();
        } else close();
    }

    @Override public void close() {
        if (client == null || client.currentScreen != this) return;
        roomTrail.clear();
        readingFromTools = false;
        toolsVisible = parent == null;
        hits.clear();
        layout.clear();
        if (parent != null) client.setScreen(parent);
        else super.close();
    }

    @Override public boolean shouldPause() { return false; }
}
