package ru.sawim.modules.syria;

import android.media.MediaRecorder;

import java.io.File;
import java.io.IOException;

/**
 * Needs the RECORD_AUDIO permission. Same 3gpp/AMR format as SyriaTalk.
 */
public final class VoiceRecorder {
    private MediaRecorder rec;
    private File out;

    public void start(File dir) throws IOException {
        dir.mkdirs();
        out = new File(dir, System.currentTimeMillis() + ".3gpp");
        rec = new MediaRecorder();
        rec.setAudioSource(MediaRecorder.AudioSource.MIC);
        rec.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP);
        rec.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
        rec.setOutputFile(out.getAbsolutePath());
        rec.prepare();
        rec.start();
    }

    /**
     * Returns null if the clip was too short to save.
     */
    public File stop() {
        if (rec == null) return null;
        try {
            rec.stop();
            return out;
        } catch (RuntimeException e) {
            out.delete();
            return null;
        } finally {
            rec.release();
            rec = null;
        }
    }

    public void cancel() {
        File f = out;
        File r = stop();
        if (r != null) r.delete();
        else if (f != null) f.delete();
    }
}
