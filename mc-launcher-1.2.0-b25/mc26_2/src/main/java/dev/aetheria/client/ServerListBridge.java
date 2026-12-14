package dev.aetheria.client;

import dev.aetheria.client.common.ClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import java.lang.reflect.Method;
import java.util.*;

public final class ServerListBridge {
    private ServerListBridge() {}

    private static ServerList loadList(Minecraft mc) {
        ServerList sl = new ServerList(mc);
        sl.load();
        return sl;
    }

    private static void addEntry(ServerList sl, ServerData sd) {
        try {
            Method m = sl.getClass().getMethod("add", ServerData.class, boolean.class);
            m.invoke(sl, sd, Boolean.FALSE);
            return;
        } catch (Throwable ignored) {}
        try {
            Method m = sl.getClass().getMethod("add", ServerData.class);
            m.invoke(sl, sd);
        } catch (Throwable ignored) {}
    }

    private static ServerData makeServerData(String name, String address) {
        try {
            Class<?> typeCls = Class.forName("net.minecraft.client.multiplayer.ServerData$Type");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object otherType = Enum.valueOf((Class<Enum>) typeCls, "OTHER");
            return ServerData.class.getConstructor(String.class, String.class, typeCls).newInstance(name, address, otherType);
        } catch (Throwable t) {
            return null;
        }
    }

    public static synchronized void syncFromGame(Minecraft mc) {
        if (mc == null) return;
        try {
            ServerList sl = loadList(mc);
            ClientConfig cfg = ClientConfig.get();
            Set<String> cfgAddrs = new HashSet<String>();
            for (ClientConfig.ServerEntry e : cfg.savedServers) {
                if (e.address != null) cfgAddrs.add(e.address.trim().toLowerCase());
            }

            boolean cfgChanged = false;
            Set<String> mcAddrs = new HashSet<String>();
            for (int i = 0; i < sl.size(); i++) {
                ServerData sd = sl.get(i);
                if (sd == null || sd.ip == null || sd.ip.trim().isEmpty()) continue;
                String normIp = sd.ip.trim().toLowerCase();
                mcAddrs.add(normIp);
                if (!cfgAddrs.contains(normIp)) {
                    ClientConfig.ServerEntry entry = new ClientConfig.ServerEntry();
                    entry.id = "srv_mc_" + i + "_" + System.currentTimeMillis();
                    entry.name = (sd.name == null || sd.name.trim().isEmpty()) ? sd.ip.trim() : sd.name.trim();
                    entry.address = sd.ip.trim();
                    entry.pinned = false;
                    cfg.savedServers.add(entry);
                    cfgAddrs.add(normIp);
                    cfgChanged = true;
                }
            }
            if (cfgChanged) cfg.save();

            boolean slChanged = false;
            for (ClientConfig.ServerEntry e : cfg.savedServers) {
                if (e.address == null || e.address.trim().isEmpty()) continue;
                String normIp = e.address.trim().toLowerCase();
                if (!mcAddrs.contains(normIp)) {
                    ServerData sd = makeServerData(e.name != null ? e.name : e.address, e.address.trim());
                    if (sd != null) {
                        addEntry(sl, sd);
                        mcAddrs.add(normIp);
                        slChanged = true;
                    }
                }
            }
            if (slChanged) sl.save();
        } catch (Throwable ignored) {}
    }

    public static synchronized void addServer(Minecraft mc, String name, String address) {
        if (mc == null || address == null || address.trim().isEmpty()) return;
        try {
            ServerList sl = loadList(mc);
            String cleanAddr = address.trim();
            String cleanName = (name == null || name.trim().isEmpty()) ? cleanAddr : name.trim();
            for (int i = 0; i < sl.size(); i++) {
                ServerData sd = sl.get(i);
                if (sd != null && cleanAddr.equalsIgnoreCase(sd.ip)) {
                    sd.name = cleanName;
                    sl.save();
                    return;
                }
            }
            ServerData sd = makeServerData(cleanName, cleanAddr);
            if (sd != null) {
                addEntry(sl, sd);
                sl.save();
            }
        } catch (Throwable ignored) {}
    }

    public static synchronized void removeServer(Minecraft mc, String address) {
        if (mc == null || address == null || address.trim().isEmpty()) return;
        try {
            ServerList sl = loadList(mc);
            String cleanAddr = address.trim();
            boolean changed = false;
            for (int i = sl.size() - 1; i >= 0; i--) {
                ServerData sd = sl.get(i);
                if (sd != null && cleanAddr.equalsIgnoreCase(sd.ip)) {
                    sl.remove(sd);
                    changed = true;
                }
            }
            if (changed) sl.save();
        } catch (Throwable ignored) {}
    }

    public static synchronized void editServer(Minecraft mc, String oldAddress, String newName, String newAddress) {
        if (mc == null || newAddress == null || newAddress.trim().isEmpty()) return;
        try {
            ServerList sl = loadList(mc);
            String cleanOld = oldAddress == null ? "" : oldAddress.trim();
            String cleanNew = newAddress.trim();
            String cleanName = (newName == null || newName.trim().isEmpty()) ? cleanNew : newName.trim();
            boolean found = false;
            for (int i = 0; i < sl.size(); i++) {
                ServerData sd = sl.get(i);
                if (sd != null && cleanOld.equalsIgnoreCase(sd.ip)) {
                    sd.name = cleanName;
                    sd.ip = cleanNew;
                    found = true;
                }
            }
            if (!found) {
                ServerData sd = makeServerData(cleanName, cleanNew);
                if (sd != null) addEntry(sl, sd);
            }
            sl.save();
        } catch (Throwable ignored) {}
    }

    public static synchronized void swapServers(Minecraft mc, String addrA, String addrB) {
        if (mc == null || addrA == null || addrB == null) return;
        try {
            ServerList sl = loadList(mc);
            int idxA = -1, idxB = -1;
            for (int i = 0; i < sl.size(); i++) {
                ServerData sd = sl.get(i);
                if (sd == null) continue;
                if (idxA < 0 && addrA.trim().equalsIgnoreCase(sd.ip)) idxA = i;
                else if (idxB < 0 && addrB.trim().equalsIgnoreCase(sd.ip)) idxB = i;
            }
            if (idxA >= 0 && idxB >= 0 && idxA != idxB) {
                sl.swap(idxA, idxB);
                sl.save();
            }
        } catch (Throwable ignored) {}
    }

    public static void connect(Screen parent, Minecraft mc, String address, Runnable onFallback) {
        if (mc == null || address == null || address.trim().isEmpty()) {
            if (onFallback != null) onFallback.run();
            return;
        }
        final String clean = address.trim();
        mc.execute(() -> {
            try {
                ServerAddress srvAddr = ServerAddress.parseString(clean);
                ServerData srvData = makeServerData(clean, clean);
                if (srvAddr == null || srvData == null) {
                    if (onFallback != null) onFallback.run();
                    return;
                }
                Class<?> connCls = Class.forName("net.minecraft.client.gui.screens.ConnectScreen");
                Method best = null;
                for (Method m : connCls.getMethods()) {
                    if (!"startConnecting".equals(m.getName())) continue;
                    Class<?>[] pt = m.getParameterTypes();
                    if (pt.length >= 4 && pt[0].isAssignableFrom(Screen.class) && pt[1] == Minecraft.class
                            && pt[2] == ServerAddress.class && pt[3] == ServerData.class) {
                        best = m;
                        break;
                    }
                }
                if (best != null) {
                    Class<?>[] pt = best.getParameterTypes();
                    Object[] args = new Object[pt.length];
                    args[0] = parent;
                    args[1] = mc;
                    args[2] = srvAddr;
                    args[3] = srvData;
                    for (int i = 4; i < pt.length; i++) {
                        args[i] = (pt[i] == boolean.class || pt[i] == Boolean.class) ? Boolean.FALSE : null;
                    }
                    best.invoke(null, args);
                    return;
                }
            } catch (Throwable ignored) {}
            if (onFallback != null) onFallback.run();
        });
    }
}