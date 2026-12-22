package com.minidroid.desk;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.MediaCodec;
import android.media.MediaCodecInfo.VideoCapabilities;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.List;

/**
 * Tells miniDroid.ps1 which desktop sizes the phone can send to the PC as video. It asks the phone's default
 * H.264 encoder, the one scrcpy uses. The answer looks like "align=16 ok=1360x768,2720x1536 ok60=1360x768":
 * the sizes it can send 30 times a second, and those it can send 60 times a second.
 */
public class VideoSizes extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        MediaCodec codec = null;
        try {
            codec = MediaCodec.createEncoderByType("video/avc");
            VideoCapabilities can = codec.getCodecInfo().getCapabilitiesForType("video/avc").getVideoCapabilities();
            String sizes = i.getStringExtra("sizes");
            setResultData("align=" + Math.max(can.getWidthAlignment(), can.getHeightAlignment())
                    + " ok=" + supported(can, sizes, 30) + " ok60=" + supported(can, sizes, 60));
        } catch (Exception e) {
            setResultData("");   // the PC then uses a size any phone can send
        } finally {
            if (codec != null) codec.release();
        }
    }

    private static String supported(VideoCapabilities can, String sizes, int fps) {
        List<String> ok = new ArrayList<>();
        for (String size : sizes.split(",")) {
            String[] wh = size.split("x");
            if (can.areSizeAndRateSupported(Integer.parseInt(wh[0]), Integer.parseInt(wh[1]), fps)) ok.add(size);
        }
        return TextUtils.join(",", ok);
    }
}
