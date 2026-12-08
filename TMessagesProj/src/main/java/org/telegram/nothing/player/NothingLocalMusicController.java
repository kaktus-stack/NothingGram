package org.telegram.nothing.player;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.LruCache;

import androidx.core.content.ContextCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.tgnet.TLRPC;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Scans device-local audio files via MediaStore and wraps them into
 * MessageObjects compatible with MediaController, PlayerSheet & PlayerMiniView.
 */
public final class NothingLocalMusicController {

    public static final int REQUEST_CODE_AUDIO_PERMISSION = 49081;

    public static final class LocalTrack {
        public final long mediaStoreId;
        public final long albumId;
        public final String title;
        public final String artist;
        public final String album;
        public final String folder;
        public final String path;
        public final int durationSec;
        public final MessageObject messageObject;

        LocalTrack(long mediaStoreId, long albumId, String title, String artist, String album,
                   String folder, String path, int durationSec, MessageObject messageObject) {
            this.mediaStoreId = mediaStoreId;
            this.albumId = albumId;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.folder = folder;
            this.path = path;
            this.durationSec = durationSec;
            this.messageObject = messageObject;
        }
    }

    public interface ScanCallback {
        void onResult(ArrayList<LocalTrack> tracks, boolean hasPermission);
    }

    private static final LruCache<String, Bitmap> COVER_CACHE = new LruCache<>(72);
    private static volatile ArrayList<LocalTrack> cachedTracks = new ArrayList<>();

    private NothingLocalMusicController() {
    }

    public static String requiredAudioPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public static boolean hasAudioPermission() {
        return ContextCompat.checkSelfPermission(ApplicationLoader.applicationContext, requiredAudioPermission())
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestAudioPermission(Activity activity) {
        if (activity == null) {
            return;
        }
        activity.requestPermissions(new String[]{requiredAudioPermission()}, REQUEST_CODE_AUDIO_PERMISSION);
    }

    public static ArrayList<LocalTrack> getCachedTracks() {
        return cachedTracks;
    }

    public static Bitmap getCachedCover(String path) {
        return path == null ? null : COVER_CACHE.get(path);
    }

    public static void loadTracksAsync(int account, boolean forceRefresh, ScanCallback callback) {
        if (!hasAudioPermission()) {
            AndroidUtilities.runOnUIThread(() -> callback.onResult(new ArrayList<>(), false));
            return;
        }
        if (!forceRefresh && !cachedTracks.isEmpty()) {
            AndroidUtilities.runOnUIThread(() -> callback.onResult(new ArrayList<>(cachedTracks), true));
            return;
        }

        Utilities.globalQueue.postRunnable(() -> {
            ArrayList<LocalTrack> result = scanMediaStore(account);
            cachedTracks = result;
            AndroidUtilities.runOnUIThread(() -> callback.onResult(new ArrayList<>(result), true));
        });
    }

    private static ArrayList<LocalTrack> scanMediaStore(int account) {
        ArrayList<LocalTrack> tracks = new ArrayList<>();
        String[] projection = new String[]{
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID
        };

        long selfId = UserConfig.getInstance(account).getClientUserId();
        String selection = MediaStore.Audio.Media.DURATION + " >= 3000";
        ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();

        try (Cursor cursor = resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            if (cursor == null) {
                return tracks;
            }
            int msgId = -1900000000;
            while (cursor.moveToNext()) {
                long mediaId = cursor.getLong(0);
                String artist = cursor.getString(1);
                String title = cursor.getString(2);
                String path = cursor.getString(3);
                long durationMs = cursor.getLong(4);
                String album = cursor.getString(5);
                long albumId = cursor.getLong(6);

                if (TextUtils.isEmpty(path)) {
                    continue;
                }
                File file = new File(path);
                if (!file.exists() || !file.isFile() || file.length() <= 0) {
                    continue;
                }

                if (TextUtils.isEmpty(title)) {
                    String name = file.getName();
                    int dot = name.lastIndexOf('.');
                    title = dot > 0 ? name.substring(0, dot) : name;
                }
                if (TextUtils.isEmpty(artist) || "<unknown>".equalsIgnoreCase(artist.trim())) {
                    artist = "Unknown Artist";
                }
                if (TextUtils.isEmpty(album)) {
                    album = file.getParentFile() != null ? file.getParentFile().getName() : "Device";
                }
                String folder = file.getParentFile() != null ? file.getParentFile().getName() : "Audio";
                int durationSec = Math.max(1, (int) (durationMs / 1000L));

                TLRPC.TL_message message = new TLRPC.TL_message();
                message.out = true;
                message.id = msgId--;
                message.peer_id = new TLRPC.TL_peerUser();
                message.from_id = new TLRPC.TL_peerUser();
                message.peer_id.user_id = message.from_id.user_id = selfId;
                message.date = (int) (file.lastModified() / 1000L);
                message.message = "";
                message.attachPath = path;
                message.media = new TLRPC.TL_messageMediaDocument();
                message.media.flags |= 3;
                message.media.document = new TLRPC.TL_document();
                message.flags |= TLRPC.MESSAGE_FLAG_HAS_MEDIA | TLRPC.MESSAGE_FLAG_HAS_FROM_ID;

                String ext = FileLoader.getFileExtension(file);
                message.media.document.id = 0;
                message.media.document.access_hash = 0;
                message.media.document.file_reference = new byte[0];
                message.media.document.date = message.date;
                message.media.document.mime_type = "audio/" + (!TextUtils.isEmpty(ext) ? ext : "mp3");
                message.media.document.size = file.length();
                message.media.document.dc_id = 0;

                TLRPC.TL_documentAttributeAudio attrAudio = new TLRPC.TL_documentAttributeAudio();
                attrAudio.duration = durationSec;
                attrAudio.title = title;
                attrAudio.performer = artist;
                attrAudio.flags |= 3;
                message.media.document.attributes.add(attrAudio);

                TLRPC.TL_documentAttributeFilename attrFile = new TLRPC.TL_documentAttributeFilename();
                attrFile.file_name = file.getName();
                message.media.document.attributes.add(attrFile);

                MessageObject mo = new MessageObject(account, message, false, true);
                Bitmap cached = COVER_CACHE.get(path);
                if (cached != null && !cached.isRecycled()) {
                    mo.audioCover = cached;
                }
                tracks.add(new LocalTrack(mediaId, albumId, title, artist, album, folder, path, durationSec, mo));
            }
        } catch (Throwable t) {
            FileLog.e("NothingLocalMusicController scan failed", t);
        }
        return tracks;
    }

    public static void loadCoverAsync(LocalTrack track, Runnable onLoaded) {
        if (track == null || TextUtils.isEmpty(track.path)) {
            return;
        }
        Bitmap existing = COVER_CACHE.get(track.path);
        if (existing != null && !existing.isRecycled()) {
            track.messageObject.audioCover = existing;
            if (onLoaded != null) {
                onLoaded.run();
            }
            return;
        }
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bmp = decodeCover(track);
            if (bmp != null) {
                COVER_CACHE.put(track.path, bmp);
                track.messageObject.audioCover = bmp;
                if (onLoaded != null) {
                    AndroidUtilities.runOnUIThread(onLoaded);
                }
            }
        });
    }

    private static Bitmap decodeCover(LocalTrack track) {
        try {
            int maxDim = Math.max(256, dp(220));
            // 1. Fast MediaStore AlbumArt lookup
            if (track.albumId > 0) {
                Uri artUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), track.albumId);
                try (InputStream is = ApplicationLoader.applicationContext.getContentResolver().openInputStream(artUri)) {
                    if (is != null) {
                        Bitmap raw = BitmapFactory.decodeStream(is);
                        Bitmap scaled = scaleDownIfNeeded(raw, maxDim);
                        if (scaled != null) return scaled;
                    }
                } catch (Throwable ignored) {
                }
            }
            // 2. Fallback: embedded ID3 / AudioInfo artwork
            AudioInfo info = AudioInfo.getAudioInfo(new File(track.path));
            if (info != null && info.getCover() != null) {
                return scaleDownIfNeeded(info.getCover(), maxDim);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Bitmap scaleDownIfNeeded(Bitmap src, int maxDim) {
        if (src == null) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= maxDim && h <= maxDim) {
            return src;
        }
        float scale = Math.min((float) maxDim / w, (float) maxDim / h);
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), true);
    }

    public static void playTracks(List<LocalTrack> tracks, LocalTrack target, boolean shuffle) {
        if (tracks == null || tracks.isEmpty()) {
            return;
        }
        ArrayList<MessageObject> playlist = new ArrayList<>(tracks.size());
        for (int i = 0; i < tracks.size(); i++) {
            LocalTrack t = tracks.get(i);
            if (t == null || t.messageObject == null) continue;
            Bitmap cached = COVER_CACHE.get(t.path);
            if (cached != null && !cached.isRecycled()) {
                t.messageObject.audioCover = cached;
            }
            playlist.add(t.messageObject);
        }
        if (playlist.isEmpty()) {
            return;
        }
        MessageObject start = target != null ? target.messageObject : playlist.get(0);
        if (shuffle && playlist.size() > 1) {
            Collections.shuffle(playlist);
            start = playlist.get(0);
        }
        MediaController.getInstance().setPlaylist(playlist, start, 0, false, null);
    }
}
