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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class OfflineRoadClassifierTest {

    private Context appContext;
    private Context testContext;
    private OfflineRoadClassifier classifier;
    private ExecutorService executor;

    @Before
    public void setUp() {
        appContext = ApplicationProvider.getApplicationContext();
        testContext = InstrumentationRegistry.getInstrumentation().getContext();
        classifier = new OfflineRoadClassifier(appContext);
        executor = Executors.newSingleThreadExecutor();
    }

    @After
    public void tearDown() {
        if (classifier != null) {
            classifier.close();
        }
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Test
    public void classifiesPotholeAndNormalImagesOnDevice() throws Exception {
        Uri potholeUri = copyTestAssetToCache("test_pothole.jpg");
        OfflineRoadClassifier.ClassificationResult potholeRes = runClassify(potholeUri);
        Log.i("NagarSetuTest", "Device Pothole Result: label=" + potholeRes.getLabel()
                + " confidence=" + potholeRes.getConfidence()
                + " inferMs=" + potholeRes.getInferenceTimeMs()
                + " totalMs=" + potholeRes.getTotalTimeMs());
        assertEquals("pothole", potholeRes.getLabel());
        assertTrue(potholeRes.isPothole());
        assertTrue(potholeRes.getConfidence() > 0.80f);

        Uri normalUri = copyTestAssetToCache("test_normal.jpg");
        OfflineRoadClassifier.ClassificationResult normalRes = runClassify(normalUri);
        Log.i("NagarSetuTest", "Device Normal Result: label=" + normalRes.getLabel()
                + " confidence=" + normalRes.getConfidence()
                + " inferMs=" + normalRes.getInferenceTimeMs()
                + " totalMs=" + normalRes.getTotalTimeMs());
        assertEquals("normal", normalRes.getLabel());
        assertFalse(normalRes.isPothole());
        assertTrue(normalRes.getConfidence() > 0.80f);
    }

    private OfflineRoadClassifier.ClassificationResult runClassify(Uri uri) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<OfflineRoadClassifier.ClassificationResult> resRef = new AtomicReference<>();
        AtomicReference<String> errRef = new AtomicReference<>();
        classifier.classifyImageAsync(uri, executor, new OfflineRoadClassifier.ClassificationCallback() {
            @Override
            public void onSuccess(OfflineRoadClassifier.ClassificationResult result) {
                resRef.set(result);
                latch.countDown();
            }

            @Override
            public void onError(String errorMessage) {
                errRef.set(errorMessage);
                latch.countDown();
            }
        });
        assertTrue("Timed out waiting for classification", latch.await(15, TimeUnit.SECONDS));
        assertNull("Unexpected error: " + errRef.get(), errRef.get());
        assertNotNull(resRef.get());
        return resRef.get();
    }

    private Uri copyTestAssetToCache(String assetName) throws Exception {
        File outFile = new File(appContext.getCacheDir(), assetName);
        try (InputStream is = testContext.getAssets().open(assetName);
             FileOutputStream fos = new FileOutputStream(outFile)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = is.read(buf)) > 0) {
                fos.write(buf, 0, len);
            }
        }
        return Uri.fromFile(outFile);
    }
}
