package dev.aetheria.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.aetheria.client.common.ClientConfig;
import dev.aetheria.client.common.ClientState;
import net.fabricmc.loader.api.FabricLoader;

import javax.sound.sampled.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MusicEngine {
    public static final class LyricLine {
        public final long timeMs;
        public final String text;
        LyricLine(long timeMs, String text) { this.timeMs = timeMs; this.text = text; }
    }

    private static final int FFT_SIZE = 1024;
    private static final int MAX_BARS = 32;
    private static final Pattern LRC_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:\\.(\\d{1,3}))?\\]");

    private static final float[] SPECTRUM = new float[MAX_BARS];
    private static final float[] PCM_WIN = new float[FFT_SIZE];
    private static final double[] FFT_RE = new double[FFT_SIZE];
    private static final double[] FFT_IM = new double[FFT_SIZE];
    private static final double[] HANN = new double[FFT_SIZE];
    // Active State
    private static volatile boolean active = false, playing = false;
    private static volatile String curTitle = "", curArtist = "", curSource = "";
    private static volatile long curPosMs = 0L, curDurMs = 0L, lastPosSampleNs = 0L;
    private static volatile boolean localMode = false;
    private static volatile String localFileName = "";
    private static volatile boolean stopLocalFlag = false;
    private static volatile boolean localPaused = false;
    private static Thread localThread = null;
    private static Process mp3Proc = null;

    // SMTC Windows Bridge
    private static Process smtcProc = null;
    private static BufferedWriter smtcWriter = null;
    private static volatile boolean smtcHasMedia = false, smtcPlaying = false;
    private static volatile String smtcTitle = "", smtcArtist = "", smtcApp = "";
    private static volatile long smtcPosMs = 0L, smtcDurMs = 0L, smtcSampleNs = 0L;
    private static volatile boolean smtcAvailable = true;

    // Synced Lyrics State & Cache
    private static volatile List<LyricLine> activeLyrics = Collections.emptyList();
    private static volatile String lyricsLoadedKey = "";
    private static volatile String lyricsStatus = "No lyrics";
    private static final Map<String, List<LyricLine>> LYRICS_CACHE = new ConcurrentHashMap<String, List<LyricLine>>();
    private static final Set<String> LYRICS_FETCHING = ConcurrentHashMap.newKeySet();
    private static final ExecutorService LYRIC_POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "aetheria-lyrics-fetcher"); t.setDaemon(true); return t;
    });

    private static volatile int activeTrackIdx = -1;
    private static long lastPollNs = System.nanoTime();
    private static double synthPhase = 0.0;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { stopLocalPlayback(); if (smtcProc != null) try { smtcProc.destroyForcibly(); } catch (Throwable ignored) {} }, "aetheria-music-shutdown"));
        for (int i = 0; i < FFT_SIZE; i++) HANN[i] = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / (FFT_SIZE - 1)));
    }

    private MusicEngine() {}

    public static Path getMusicDir() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("aetheria").resolve("music");
        try { Files.createDirectories(p); } catch (Throwable ignored) {}
        return p;
    }

    public static Path getLyricsCacheDir() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("aetheria").resolve("lyrics_cache");
        try { Files.createDirectories(p); } catch (Throwable ignored) {}
        return p;
    }

    public static void openMusicFolder() {
        try {
            String p = getMusicDir().toAbsolutePath().toString();
            String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) new ProcessBuilder("explorer", p).start();
            else if (os.contains("mac")) new ProcessBuilder("open", p).start();
            else new ProcessBuilder("xdg-open", p).start();
        } catch (Throwable ignored) {}
    }

    public static String[] listLocalTracks() {
        File[] files = getMusicDir().toFile().listFiles((d, n) -> {
            String l = n.toLowerCase();
            return l.endsWith(".wav") || l.endsWith(".mp3") || l.endsWith(".m4a") || l.endsWith(".wma") || l.endsWith(".ogg");
        });
        if (files == null || files.length == 0) return new String[0];
        String[] out = new String[files.length];
        for (int i = 0; i < files.length; i++) out[i] = files[i].getName();
        Arrays.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static void tick() {
        ClientConfig cfg = ClientConfig.get();
        if (!cfg.getBool("music_enabled", true)) {
            if (localMode) stopLocalPlayback();
            active = false; playing = false;
            return;
        }
        String srcMode = cfg.getString("music_source", "auto").toLowerCase();
        boolean isWin = System.getProperty("os.name", "").toLowerCase().contains("win");
        if (isWin && !"local".equals(srcMode) && smtcAvailable) {
            ensureSmtcBridge();
        }

        long nowNs = System.nanoTime();
        float dt = Math.min(0.05F, Math.max(0.001F, (nowNs - lastPollNs) / 1_000_000_000.0F));
        lastPollNs = nowNs;

        if (localMode && !"smtc".equals(srcMode)) {
            active = true;
            playing = !localPaused;
            if (!localPaused && curDurMs > 0L && curPosMs > curDurMs + 400L) {
                nextTrack();
            }
            if (!localFileName.toLowerCase().endsWith(".wav")) {
                updateReactiveFallbackSpectrum(dt, playing);
            }
        } else if (smtcHasMedia && !"local".equals(srcMode)) {
            active = true;
            playing = smtcPlaying;
            curTitle = smtcTitle;
            curArtist = smtcArtist;
            curSource = smtcApp.isEmpty() ? "System Media" : smtcApp;
            curDurMs = smtcDurMs;
            if (smtcPlaying) {
                long elapsed = (nowNs - smtcSampleNs) / 1_000_000L;
                curPosMs = curDurMs > 0 ? Math.min(curDurMs, smtcPosMs + Math.max(0L, elapsed)) : (smtcPosMs + Math.max(0L, elapsed));
            } else {
                curPosMs = smtcPosMs;
            }
            updateReactiveFallbackSpectrum(dt, playing);
        } else {
            active = false;
            playing = false;
            curTitle = ""; curArtist = ""; curPosMs = 0L; curDurMs = 0L;
            decaySpectrum(dt);
        }

        // Sync Lyrics lookup when track changes
        if (active && !curTitle.isEmpty()) {
            String key = (curTitle + "|" + curArtist).toLowerCase();
            if (!key.equals(lyricsLoadedKey)) {
                lyricsLoadedKey = key;
                resolveLyricsAsync(curTitle, curArtist, curDurMs, localFileName);
            }
        } else {
            if (!lyricsLoadedKey.isEmpty()) {
                lyricsLoadedKey = "";
                activeLyrics = Collections.emptyList();
                lyricsStatus = "No track playing";
            }
        }
    }

    private static synchronized void ensureSmtcBridge() {
        if (smtcProc != null && smtcProc.isAlive()) return;
        try {
            String psScript = String.join("\n",
                "$ErrorActionPreference = 'SilentlyContinue'",
                "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
                "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
                "function Await($WinRtTask, $ResultType) {",
                "  $netTask = $asTask.MakeGenericMethod($ResultType).Invoke($null, @($WinRtTask))",
                "  $netTask.Wait(-1) | Out-Null",
                "  return $netTask.Result",
                "}",
                "$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType=WindowsRuntime]",
                "$mgr = Await ($mgrType::RequestAsync()) ($mgrType)",
                "$lastCmdMs = 0",
                "while ($true) {",
                "  if ([Console]::In.Peek() -ge 0) {",
                "    $cmd = [Console]::In.ReadLine()",
                "    $s = $mgr.GetCurrentSession()",
                "    if ($s) {",
                "      if ($cmd -eq 'TOGGLE') { $null = $s.TryTogglePlayPauseAsync() }",
                "      elseif ($cmd -eq 'NEXT') { $null = $s.TrySkipNextAsync() }",
                "      elseif ($cmd -eq 'PREV') { $null = $s.TrySkipPreviousAsync() }",
                "    }",
                "  }",
                "  $s = $mgr.GetCurrentSession()",
                "  if ($s) {",
                "    try {",
                "      $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType=WindowsRuntime])",
                "      $pb = $s.GetPlaybackInfo()",
                "      $tl = $s.GetTimelineProperties()",
                "      $st = if ($pb -and $pb.PlaybackStatus -eq 'Playing') { 1 } else { 0 }",
                "      $pos = [long]$tl.Position.TotalMilliseconds",
                "      $dur = [long]$tl.EndTime.TotalMilliseconds",
                "      $t = ($props.Title -replace '[\\t\\r\\n]', ' ').Trim()",
                "      $a = ($props.Artist -replace '[\\t\\r\\n]', ' ').Trim()",
                "      $app = ($s.SourceAppUserModelId -replace '[\\t\\r\\n]', ' ').Trim()",
                "      [Console]::Out.WriteLine(\"1`t$st`t$pos`t$dur`t$t`t$a`t$app\")",
                "    } catch { [Console]::Out.WriteLine('0') }",
                "  } else { [Console]::Out.WriteLine('0') }",
                "  [Console]::Out.Flush()",
                "  Start-Sleep -Milliseconds 350",
                "}"
            );
            String encoded = Base64.getEncoder().encodeToString(psScript.getBytes(StandardCharsets.UTF_16LE));
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded);
            pb.redirectErrorStream(true);
            smtcProc = pb.start();
            smtcWriter = new BufferedWriter(new OutputStreamWriter(smtcProc.getOutputStream(), StandardCharsets.UTF_8));
            Thread reader = new Thread(() -> {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(smtcProc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if ("0".equals(line.trim())) {
                            smtcHasMedia = false;
                            continue;
                        }
                        String[] parts = line.split("\t", -1);
                        if (parts.length >= 7 && "1".equals(parts[0])) {
                            smtcPlaying = "1".equals(parts[1]);
                            long p = Long.parseLong(parts[2]);
                            long d = Long.parseLong(parts[3]);
                            smtcPosMs = p;
                            smtcDurMs = d;
                            smtcSampleNs = System.nanoTime();
                            smtcTitle = parts[4];
                            smtcArtist = parts[5];
                            String appRaw = parts[6];
                            if (appRaw.toLowerCase().contains("spotify")) smtcApp = "Spotify";
                            else if (appRaw.toLowerCase().contains("chrome") || appRaw.toLowerCase().contains("edge") || appRaw.toLowerCase().contains("firefox")) smtcApp = "Browser";
                            else if (appRaw.toLowerCase().contains("apple")) smtcApp = "Apple Music";
                            else smtcApp = "System";
                            smtcHasMedia = !smtcTitle.isEmpty();
                        }
                    }
                } catch (Throwable ignored) {
                    smtcAvailable = false;
                }
            }, "aetheria-smtc-reader");
            reader.setDaemon(true);
            reader.start();
        } catch (Throwable t) {
            smtcAvailable = false;
        }
    }

    private static void sendSmtcCmd(String cmd) {
        try {
            if (smtcWriter != null) {
                smtcWriter.write(cmd);
                smtcWriter.newLine();
                smtcWriter.flush();
            }
        } catch (Throwable ignored) {}
    }

    public static void togglePlayPause() {
        if (localMode) {
            if (localFileName.toLowerCase().endsWith(".wav")) {
                localPaused = !localPaused;
            } else {
                stopLocalPlayback();
            }
            return;
        }
        String src = ClientConfig.get().getString("music_source", "auto");
        if (smtcHasMedia && !"local".equalsIgnoreCase(src)) {
            sendSmtcCmd("TOGGLE");
            smtcPlaying = !smtcPlaying;
            return;
        }
        String[] tracks = listLocalTracks();
        if (tracks.length > 0) {
            playLocalTrack(tracks[Math.max(0, activeTrackIdx % tracks.length)]);
        } else {
            ClientState.triggerToast("Play Spotify/Browser or add music to config/aetheria/music/");
        }
    }

    public static void nextTrack() {
        String src = ClientConfig.get().getString("music_source", "auto");
        if (!localMode && smtcHasMedia && !"local".equalsIgnoreCase(src)) {
            sendSmtcCmd("NEXT");
            return;
        }
        String[] tracks = listLocalTracks();
        if (tracks.length == 0) return;
        activeTrackIdx = (activeTrackIdx + 1) % tracks.length;
        playLocalTrack(tracks[activeTrackIdx]);
    }

    public static void prevTrack() {
        String src = ClientConfig.get().getString("music_source", "auto");
        if (!localMode && smtcHasMedia && !"local".equalsIgnoreCase(src)) {
            sendSmtcCmd("PREV");
            return;
        }
        String[] tracks = listLocalTracks();
        if (tracks.length == 0) return;
        activeTrackIdx = (activeTrackIdx - 1 + tracks.length) % tracks.length;
        playLocalTrack(tracks[activeTrackIdx]);
    }

    public static void playLocalTrack(String fileName) {
        if (fileName == null || fileName.isEmpty()) return;
        Path path = getMusicDir().resolve(fileName);
        if (!Files.exists(path)) return;
        stopLocalPlayback();

        String[] all = listLocalTracks();
        for (int i = 0; i < all.length; i++) if (all[i].equalsIgnoreCase(fileName)) { activeTrackIdx = i; break; }

        localMode = true;
        localPaused = false;
        stopLocalFlag = false;
        localFileName = fileName;
        String base = fileName.replaceAll("\\.[^.]+$", "");
        int dash = base.indexOf(" - ");
        if (dash > 0) {
            curArtist = base.substring(0, dash).trim();
            curTitle = base.substring(dash + 3).trim();
        } else {
            curTitle = base.trim();
            curArtist = "Local Track";
        }
        curSource = "Local";
        curPosMs = 0L;
        curDurMs = 0L;
        lastPosSampleNs = System.nanoTime();
        lyricsLoadedKey = "";

        if (fileName.toLowerCase().endsWith(".wav")) {
            startWavThread(path);
        } else {
            startWindowsMediaProcess(path);
        }
    }

    public static void stopLocalPlayback() {
        stopLocalFlag = true;
        localMode = false;
        localPaused = false;
        localFileName = "";
        if (mp3Proc != null) {
            try { mp3Proc.destroyForcibly(); } catch (Throwable ignored) {}
            mp3Proc = null;
        }
        if (localThread != null) {
            try { localThread.interrupt(); } catch (Throwable ignored) {}
            localThread = null;
        }
    }

    private static void startWavThread(final Path path) {
        localThread = new Thread(() -> {
            AudioInputStream raw = null, pcm = null;
            SourceDataLine line = null;
            try {
                raw = AudioSystem.getAudioInputStream(new BufferedInputStream(Files.newInputStream(path)));
                AudioFormat baseFmt = raw.getFormat();
                AudioFormat targetFmt = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED,
                    baseFmt.getSampleRate(), 16, baseFmt.getChannels(), baseFmt.getChannels() * 2, baseFmt.getSampleRate(), false);
                pcm = AudioSystem.getAudioInputStream(targetFmt, raw);

                long frames = raw.getFrameLength();
                if (frames > 0 && baseFmt.getFrameRate() > 0) {
                    curDurMs = Math.round((frames / (double) baseFmt.getFrameRate()) * 1000.0);
                }
                DataLine.Info info = new DataLine.Info(SourceDataLine.class, targetFmt);
                line = (SourceDataLine) AudioSystem.getLine(info);
                line.open(targetFmt, 8192);
                line.start();

                byte[] buf = new byte[4096];
                int channels = Math.max(1, targetFmt.getChannels());
                float sampleRate = targetFmt.getSampleRate();
                long totalFramesPlayed = 0;

                while (!stopLocalFlag) {
                    if (localPaused) {
                        Thread.sleep(25);
                        continue;
                    }
                    applyLineVolume(line);
                    int r = pcm.read(buf, 0, buf.length);
                    if (r == -1) break;
                    line.write(buf, 0, r);
                    int framesRead = r / (2 * channels);
                    totalFramesPlayed += framesRead;
                    curPosMs = Math.round((totalFramesPlayed / (double) sampleRate) * 1000.0);
                    feedPcmToFft(buf, r, channels);
                }
                if (line != null && !stopLocalFlag) line.drain();
            } catch (Throwable ignored) {
            } finally {
                if (line != null) try { line.close(); } catch (Throwable ignored) {}
                if (pcm != null) try { pcm.close(); } catch (Throwable ignored) {}
                if (raw != null) try { raw.close(); } catch (Throwable ignored) {}
            }
        }, "aetheria-wav-player");
        localThread.setDaemon(true);
        localThread.start();
    }

    private static void applyLineVolume(SourceDataLine line) {
        try {
            if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl fc = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
                float vol = (float) Math.max(0.0001, Math.min(1.0, ClientConfig.get().getDouble("music_volume", 0.80)));
                float dB = (float) (20.0 * Math.log10(vol));
                fc.setValue(Math.max(fc.getMinimum(), Math.min(fc.getMaximum(), dB)));
            }
        } catch (Throwable ignored) {}
    }

    private static void startWindowsMediaProcess(final Path path) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        localThread = new Thread(() -> {
            try {
                String safePath = path.toAbsolutePath().toString().replace("'", "''");
                double vol = Math.max(0.0, Math.min(1.0, ClientConfig.get().getDouble("music_volume", 0.80)));
                String ps = "Add-Type -AssemblyName PresentationCore; "
                    + "$mp = New-Object System.Windows.Media.MediaPlayer; "
                    + "$mp.Open([Uri]::new('" + safePath + "')); "
                    + "$mp.Volume = " + vol + "; "
                    + "$mp.Play(); "
                    + "Start-Sleep -Milliseconds 300; "
                    + "while ($true) { "
                    + "  $pos = [long]$mp.Position.TotalMilliseconds; "
                    + "  $dur = if ($mp.NaturalDuration.HasTimeSpan) { [long]$mp.NaturalDuration.TimeSpan.TotalMilliseconds } else { 0 }; "
                    + "  [Console]::Out.WriteLine(\"$pos`t$dur\"); [Console]::Out.Flush(); "
                    + "  if ($dur -gt 0 -and $pos -ge ($dur - 250)) { break }; "
                    + "  Start-Sleep -Milliseconds 200 "
                    + "}";
                ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", ps);
                mp3Proc = pb.start();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(mp3Proc.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while (!stopLocalFlag && (line = br.readLine()) != null) {
                        String[] p = line.trim().split("\t");
                        if (p.length >= 2) {
                            curPosMs = Long.parseLong(p[0]);
                            curDurMs = Long.parseLong(p[1]);
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }, "aetheria-mp3-player");
        localThread.setDaemon(true);
        localThread.start();
    }

    private static void feedPcmToFft(byte[] buf, int len, int channels) {
        int step = 2 * channels;
        int samples = len / step;
        if (samples <= 0) return;

        int shift = Math.min(FFT_SIZE, samples);
        System.arraycopy(PCM_WIN, shift, PCM_WIN, 0, FFT_SIZE - shift);
        int startSample = Math.max(0, samples - shift);
        for (int i = 0; i < shift; i++) {
            int bi = (startSample + i) * step;
            short s = (short) ((buf[bi] & 0xFF) | (buf[bi + 1] << 8));
            PCM_WIN[FFT_SIZE - shift + i] = s / 32768.0F;
        }

        for (int i = 0; i < FFT_SIZE; i++) {
            FFT_RE[i] = PCM_WIN[i] * HANN[i];
            FFT_IM[i] = 0.0;
        }
        fft(FFT_RE, FFT_IM);

        int half = FFT_SIZE / 2;
        for (int b = 0; b < MAX_BARS; b++) {
            int lo = Math.max(1, (int) Math.floor(Math.pow(half, b / (double) MAX_BARS)));
            int hi = Math.max(lo + 1, Math.min(half, (int) Math.ceil(Math.pow(half, (b + 1) / (double) MAX_BARS))));
            double sum = 0.0;
            for (int k = lo; k < hi; k++) sum += Math.hypot(FFT_RE[k], FFT_IM[k]);
            double avg = (sum / Math.max(1, hi - lo)) / (FFT_SIZE * 0.14);
            float target = (float) Math.max(0.03, Math.min(1.0, Math.pow(avg, 0.58)));
            SPECTRUM[b] = SPECTRUM[b] * 0.55F + target * 0.45F;
        }
    }

    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double tr = re[i]; re[i] = re[j]; re[j] = tr;
                double ti = im[i]; im[i] = im[j]; im[j] = ti;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2.0 * Math.PI / len;
            double wlenR = Math.cos(ang), wlenI = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double wR = 1.0, wI = 0.0;
                for (int j = 0; j < len / 2; j++) {
                    double uR = re[i + j], uI = im[i + j];
                    double vR = re[i + j + len / 2] * wR - im[i + j + len / 2] * wI;
                    double vI = re[i + j + len / 2] * wI + im[i + j + len / 2] * wR;
                    re[i + j] = uR + vR; im[i + j] = uI + vI;
                    re[i + j + len / 2] = uR - vR; im[i + j + len / 2] = uI - vI;
                    double nextWR = wR * wlenR - wI * wlenI;
                    wI = wR * wlenI + wI * wlenR;
                    wR = nextWR;
                }
            }
        }
    }

    private static void updateReactiveFallbackSpectrum(float dt, boolean isPlaying) {
        if (!isPlaying) { decaySpectrum(dt); return; }
        synthPhase += dt * 4.5;
        double beat = Math.pow(0.5 + 0.5 * Math.sin(synthPhase * 2.1), 2.0);
        for (int i = 0; i < MAX_BARS; i++) {
            double bandShape = Math.exp(-Math.pow((i - 6.0) / 14.0, 2.0)) * 0.55 + 0.25;
            double wave = 0.5 + 0.5 * Math.sin(synthPhase * (1.2 + i * 0.14) + i * 0.7);
            float tgt = (float) Math.max(0.08, Math.min(0.96, (0.18 + 0.55 * wave + 0.28 * beat) * bandShape));
            SPECTRUM[i] += (tgt - SPECTRUM[i]) * Math.min(1.0F, dt * 14.0F);
        }
    }

    private static void decaySpectrum(float dt) {
        for (int i = 0; i < MAX_BARS; i++) SPECTRUM[i] = Math.max(0.03F, SPECTRUM[i] - dt * 2.2F);
    }

    // ==================== LYRICS RESOLVER & LRC PARSER ====================
    public static void reloadCurrentLyrics() {
        lyricsLoadedKey = "";
        if (active && !curTitle.isEmpty()) {
            String key = (curTitle + "|" + curArtist).toLowerCase();
            LYRICS_CACHE.remove(key);
            resolveLyricsAsync(curTitle, curArtist, curDurMs, localFileName);
        }
    }

    private static void resolveLyricsAsync(final String title, final String artist, final long durMs, final String localFile) {
        final String key = (title + "|" + artist).toLowerCase();
        List<LyricLine> cached = LYRICS_CACHE.get(key);
        if (cached != null) {
            activeLyrics = cached;
            lyricsStatus = cached.isEmpty() ? "No synced lyrics found" : ("Synced (" + cached.size() + " lines)");
            return;
        }
        if (!LYRICS_FETCHING.add(key)) return;
        lyricsStatus = "Searching synced lyrics...";

        LYRIC_POOL.submit(() -> {
            try {
                List<LyricLine> found = null;
                // 1. Local .lrc next to local audio
                if (localFile != null && !localFile.isEmpty()) {
                    Path lrcPath = getMusicDir().resolve(localFile.replaceAll("\\.[^.]+$", ".lrc"));
                    if (Files.exists(lrcPath)) {
                        found = parseLrc(new String(Files.readAllBytes(lrcPath), StandardCharsets.UTF_8));
                    }
                }
                // 2. Disk lyrics cache
                Path diskCache = getLyricsCacheDir().resolve(Math.abs(key.hashCode()) + ".lrc");
                if ((found == null || found.isEmpty()) && Files.exists(diskCache)) {
                    found = parseLrc(new String(Files.readAllBytes(diskCache), StandardCharsets.UTF_8));
                }
                // 3. LRCLIB synced lyrics lookup
                if ((found == null || found.isEmpty()) && ClientConfig.get().getBool("lyrics_online_fetch", true)) {
                    String rawLrc = fetchFromLrcLib(title, artist, durMs);
                    if (rawLrc != null && !rawLrc.isEmpty()) {
                        found = parseLrc(rawLrc);
                        if (!found.isEmpty()) {
                            try {
            Files.write(diskCache, rawLrc.getBytes(StandardCharsets.UTF_8));
            File[] cachedFiles = getLyricsCacheDir().toFile().listFiles((d, n) -> n.endsWith(".lrc"));
            if (cachedFiles != null && cachedFiles.length > 100) {
                Arrays.sort(cachedFiles, Comparator.comparingLong(File::lastModified));
                for (int i = 0; i < cachedFiles.length - 100; i++) cachedFiles[i].delete();
            }
        } catch (Throwable ignored) {}
                        }
                    }
                }
                if (found == null) found = Collections.emptyList();
                LYRICS_CACHE.put(key, found);
                if (key.equals(lyricsLoadedKey)) {
                    activeLyrics = found;
                    lyricsStatus = found.isEmpty() ? "No synced lyrics found" : ("Synced (" + found.size() + " lines)");
                }
            } catch (Throwable t) {
                if (key.equals(lyricsLoadedKey)) {
                    activeLyrics = Collections.emptyList();
                    lyricsStatus = "Lyrics lookup error";
                }
            } finally {
                LYRICS_FETCHING.remove(key);
            }
        });
    }

    private static String fetchFromLrcLib(String title, String artist, long durMs) {
        String cleanTitle = title.replaceAll("\\s*\\([^)]*\\)", "").replaceAll("\\s*\\[[^]]*\\]", "").trim();
        String cleanArtist = artist == null ? "" : artist.trim();
        try {
            if (!cleanArtist.isEmpty()) {
                String u = "https://lrclib.net/api/get?track_name=" + URLEncoder.encode(cleanTitle, "UTF-8")
                    + "&artist_name=" + URLEncoder.encode(cleanArtist, "UTF-8")
                    + (durMs > 5000 ? ("&duration=" + (durMs / 1000L)) : "");
                String json = httpGet(u);
                if (json != null) {
                    JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
                    if (obj.has("syncedLyrics") && !obj.get("syncedLyrics").isJsonNull()) {
                        String s = obj.get("syncedLyrics").getAsString();
                        if (!s.isEmpty()) return s;
                    }
                }
            }
            String q = URLEncoder.encode((cleanTitle + " " + cleanArtist).trim(), "UTF-8");
            String arrJson = httpGet("https://lrclib.net/api/search?q=" + q);
            if (arrJson != null) {
                JsonArray arr = JsonParser.parseString(arrJson).getAsJsonArray();
                for (JsonElement el : arr) {
                    if (!el.isJsonObject()) continue;
                    JsonObject o = el.getAsJsonObject();
                    if (o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()) {
                        String s = o.get("syncedLyrics").getAsString();
                        if (!s.isEmpty()) return s;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String httpGet(String urlStr) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(5000); conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "AetheriaClient/1.2 (https://github.com/aetheria-client)");
            if (conn.getResponseCode() != 200) return null;
            try (InputStream is = conn.getInputStream(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096]; int r;
                while ((r = is.read(buf)) != -1) baos.write(buf, 0, r);
                return new String(baos.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) { return null; }
    }

    private static List<LyricLine> parseLrc(String raw) {
        List<LyricLine> out = new ArrayList<LyricLine>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\\r?\\n")) {
            Matcher m = LRC_TIME.matcher(line);
            List<Long> stamps = new ArrayList<Long>();
            int lastEnd = 0;
            while (m.find()) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String msStr = m.group(3);
                long ms = 0L;
                if (msStr != null) {
                    if (msStr.length() == 1) ms = Long.parseLong(msStr) * 100L;
                    else if (msStr.length() == 2) ms = Long.parseLong(msStr) * 10L;
                    else ms = Long.parseLong(msStr.substring(0, 3));
                }
                stamps.add(Long.valueOf(min * 60_000L + sec * 1000L + ms));
                lastEnd = m.end();
            }
            String txt = line.substring(lastEnd).trim();
            if (!stamps.isEmpty() && !txt.isEmpty()) {
                for (Long ts : stamps) out.add(new LyricLine(ts.longValue(), txt));
            }
        }
        out.sort(Comparator.comparingLong(a -> a.timeMs));
        return out;
    }

    private static int findActiveLyricIdx() {
        List<LyricLine> list = activeLyrics;
        if (list == null || list.isEmpty()) return -1;
        long offsetMs = Math.round(ClientConfig.get().getDouble("lyrics_time_offset", 0.0) * 1000.0);
        long t = curPosMs + offsetMs;
        int lo = 0, hi = list.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (list.get(mid).timeMs <= t) { ans = mid; lo = mid + 1; }
            else hi = mid - 1;
        }
        return ans;
    }

    public static boolean isActive() { return active; }
    public static boolean isPlaying() { return playing; }
    public static String getTitle() { return curTitle; }
    public static String getArtist() { return curArtist; }
    public static String getSourceLabel() { return curSource; }
    public static long getPositionMs() { return curPosMs; }
    public static long getDurationMs() { return curDurMs; }
    public static boolean hasLyrics() { return !activeLyrics.isEmpty(); }
    public static String getLyricsStatus() { return lyricsStatus; }

    public static float[] getSpectrum(int bars) {
        int n = Math.max(1, Math.min(MAX_BARS, bars));
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            int src = Math.min(MAX_BARS - 1, (i * MAX_BARS) / n);
            out[i] = SPECTRUM[src];
        }
        return out;
    }

    public static int getCurrentLyricIndex() { return findActiveLyricIdx(); }
    public static String getCurrentLyricText() {
        int idx = findActiveLyricIdx();
        List<LyricLine> list = activeLyrics;
        if (idx >= 0 && idx < list.size()) return list.get(idx).text;
        return (!list.isEmpty() && curPosMs < list.get(0).timeMs) ? "\u266A ..." : "";
    }
    public static String getLyricRelative(int delta) {
        int idx = findActiveLyricIdx();
        List<LyricLine> list = activeLyrics;
        if (list.isEmpty()) return "";
        int t = (idx < 0 ? -1 : idx) + delta;
        return (t >= 0 && t < list.size()) ? list.get(t).text : "";
    }
    public static float getCurrentLyricProgress() {
        int idx = findActiveLyricIdx();
        List<LyricLine> list = activeLyrics;
        if (idx < 0 || idx >= list.size()) return 0.0F;
        long offsetMs = Math.round(ClientConfig.get().getDouble("lyrics_time_offset", 0.0) * 1000.0);
        long t = curPosMs + offsetMs;
        long t0 = list.get(idx).timeMs;
        long t1 = (idx + 1 < list.size()) ? list.get(idx + 1).timeMs : Math.max(t0 + 4000L, curDurMs);
        return Math.max(0.0F, Math.min(1.0F, (t - t0) / (float) Math.max(400L, t1 - t0)));
    }
}