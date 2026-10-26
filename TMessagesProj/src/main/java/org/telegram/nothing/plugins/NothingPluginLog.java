package org.telegram.nothing.plugins;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.telegram.messenger.FileLog;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * Thread-safe ring-buffer logger for NothingGram Plugin Developer Console.
 * Captures real-time logs from Chaquopy Python, Pine ART Hooks, and PluginManager.
 */
public class NothingPluginLog {

    public static final int TYPE_ALL = -1;
    public static final int TYPE_INFO = 0;
    public static final int TYPE_ERROR = 1;
    public static final int TYPE_HOOK = 2;
    public static final int TYPE_PYTHON = 3;

    private static final int MAX_ENTRIES = 1200;
    private static final LinkedList<LogEntry> entries = new LinkedList<>();
    private static final List<LogListener> listeners = new ArrayList<>();
    private static final Handler uiHandler = new Handler(Looper.getMainLooper());
    private static final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    public interface LogListener {
        void onNewLogEntry(LogEntry entry);
        void onLogsCleared();
    }

    public static class LogEntry {
        public final long timestamp;
        public final int type;
        public final String tag;
        public final String message;
        public final String trace;

        public LogEntry(int type, String tag, String message, String trace) {
            this.timestamp = System.currentTimeMillis();
            this.type = type;
            this.tag = tag != null ? tag : "Plugin";
            this.message = message != null ? message : "";
            this.trace = trace;
        }

        public String getFormattedTime() {
            synchronized (timeFormat) {
                return timeFormat.format(new Date(timestamp));
            }
        }

        public String getTypeBadge() {
            switch (type) {
                case TYPE_ERROR:
                    return "[ERROR]";
                case TYPE_HOOK:
                    return "[HOOK]";
                case TYPE_PYTHON:
                    return "[PYTHON]";
                case TYPE_INFO:
                default:
                    return "[INFO]";
            }
        }
    }

    public static void d(String tag, String msg) {
        addEntry(new LogEntry(TYPE_INFO, tag, msg, null));
        FileLog.d("[" + tag + "] " + msg);
    }

    public static void i(String tag, String msg) {
        addEntry(new LogEntry(TYPE_INFO, tag, msg, null));
        Log.i(tag, msg);
    }

    public static void w(String tag, String msg) {
        addEntry(new LogEntry(TYPE_INFO, tag, "[WARN] " + msg, null));
        Log.w(tag, msg);
    }

    public static void e(String tag, String msg, Throwable t) {
        String trace = null;
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            trace = sw.toString();
        }
        addEntry(new LogEntry(TYPE_ERROR, tag, msg, trace));
        FileLog.e("[" + tag + "] " + msg, t);
    }

    public static void hook(String pluginId, String target, String method, String details) {
        String msg = (pluginId != null ? "[" + pluginId + "] " : "") + target + "#" + method + (details != null ? " (" + details + ")" : "");
        addEntry(new LogEntry(TYPE_HOOK, "PineHook", msg, null));
    }

    public static void python(String pluginId, String msg) {
        String tag = pluginId != null ? pluginId : "Python";
        addEntry(new LogEntry(TYPE_PYTHON, tag, msg, null));
        Log.d("NothingPython", "[" + tag + "] " + msg);
    }

    private static void addEntry(LogEntry entry) {
        synchronized (entries) {
            if (entries.size() >= MAX_ENTRIES) {
                entries.removeFirst();
            }
            entries.addLast(entry);
        }

        uiHandler.post(() -> {
            synchronized (listeners) {
                for (LogListener l : listeners) {
                    try {
                        l.onNewLogEntry(entry);
                    } catch (Throwable ignore) {}
                }
            }
        });
    }

    public static List<LogEntry> getEntries(int filterType, String query) {
        List<LogEntry> result = new ArrayList<>();
        String q = query != null ? query.toLowerCase(Locale.US) : null;
        synchronized (entries) {
            for (LogEntry e : entries) {
                if (filterType != TYPE_ALL && e.type != filterType) {
                    continue;
                }
                if (q != null && !q.isEmpty()) {
                    boolean matchTag = e.tag.toLowerCase(Locale.US).contains(q);
                    boolean matchMsg = e.message.toLowerCase(Locale.US).contains(q);
                    boolean matchTrace = e.trace != null && e.trace.toLowerCase(Locale.US).contains(q);
                    if (!matchTag && !matchMsg && !matchTrace) {
                        continue;
                    }
                }
                result.add(e);
            }
        }
        return result;
    }

    public static void clear() {
        synchronized (entries) {
            entries.clear();
        }
        uiHandler.post(() -> {
            synchronized (listeners) {
                for (LogListener l : listeners) {
                    try {
                        l.onLogsCleared();
                    } catch (Throwable ignore) {}
                }
            }
        });
    }

    public static String dumpAllToString() {
        StringBuilder sb = new StringBuilder();
        synchronized (entries) {
            for (LogEntry e : entries) {
                sb.append(e.getFormattedTime()).append(" ")
                        .append(e.getTypeBadge()).append(" ")
                        .append("[").append(e.tag).append("] ")
                        .append(e.message).append("\n");
                if (e.trace != null) {
                    sb.append(e.trace).append("\n");
                }
            }
        }
        return sb.toString();
    }

    public static void addListener(LogListener listener) {
        synchronized (listeners) {
            if (!listeners.contains(listener)) {
                listeners.add(listener);
            }
        }
    }

    public static void removeListener(LogListener listener) {
        synchronized (listeners) {
            listeners.remove(listener);
        }
    }
}
