package com.auth.nagarsetu.ai;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class OfflineDetectorsTest {

    private Context appContext;
    private Context testContext;
    private OfflineGarbageDetector garbageDetector;
    private OfflineTrafficSignConditionDetector signDetector;

    @Before
    public void setUp() {
        appContext = ApplicationProvider.getApplicationContext();
        testContext = InstrumentationRegistry.getInstrumentation().getContext();
        garbageDetector = new OfflineGarbageDetector(appContext);
        signDetector = new OfflineTrafficSignConditionDetector(appContext);
    }

    @After
    public void tearDown() {
        if (garbageDetector != null) {
            garbageDetector.close();
        }
        if (signDetector != null) {
            signDetector.close();
        }
    }

    @Test
    public void garbageDetectorWorksOnDevice() throws Exception {
        Uri posUri = copyAsset("test_garbage.jpg");
        OfflineGarbageDetector.DetectionResult pos = garbageDetector.detectSync(posUri);
        Log.i("NagarSetuOfflineTest", "Garbage Pos: detected=" + pos.isGarbageDetected()
                + " top=" + pos.getTopLabel()
                + " conf=" + pos.getTopConfidence()
                + " prepMs=" + pos.getPreprocessTimeMs()
                + " inferMs=" + pos.getInferenceTimeMs()
                + " totalMs=" + pos.getTotalTimeMs());
        assertTrue(pos.isGarbageDetected());

        Uri negUri = copyAsset("test_clean_road.jpg");
        OfflineGarbageDetector.DetectionResult neg = garbageDetector.detectSync(negUri);
        Log.i("NagarSetuOfflineTest", "Garbage Neg: detected=" + neg.isGarbageDetected()
                + " count=" + neg.getDetections().size()
                + " prepMs=" + neg.getPreprocessTimeMs()
                + " inferMs=" + neg.getInferenceTimeMs()
                + " totalMs=" + neg.getTotalTimeMs());
        assertFalse(neg.isGarbageDetected());
    }

    @Test
    public void trafficSignDetectorWorksOnDevice() throws Exception {
        Uri modUri = copyAsset("test_sign_moderate.jpg");
        OfflineTrafficSignConditionDetector.DetectionResult mod = signDetector.detectSync(modUri);
        Log.i("NagarSetuOfflineTest", "Traffic Sign Moderate: damaged=" + mod.isDamagedSignDetected()
                + " cond=" + mod.getTopCondition()
                + " conf=" + mod.getTopConfidence()
                + " prepMs=" + mod.getPreprocessTimeMs()
                + " inferMs=" + mod.getInferenceTimeMs()
                + " totalMs=" + mod.getTotalTimeMs());
        assertTrue(mod.isDamagedSignDetected());

        Uri goodUri = copyAsset("test_sign_good.jpg");
        OfflineTrafficSignConditionDetector.DetectionResult good = signDetector.detectSync(goodUri);
        Log.i("NagarSetuOfflineTest", "Traffic Sign Good: damaged=" + good.isDamagedSignDetected()
                + " goodOnly=" + good.isGoodSignOnly()
                + " cond=" + good.getTopCondition()
                + " conf=" + good.getTopConfidence()
                + " prepMs=" + good.getPreprocessTimeMs()
                + " inferMs=" + good.getInferenceTimeMs()
                + " totalMs=" + good.getTotalTimeMs());
        assertFalse(good.isDamagedSignDetected());
        assertTrue(good.isGoodSignOnly());

        Uri negUri = copyAsset("test_clean_road.jpg");
        OfflineTrafficSignConditionDetector.DetectionResult neg = signDetector.detectSync(negUri);
        Log.i("NagarSetuOfflineTest", "Traffic Sign Neg: count=" + neg.getDetections().size()
                + " prepMs=" + neg.getPreprocessTimeMs()
                + " inferMs=" + neg.getInferenceTimeMs()
                + " totalMs=" + neg.getTotalTimeMs());
        assertFalse(neg.isDamagedSignDetected());
    }

    private Uri copyAsset(String name) throws Exception {
        File out = new File(appContext.getCacheDir(), name);
        try (InputStream is = testContext.getAssets().open(name);
             FileOutputStream fos = new FileOutputStream(out)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) > 0) {
                fos.write(buf, 0, len);
            }
        }
        return Uri.fromFile(out);
    }
}
