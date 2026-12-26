package com.he.vantuz.gui;

import static com.he.vantuz.gui.ClientChatScreen.BackTarget.*;

/** Return targets for the shell, F7 and inner presentation changes; no relay or game required. */
public final class ClientChatNavigationCheck {
    private static int checked;
    private static void route(boolean parent, boolean tools, boolean reading, boolean room,
                              ClientChatScreen.BackTarget expected) {
        if (forState(parent, tools, reading, room) != expected) throw new AssertionError(expected);
        checked++;
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError();
        checked++;
    }

    public static void main(String[] args) {
        route(true, false, false, false, SHELL);
        route(true, true, false, false, TOOLS_TO_READER);
        route(false, true, false, false, GAME);
        for (boolean fromGui : new boolean[]{false, true}) {
            route(fromGui, true, false, true, PREVIOUS_ROOM);
            route(fromGui, false, false, true, PREVIOUS_ROOM);
            route(fromGui, false, true, true, READER_TO_TOOLS);
            route(fromGui, false, true, false, READER_TO_TOOLS);
        }
        var history = new ClientChatScreen.RoomTrail();
        history.push("a"); history.push("b");
        check("b".equals(history.pop())); check("a".equals(history.pop())); check(history.isEmpty());
        history.push("old private"); history.clear(); check(history.pop() == null);
        for (int i = 0; i < 80; i++) history.push(Integer.toString(i));
        for (int i = 79; i >= 16; i--) check(Integer.toString(i).equals(history.pop()));
        check(history.isEmpty());

        var esc = new ClientChatScreen.EscapeGesture();
        check(!esc.release()); esc.press(); esc.press(); esc.press();
        check(esc.release()); check(!esc.release()); esc.press(); esc.clear(); check(!esc.release());
        esc.press(); check(esc.release());
        System.out.println("ClientChatNavigationCheck PASS: " + checked + " route/history/gesture assertions");
    }
}
