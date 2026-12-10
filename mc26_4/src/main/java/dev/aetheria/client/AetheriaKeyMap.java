package dev.aetheria.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aetheria.client.common.ClientState;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

public final class AetheriaKeyMap {
    private static final Map<String, Integer> NAME_TO_SDL = new LinkedHashMap<String, Integer>();
    private static final Map<Integer, String> SDL_TO_NAME = new LinkedHashMap<Integer, String>();

    static {
        try {
            for (Field f : InputConstants.class.getFields()) {
                int mod = f.getModifiers();
                if (!Modifier.isStatic(mod) || f.getType() != int.class) continue;
                String fn = f.getName();
                if (!fn.startsWith("KEY_")) continue;
                int val = f.getInt(null);
                String shortName = fn.substring(4);
                NAME_TO_SDL.put(shortName, Integer.valueOf(val));
                if (val > 0 && !SDL_TO_NAME.containsKey(Integer.valueOf(val))) {
                    SDL_TO_NAME.put(Integer.valueOf(val), normalizeToConfigName(shortName));
                }
            }
        } catch (Throwable ignored) {}

        alias("ALT", "LALT");
        alias("CTRL", "LCONTROL");
        alias("LCTRL", "LCONTROL");
        alias("RCTRL", "RCONTROL");
        alias("SHIFT", "LSHIFT");
        alias("ENTER", "RETURN");
        alias("EQUAL", "EQUALS");
        alias("KP_ENTER", "NUMPADENTER");
        for (int i = 0; i <= 9; i++) alias("KP" + i, "NUMPAD" + i);
    }

    private static void alias(String cfgName, String inputConstSuffix) {
        Integer v = NAME_TO_SDL.get(inputConstSuffix);
        if (v != null) NAME_TO_SDL.put(cfgName, v);
    }

    private static String normalizeToConfigName(String shortName) {
        if ("LCONTROL".equals(shortName)) return "LCTRL";
        if ("RCONTROL".equals(shortName)) return "RCTRL";
        if ("RETURN".equals(shortName)) return "ENTER";
        if ("EQUALS".equals(shortName)) return "EQUAL";
        if (shortName.startsWith("NUMPAD") && shortName.length() == 7) return "KP" + shortName.charAt(6);
        return shortName;
    }

    private AetheriaKeyMap() {}

    public static int fromName(String name, int fallback) {
        if (name == null || name.isEmpty()) return fallback;
        String u = name.trim().toUpperCase();
        if ("NONE".equals(u)) return -1;
        Integer found = NAME_TO_SDL.get(u);
        if (found != null) return found.intValue();
        if (u.startsWith("KEY_")) {
            try { return Integer.parseInt(u.substring(4)); } catch (Exception ignored) {}
        }
        return fallback;
    }

    public static int toCommonCode(int sdlCode) {
        String name = SDL_TO_NAME.get(Integer.valueOf(sdlCode));
        if (name != null) return ClientState.nameToGlfwKey(name, sdlCode);
        return sdlCode;
    }
}
