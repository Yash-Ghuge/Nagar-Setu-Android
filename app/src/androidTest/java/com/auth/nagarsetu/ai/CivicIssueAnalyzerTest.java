package com.auth.nagarsetu.ai;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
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

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class CivicIssueAnalyzerTest {

    private Context appContext;
    private Context testContext;
    private CivicIssueAnalyzer analyzer;
    private ExecutorService executor;

    @Before
    public void setUp() {
        appContext = ApplicationProvider.getApplicationContext();
        testContext = InstrumentationRegistry.getInstrumentation().getContext();
        analyzer = new CivicIssueAnalyzer();
        executor = Executors.newCachedThreadPool();
    }

    @After
    public void tearDown() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Test
    public void verifiesPotholeImageWithGeminiOnDevice() throws Exception {
        Uri potholeUri = copyTestAssetToCache("test_pothole.jpg");
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<CivicIssueAnalyzer.AnalysisResult> resRef = new AtomicReference<>();
        AtomicReference<String> errRef = new AtomicReference<>();

        analyzer.analyzeImageAsync(appContext, potholeUri, executor, new CivicIssueAnalyzer.AnalysisCallback() {
            @Override
            public void onSuccess(@NonNull CivicIssueAnalyzer.AnalysisResult result) {
                resRef.set(result);
                latch.countDown();
            }

            @Override
            public void onError(@NonNull String errorMessage) {
                errRef.set(errorMessage);
                latch.countDown();
            }
        });

        assertTrue("Timed out waiting for Gemini callback", latch.await(20, TimeUnit.SECONDS));
        Log.i("NagarSetuGeminiTest", "Error=" + errRef.get());
        if (resRef.get() != null) {
            CivicIssueAnalyzer.AnalysisResult r = resRef.get();
            Log.i("NagarSetuGeminiTest", "Success: detected=" + r.isIssueDetected()
                    + " type=" + r.getIssueType()
                    + " category=" + r.getSuggestedCategory()
                    + " desc=" + r.getDescription()
                    + " dept=" + r.getRecommendedDepartment());
        }
        assertNull("Gemini verification failed: " + errRef.get(), errRef.get());
        assertNotNull(resRef.get());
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
