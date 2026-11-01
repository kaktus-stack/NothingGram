package org.telegram.nothing.ssh;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.ChannelShell;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Background SSH Client utilizing JSch (modern mwiede fork).
 * Supports both interactive Shell sessions (PTY) and one-shot Exec commands.
 */
public class NothingSshClient {

    public interface TerminalCallback {
        void onConnected();
        void onOutput(String text);
        void onError(String error);
        void onDisconnected();
    }

    private final NothingSshProfile profile;
    private final TerminalCallback callback;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private Session session;
    private ChannelShell shellChannel;
    private OutputStream shellOutputStream;
    private Thread readThread;
    private volatile boolean isRunning = false;

    public NothingSshClient(NothingSshProfile profile, TerminalCallback callback) {
        this.profile = profile;
        this.callback = callback;
    }

    public void connect() {
        new Thread(() -> {
            try {
                JSch jsch = new JSch();

                if (profile.authType == NothingSshProfile.AUTH_KEY && !TextUtils.isEmpty(profile.keyFileName)) {
                    File keyFile = new File(NothingSshConfig.getKeysDirectory(), profile.keyFileName);
                    if (keyFile.exists()) {
                        if (!TextUtils.isEmpty(profile.keyPassphrase)) {
                            jsch.addIdentity(keyFile.getAbsolutePath(), profile.keyPassphrase);
                        } else {
                            jsch.addIdentity(keyFile.getAbsolutePath());
                        }
                    } else {
                        File direct = new File(profile.keyFileName);
                        if (direct.exists()) {
                            if (!TextUtils.isEmpty(profile.keyPassphrase)) {
                                jsch.addIdentity(direct.getAbsolutePath(), profile.keyPassphrase);
                            } else {
                                jsch.addIdentity(direct.getAbsolutePath());
                            }
                        }
                    }
                }

                session = jsch.getSession(profile.username, profile.host, profile.port);
                if (profile.authType == NothingSshProfile.AUTH_PASSWORD && !TextUtils.isEmpty(profile.password)) {
                    session.setPassword(profile.password);
                }

                session.setConfig("StrictHostKeyChecking", "no");
                session.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password");
                session.setTimeout(15000);
                session.connect();

                shellChannel = (ChannelShell) session.openChannel("shell");
                shellChannel.setPtyType("xterm");
                shellChannel.setPtySize(80, 24, 640, 480);

                InputStream in = shellChannel.getInputStream();
                shellOutputStream = shellChannel.getOutputStream();
                shellChannel.connect(10000);

                isRunning = true;
                profile.lastConnected = System.currentTimeMillis();
                NothingSshConfig.addOrUpdateProfile(profile);

                postMain(() -> {
                    if (callback != null) callback.onConnected();
                });

                readThread = new Thread(() -> {
                    byte[] buffer = new byte[2048];
                    try {
                        while (isRunning && shellChannel != null && shellChannel.isConnected()) {
                            int len = in.read(buffer);
                            if (len > 0) {
                                String text = new String(buffer, 0, len, StandardCharsets.UTF_8);
                                postMain(() -> {
                                    if (callback != null) callback.onOutput(text);
                                });
                            } else if (len == -1) {
                                break;
                            }
                        }
                    } catch (Exception e) {
                        if (isRunning) {
                            postMain(() -> {
                                if (callback != null) callback.onError("Read error: " + e.getMessage());
                            });
                        }
                    } finally {
                        disconnect();
                    }
                });
                readThread.start();

            } catch (Exception e) {
                postMain(() -> {
                    if (callback != null) callback.onError("Connection failed: " + e.getMessage());
                });
                disconnect();
            }
        }).start();
    }

    public void sendInput(String input) {
        if (shellOutputStream == null || !isRunning) return;
        new Thread(() -> {
            try {
                shellOutputStream.write(input.getBytes(StandardCharsets.UTF_8));
                shellOutputStream.flush();
            } catch (Exception e) {
                postMain(() -> {
                    if (callback != null) callback.onError("Send failed: " + e.getMessage());
                });
            }
        }).start();
    }

    public void sendCtrlC() {
        if (shellOutputStream == null || !isRunning) return;
        new Thread(() -> {
            try {
                shellOutputStream.write(3); // ETX (Ctrl+C)
                shellOutputStream.flush();
            } catch (Exception ignored) {}
        }).start();
    }

    public void sendTab() {
        if (shellOutputStream == null || !isRunning) return;
        new Thread(() -> {
            try {
                shellOutputStream.write('\t');
                shellOutputStream.flush();
            } catch (Exception ignored) {}
        }).start();
    }

    public void sendEscape() {
        if (shellOutputStream == null || !isRunning) return;
        new Thread(() -> {
            try {
                shellOutputStream.write(27); // ESC
                shellOutputStream.flush();
            } catch (Exception ignored) {}
        }).start();
    }

    public void disconnect() {
        isRunning = false;
        try {
            if (shellChannel != null) {
                shellChannel.disconnect();
                shellChannel = null;
            }
            if (session != null) {
                session.disconnect();
                session = null;
            }
        } catch (Exception ignored) {}
        postMain(() -> {
            if (callback != null) callback.onDisconnected();
        });
    }

    public boolean isConnected() {
        return isRunning && session != null && session.isConnected();
    }

    private void postMain(Runnable r) {
        mainHandler.post(r);
    }

    public static void executeCommand(NothingSshProfile profile, String command, CommandCallback callback) {
        new Thread(() -> {
            Session s = null;
            ChannelExec channel = null;
            try {
                JSch jsch = new JSch();
                if (profile.authType == NothingSshProfile.AUTH_KEY && !TextUtils.isEmpty(profile.keyFileName)) {
                    File keyFile = new File(NothingSshConfig.getKeysDirectory(), profile.keyFileName);
                    if (keyFile.exists()) {
                        if (!TextUtils.isEmpty(profile.keyPassphrase)) {
                            jsch.addIdentity(keyFile.getAbsolutePath(), profile.keyPassphrase);
                        } else {
                            jsch.addIdentity(keyFile.getAbsolutePath());
                        }
                    }
                }

                s = jsch.getSession(profile.username, profile.host, profile.port);
                if (profile.authType == NothingSshProfile.AUTH_PASSWORD && !TextUtils.isEmpty(profile.password)) {
                    s.setPassword(profile.password);
                }
                s.setConfig("StrictHostKeyChecking", "no");
                s.setTimeout(12000);
                s.connect();

                channel = (ChannelExec) s.openChannel("exec");
                channel.setCommand(command);
                InputStream in = channel.getInputStream();
                InputStream err = channel.getErrStream();
                channel.connect(8000);

                ByteArrayOutputStream outStream = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                while (true) {
                    while (in.available() > 0) {
                        int i = in.read(buf, 0, 1024);
                        if (i < 0) break;
                        outStream.write(buf, 0, i);
                    }
                    while (err.available() > 0) {
                        int i = err.read(buf, 0, 1024);
                        if (i < 0) break;
                        outStream.write(buf, 0, i);
                    }
                    if (channel.isClosed()) {
                        break;
                    }
                    Thread.sleep(50);
                }

                String output = outStream.toString(StandardCharsets.UTF_8.name());
                profile.lastConnected = System.currentTimeMillis();
                profile.lastOutput = output;
                NothingSshConfig.addOrUpdateProfile(profile);

                new Handler(Looper.getMainLooper()).post(() -> {
                    if (callback != null) callback.onSuccess(output);
                });

            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).post(() -> {
                    if (callback != null) callback.onError(e.getMessage());
                });
            } finally {
                if (channel != null) channel.disconnect();
                if (s != null) s.disconnect();
            }
        }).start();
    }

    public interface CommandCallback {
        void onSuccess(String output);
        void onError(String error);
    }
}
