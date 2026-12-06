package dev.aetheria.client.common;

import com.google.gson.*;
import java.io.*;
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
        public volatile boolean onlineFlag = false;
        public volatile boolean pinging = false;
        public volatile long updatedAtMs = 0L;
    }

    private static final Map<String, PingInfo> CACHE = new ConcurrentHashMap<String, PingInfo>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "aetheria-slp-pinger");
        t.setDaemon(true);
        return t;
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
        for (int i = 0; i < list.size(); i++) {
            pingAsync(list.get(i).address, force);
        }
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

        POOL.submit(() -> {
            Socket sock = null;
            try {
                String host = clean;
                int port = 25565;
                if (host.startsWith("[")) {
                    int end = host.indexOf(']');
                    if (end > 0) {
                        String rest = host.substring(end + 1);
                        host = host.substring(1, end);
                        if (rest.startsWith(":")) try { port = Integer.parseInt(rest.substring(1)); } catch (Exception ignored) {}
                    }
                } else {
                    int colon = host.lastIndexOf(':');
                    if (colon > 0 && host.indexOf(':') == colon) {
                        try { port = Integer.parseInt(host.substring(colon + 1)); host = host.substring(0, colon); } catch (Exception ignored) {}
                    }
                }

                sock = new Socket();
                long tStart = System.nanoTime();
                sock.connect(new InetSocketAddress(host, port), 2500);
                sock.setSoTimeout(2500);
                int tcpMs = Math.max(1, (int) ((System.nanoTime() - tStart) / 1_000_000L));

                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(sock.getOutputStream()));
                DataInputStream in = new DataInputStream(new BufferedInputStream(sock.getInputStream()));

                // Handshake packet (0x00)
                ByteArrayOutputStream hs = new ByteArrayOutputStream();
                DataOutputStream hsOut = new DataOutputStream(hs);
                writeVarInt(hsOut, 0x00);
                writeVarInt(hsOut, 769);
                byte[] hostBytes = host.getBytes(StandardCharsets.UTF_8);
                writeVarInt(hsOut, hostBytes.length);
                hsOut.write(hostBytes);
                hsOut.writeShort(port);
                writeVarInt(hsOut, 1); // status
                writeVarInt(out, hs.size());
                out.write(hs.toByteArray());

                // Status request (0x00)
                writeVarInt(out, 1);
                writeVarInt(out, 0x00);
                out.flush();

                readVarInt(in); // packet length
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
                if (root.has("description")) {
                    String desc = extractText(root.get("description")).replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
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
        });
    }

    private static String extractText(JsonElement el) {
        if (el == null || el.isJsonNull()) return "";
        if (el.isJsonPrimitive()) return stripFormatting(el.getAsString());
        StringBuilder sb = new StringBuilder();
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("text")) sb.append(stripFormatting(o.get("text").getAsString()));
            if (o.has("extra") && o.get("extra").isJsonArray()) {
                for (JsonElement c : o.getAsJsonArray("extra")) sb.append(extractText(c));
            }
        } else if (el.isJsonArray()) {
            for (JsonElement c : el.getAsJsonArray()) sb.append(extractText(c));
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