package com.minidroid.desk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaCodecInfo.VideoCapabilities;

/**
 * Tells miniDroid.ps1 which desktop sizes the phone can send to the PC as video. It asks the phone's default
 * H.264 encoder, the one scrcpy uses. The answer looks like "align=16 ok=2720x1536,2560x1440".
 */
public class VideoSizes extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        MediaCodec codec = null;
        try {
            codec = MediaCodec.createEncoderByType("video/avc");
            VideoCapabilities can = codec.getCodecInfo().getCapabilitiesForType("video/avc").getVideoCapabilities();
            StringBuilder ok = new StringBuilder();
            String sizes = i.getStringExtra("sizes");
            for (String size : sizes == null ? new String[0] : sizes.split(",")) {
                String[] wh = size.split("x");
                if (!can.areSizeAndRateSupported(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]), 30)) continue;
                ok.append(ok.length() == 0 ? "" : ",").append(size);
            }
            setResultData("align=" + Math.max(can.getWidthAlignment(), can.getHeightAlignment()) + " ok=" + ok);
        } catch (Exception e) {
            setResultData("");   // the PC then uses a size any phone can send
        } finally {
            if (codec != null) codec.release();
        }
    }
}
