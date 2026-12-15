package dev.aetheria.client.common;

import com.google.gson.*;
import java.io.*;
import java.lang.reflect.Method;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public final class ServerPinger {
    public static class PingInfo {
        public volatile int pingMs = -1;
        public volatile int online = 0, max = 0;
        public volatile String motd = "Pinging...";
        public volatile String version = "";
        public volatile String faviconBase64 = "";
        public volatile boolean onlineFlag = false;
        public volatile boolean pinging = false;
        public volatile long updatedAtMs = 0L;
    }

    private static final Map<String, PingInfo> CACHE = new ConcurrentHashMap<String, PingInfo>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, new ThreadFactory() {
        @Override public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "aetheria-slp-pinger");
            t.setDaemon(true);
            return t;
        }
    });

    private ServerPinger() {}

    public static PingInfo get(String address) {
        if (address == null || address.trim().isEmpty()) return null;
        String key = address.trim().toLowerCase();
        PingInfo info = CACHE.get(key);
        if (info == null) {
            info = new PingInfo();
            CACHE.put(key, info);
            pingAsync(address.trim(), false);
        } else if (!info.pinging && System.currentTimeMillis() - info.updatedAtMs > 25000L) {
            pingAsync(address.trim(), false);
        }
        return info;
    }

    public static void pingAll(List<ClientConfig.ServerEntry> list, boolean force) {
        if (list == null) return;
        for (int i = 0; i < list.size(); i++) pingAsync(list.get(i).address, force);
    }

    private static String[] resolveSrv(String host) {
        try {
            Hashtable<String, String> env = new Hashtable<String, String>();
            env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
            env.put("java.naming.provider.url", "dns:");
            env.put("com.sun.jndi.dns.timeout.initial", "1500");
            env.put("com.sun.jndi.dns.timeout.retries", "1");
            Class<?> ctxCls = Class.forName("javax.naming.directory.InitialDirContext");
            Object ctx = ctxCls.getConstructor(Hashtable.class).newInstance(env);
            Method getAttrs = ctxCls.getMethod("getAttributes", String.class, String[].class);
            Object attrs = getAttrs.invoke(ctx, "_minecraft._tcp." + host, new String[]{"SRV"});
            Object attr = attrs.getClass().getMethod("get", String.class).invoke(attrs, "srv");
            if (attr != null) {
                Object val = attr.getClass().getMethod("get").invoke(attr);
                if (val != null) {
                    String[] parts = String.valueOf(val).trim().split("\\s+");
                    if (parts.length >= 4) {
                        String targetHost = parts[3].endsWith(".") ? parts[3].substring(0, parts[3].length() - 1) : parts[3];
                        return new String[]{targetHost, parts[2]};
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static void pingAsync(final String address, final boolean force) {
        if (address == null || address.trim().isEmpty()) return;
        final String clean = address.trim();
        final String key = clean.toLowerCase();
        PingInfo tmp = CACHE.get(key);
        if (tmp == null) { tmp = new PingInfo(); CACHE.put(key, tmp); }
        final PingInfo info = tmp;
        if (info.pinging) return;
        if (!force && System.currentTimeMillis() - info.updatedAtMs < 5000L) return;

        info.pinging = true;
        if (info.updatedAtMs == 0L) info.motd = "Pinging...";

        POOL.submit(new Runnable() {
            @Override public void run() {
                Socket sock = null;
                try {
                    String host = clean;
                    int port = 25565;
                    boolean explicitPort = false;
                    if (host.startsWith("[")) {
                        int end = host.indexOf(']');
                        if (end > 0) {
                            String rest = host.substring(end + 1);
                            host = host.substring(1, end);
                            if (rest.startsWith(":")) {
                                try { port = Integer.parseInt(rest.substring(1)); explicitPort = true; } catch (Exception ignored) {}
                            }
                        }
                    } else {
                        int colon = host.lastIndexOf(':');
                        if (colon > 0 && host.indexOf(':') == colon) {
                            try { port = Integer.parseInt(host.substring(colon + 1)); host = host.substring(0, colon); explicitPort = true; } catch (Exception ignored) {}
                        }
                    }

                    if (!explicitPort) {
                        String[] srv = resolveSrv(host);
                        if (srv != null) {
                            host = srv[0];
                            try { port = Integer.parseInt(srv[1]); } catch (Exception ignored) {}
                        }
                    }

                    sock = new Socket();
                    long tStart = System.nanoTime();
                    sock.connect(new InetSocketAddress(host, port), 3000);
                    sock.setSoTimeout(3000);
                    int tcpMs = Math.max(1, (int) ((System.nanoTime() - tStart) / 1_000_000L));

                    DataOutputStream out = new DataOutputStream(new BufferedOutputStream(sock.getOutputStream()));
                    DataInputStream in = new DataInputStream(new BufferedInputStream(sock.getInputStream()));

                    ByteArrayOutputStream hs = new ByteArrayOutputStream();
                    DataOutputStream hsOut = new DataOutputStream(hs);
                    writeVarInt(hsOut, 0x00);
                    writeVarInt(hsOut, 769);
                    byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
                    writeVarInt(hsOut, hostBytes.length);
                    hsOut.write(hostBytes);
                    hsOut.writeShort(port);
                    writeVarInt(hsOut, 1);
                    writeVarInt(out, hs.size());
                    out.write(hs.toByteArray());

                    writeVarInt(out, 1);
                    writeVarInt(out, 0x00);
                    out.flush();

                    readVarInt(in);
                    int id = readVarInt(in);
                    if (id != 0x00) throw new IOException("Bad status id");
                    int jsonLen = readVarInt(in);
                    if (jsonLen <= 0 || jsonLen > 1048576) throw new IOException("Bad json len");
                    byte[] jsonBytes = new byte[jsonLen];
                    in.readFully(jsonBytes);
                    String json = new String(jsonBytes, StandardCharsets.UTF_8);

                    int rttMs = tcpMs;
                    try {
                        long pingT0 = System.nanoTime();
                        ByteArrayOutputStream pq = new ByteArrayOutputStream();
                        DataOutputStream pqOut = new DataOutputStream(pq);
                        writeVarInt(pqOut, 0x01);
                        pqOut.writeLong(System.currentTimeMillis());
                        writeVarInt(out, pq.size());
                        out.write(pq.toByteArray());
                        out.flush();
                        int pLen = readVarInt(in);
                        if (pLen > 0 && readVarInt(in) == 0x01) {
                            in.readLong();
                            rttMs = Math.max(1, (int) ((System.nanoTime() - pingT0) / 1_000_000L));
                        }
                    } catch (Throwable ignored) {}

                    JsonObject root = new JsonParser().parse(json).getAsJsonObject();
                    if (root.has("players") && root.get("players").isJsonObject()) {
                        JsonObject pl = root.getAsJsonObject("players");
                        if (pl.has("online")) info.online = pl.get("online").getAsInt();
                        if (pl.has("max")) info.max = pl.get("max").getAsInt();
                    }
                    if (root.has("version") && root.get("version").isJsonObject()) {
                        JsonObject v = root.getAsJsonObject("version");
                        if (v.has("name")) info.version = stripFormatting(v.get("name").getAsString());
                    }
                    if (root.has("favicon") && root.get("favicon").isJsonPrimitive()) {
                        String fav = root.get("favicon").getAsString();
                        int comma = fav.indexOf("base64,");
                        info.faviconBase64 = comma >= 0 ? fav.substring(comma + 7).replaceAll("\\s+", "") : "";
                    }
                    if (root.has("description")) {
                        String desc = extractFormattedText(root.get("description")).replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
                        info.motd = desc.isEmpty() ? "Minecraft Server" : desc;
                    } else {
                        info.motd = "Minecraft Server";
                    }
                    info.pingMs = rttMs;
                    info.onlineFlag = true;
                } catch (Throwable t) {
                    info.onlineFlag = false;
                    info.pingMs = -1;
                    info.motd = "Can't connect to server";
                } finally {
                    info.pinging = false;
                    info.updatedAtMs = System.currentTimeMillis();
                    if (sock != null) try { sock.close(); } catch (Throwable ignored) {}
                }
            }
        });
    }

    private static String colorNameToCode(String name) {
        if (name == null) return "";
        String n = name.toLowerCase();
        if ("black".equals(n)) return "\u00a70"; if ("dark_blue".equals(n)) return "\u00a71";
        if ("dark_green".equals(n)) return "\u00a72"; if ("dark_aqua".equals(n)) return "\u00a73";
        if ("dark_red".equals(n)) return "\u00a74"; if ("dark_purple".equals(n)) return "\u00a75";
        if ("gold".equals(n)) return "\u00a76"; if ("gray".equals(n)) return "\u00a77";
        if ("dark_gray".equals(n)) return "\u00a78"; if ("blue".equals(n)) return "\u00a79";
        if ("green".equals(n)) return "\u00a7a"; if ("aqua".equals(n)) return "\u00a7b";
        if ("red".equals(n)) return "\u00a7c"; if ("light_purple".equals(n)) return "\u00a7d";
        if ("yellow".equals(n)) return "\u00a7e"; if ("white".equals(n)) return "\u00a7f";
        return "";
    }

    private static String extractFormattedText(JsonElement el) {
        if (el == null || el.isJsonNull()) return "";
        if (el.isJsonPrimitive()) return el.getAsString();
        StringBuilder sb = new StringBuilder();
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("color") && o.get("color").isJsonPrimitive()) sb.append(colorNameToCode(o.get("color").getAsString()));
            if (o.has("bold") && o.get("bold").getAsBoolean()) sb.append("\u00a7l");
            if (o.has("text")) sb.append(o.get("text").getAsString());
            if (o.has("extra") && o.get("extra").isJsonArray()) {
                for (JsonElement c : o.getAsJsonArray("extra")) sb.append(extractFormattedText(c));
            }
        } else if (el.isJsonArray()) {
            for (JsonElement c : el.getAsJsonArray()) sb.append(extractFormattedText(c));
        }
        return sb.toString();
    }

    private static String stripFormatting(String s) {
        return s == null ? "" : s.replaceAll("\\u00a7.", "");
    }

    private static void writeVarInt(DataOutput out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static int readVarInt(DataInput in) throws IOException {
        int numRead = 0, result = 0;
        byte read;
        do {
            read = in.readByte();
            result |= (read & 0x7F) << (7 * numRead);
            numRead++;
            if (numRead > 5) throw new IOException("VarInt too big");
        } while ((read & 0x80) != 0);
        return result;
    }
}