package ru.sawim.modules.syria;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.support.v4.app.Fragment;
import android.support.v7.app.AlertDialog;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import protocol.Contact;
import protocol.Protocol;
import ru.sawim.R;
import ru.sawim.roster.RosterHelper;

/**
 * UI glue for sending/receiving SyriaTalk images and voice notes.
 */
public final class SyriaMediaUi {
    public static final int MENU_IMAGE = 9101;
    public static final int MENU_VOICE = 9102;
    public static final int REQ_IMAGE = 9111;
    public static final int REQ_AUDIO_PERMISSION = 9112;

    private static final int MAX_SIDE = 1600;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SyriaMediaUi() {
    }

    // ---------------------------------------------------------------- image

    public static void pickImage(Fragment fragment) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        fragment.startActivityForResult(Intent.createChooser(intent, fragment.getString(R.string.syria_send_image)), REQ_IMAGE);
    }

    /**
     * @return true if the result belonged to us.
     */
    public static boolean onActivityResult(Fragment fragment, Contact contact, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_IMAGE) {
            return false;
        }
        Activity activity = fragment.getActivity();
        if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null
                && contact != null && activity != null) {
            sendImage(activity.getApplicationContext(), contact, data.getData());
        }
        return true;
    }

    private static void sendImage(final Context context, final Contact contact, final Uri uri) {
        final Protocol protocol = RosterHelper.getInstance().getProtocol();
        toast(context, context.getString(R.string.syria_uploading));
        new Thread(new Runnable() {
            @Override
            public void run() {
                File jpg = null;
                try {
                    jpg = prepareJpeg(context, uri);
                    upload(context, protocol, contact, jpg, SyriaMedia.IMAGE);
                } catch (Exception e) {
                    toast(context, context.getString(R.string.syria_upload_failed) + ": " + e.getMessage());
                } finally {
                    if (jpg != null) jpg.delete();
                }
            }
        }, "syria-image").start();
    }

    private static File prepareJpeg(Context context, Uri uri) throws IOException {
        File dir = new File(context.getCacheDir(), "syria");
        dir.mkdirs();
        File raw = new File(dir, "raw" + System.currentTimeMillis());
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("cannot open image");
        try {
            OutputStream out = new FileOutputStream(raw);
            try {
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) != -1; ) out.write(buf, 0, n);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(raw.getAbsolutePath(), bounds);
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(raw.getAbsolutePath(), opts);
            if (bmp == null) throw new IOException("not an image");
            int rotation = 0;
            try {
                int o = new ExifInterface(raw.getAbsolutePath())
                        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
                if (o == ExifInterface.ORIENTATION_ROTATE_90) rotation = 90;
                else if (o == ExifInterface.ORIENTATION_ROTATE_180) rotation = 180;
                else if (o == ExifInterface.ORIENTATION_ROTATE_270) rotation = 270;
            } catch (IOException ignored) {
            }
            if (rotation != 0) {
                Matrix m = new Matrix();
                m.postRotate(rotation);
                Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                bmp.recycle();
                bmp = rotated;
            }
            File jpg = new File(dir, "image" + System.currentTimeMillis() + ".jpg");
            OutputStream out = new FileOutputStream(jpg);
            try {
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out);
            } finally {
                out.close();
                bmp.recycle();
            }
            return jpg;
        } finally {
            raw.delete();
        }
    }

    // ---------------------------------------------------------------- voice

    public static void startVoice(Fragment fragment, Contact contact) {
        Activity activity = fragment.getActivity();
        if (activity == null) return;
        if (Build.VERSION.SDK_INT >= 23
                && activity.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fragment.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_AUDIO_PERMISSION);
            return;
        }
        showRecordDialog(activity, contact);
    }

    /**
     * @return true if the result belonged to us.
     */
    public static boolean onRequestPermissionsResult(Fragment fragment, Contact contact, int requestCode, int[] grantResults) {
        if (requestCode != REQ_AUDIO_PERMISSION) {
            return false;
        }
        Activity activity = fragment.getActivity();
        if (activity != null && contact != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            showRecordDialog(activity, contact);
        } else if (activity != null) {
            toast(activity, activity.getString(R.string.syria_mic_denied));
        }
        return true;
    }

    private static void showRecordDialog(final Activity activity, final Contact contact) {
        final Protocol protocol = RosterHelper.getInstance().getProtocol();
        final VoiceRecorder recorder = new VoiceRecorder();
        try {
            recorder.start(new File(activity.getCacheDir(), "syria"));
        } catch (Exception e) {
            toast(activity, activity.getString(R.string.syria_record_failed));
            return;
        }
        final Context appContext = activity.getApplicationContext();
        new AlertDialog.Builder(activity)
                .setTitle(R.string.syria_recording)
                .setMessage(R.string.syria_recording_hint)
                .setCancelable(false)
                .setPositiveButton(R.string.syria_send, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final File clip = recorder.stop();
                        if (clip == null) {
                            toast(appContext, appContext.getString(R.string.syria_too_short));
                            return;
                        }
                        toast(appContext, appContext.getString(R.string.syria_uploading));
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    upload(appContext, protocol, contact, clip, SyriaMedia.AUDIO);
                                } catch (Exception e) {
                                    toast(appContext, appContext.getString(R.string.syria_upload_failed) + ": " + e.getMessage());
                                } finally {
                                    clip.delete();
                                }
                            }
                        }, "syria-voice").start();
                    }
                })
                .setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        recorder.cancel();
                    }
                })
                .show();
    }

    // --------------------------------------------------------------- shared

    private static void upload(Context context, final Protocol protocol, final Contact contact, File file, final String type)
            throws IOException {
        final String reply = SyriaMedia.upload(file, type, null);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                protocol.sendMediaMessage(contact, SyriaMedia.downloadUrl(reply, type), SyriaMedia.xml(reply, type));
            }
        });
    }

    private static void toast(final Context context, final String text) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(context, text, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------------------------------------------------------------- play

    public static void playAudio(final Activity activity, String url) {
        final MediaPlayer player = new MediaPlayer();
        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.syria_voice_message)
                .setMessage(R.string.syria_loading)
                .setNegativeButton(R.string.syria_close, null)
                .create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                try {
                    player.release();
                } catch (Exception ignored) {
                }
            }
        });
        try {
            player.setDataSource(url);
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    dialog.setMessage(activity.getString(R.string.syria_playing));
                    mp.start();
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    dialog.dismiss();
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    toast(activity, activity.getString(R.string.syria_play_failed));
                    dialog.dismiss();
                    return true;
                }
            });
            dialog.show();
            player.prepareAsync();
        } catch (Exception e) {
            player.release();
            toast(activity, activity.getString(R.string.syria_play_failed));
        }
    }
}
