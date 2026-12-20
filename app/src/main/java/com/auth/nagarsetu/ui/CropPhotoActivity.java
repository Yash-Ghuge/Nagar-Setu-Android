package com.auth.nagarsetu.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.auth.nagarsetu.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Lets the user pan/zoom a selected image inside a 3x3 crop grid and saves a square PNG/JPEG.
 */
public class CropPhotoActivity extends AppCompatActivity {

    public static final String EXTRA_SOURCE_URI = "extra_source_uri";
    public static final String EXTRA_OUTPUT_PATH = "extra_output_path";

    private static final int MAX_DECODE_DIMENSION = 1600;
    private static final int CROP_OUTPUT_SIZE = 512;

    private CropGridView cropGridView;
    private String outputPath;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(
                this,
                SystemBarStyle.dark(0xFF0F0D18),
                SystemBarStyle.dark(0xFF0F0D18)
        );
        setContentView(R.layout.activity_crop_photo);

        View cropRoot = findViewById(R.id.crop_root);
        ViewCompat.setOnApplyWindowInsetsListener(cropRoot, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return windowInsets;
        });

        cropGridView = findViewById(R.id.cropGridView);
        View btnCancel = findViewById(R.id.btnCropCancel);
        View btnSave = findViewById(R.id.btnCropSave);

        Uri sourceUri = getIntent().getParcelableExtra(EXTRA_SOURCE_URI);
        outputPath = getIntent().getStringExtra(EXTRA_OUTPUT_PATH);

        if (sourceUri == null || outputPath == null) {
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        Bitmap bitmap = loadOrientedBitmap(sourceUri);
        if (bitmap == null) {
            Toast.makeText(this, "Could not load selected photo", Toast.LENGTH_SHORT).show();
            setResult(RESULT_CANCELED);
            finish();
            return;
        }
        cropGridView.setImageBitmap(bitmap);

        btnCancel.setOnClickListener(v -> {
            setResult(RESULT_CANCELED);
            finish();
        });

        btnSave.setOnClickListener(v -> saveCroppedPhoto());
    }

    private void saveCroppedPhoto() {
        Bitmap cropped = cropGridView.getCroppedBitmap(CROP_OUTPUT_SIZE);
        if (cropped == null) {
            Toast.makeText(this, "Unable to crop image", Toast.LENGTH_SHORT).show();
            return;
        }

        File outFile = new File(outputPath);
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        try (FileOutputStream out = new FileOutputStream(outFile)) {
            cropped.compress(Bitmap.CompressFormat.JPEG, 92, out);
            out.flush();
            Intent result = new Intent();
            result.putExtra(EXTRA_OUTPUT_PATH, outputPath);
            setResult(RESULT_OK, result);
            finish();
        } catch (IOException e) {
            Toast.makeText(this, "Failed to save cropped photo", Toast.LENGTH_SHORT).show();
        }
    }

    @Nullable
    private Bitmap loadOrientedBitmap(@NonNull Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                BitmapFactory.decodeStream(is, null, bounds);
            }

            int sampleSize = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sampleSize > MAX_DECODE_DIMENSION) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            Bitmap decoded;
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                if (is == null) {
                    return null;
                }
                decoded = BitmapFactory.decodeStream(is, null, decodeOpts);
            }
            if (decoded == null) {
                return null;
            }

            int rotation = readExifRotation(uri);
            if (rotation == 0) {
                return decoded;
            }

            Matrix rotateMatrix = new Matrix();
            rotateMatrix.postRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(
                    decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), rotateMatrix, true
            );
            if (rotated != decoded) {
                decoded.recycle();
            }
            return rotated;
        } catch (Exception e) {
            return null;
        }
    }

    private int readExifRotation(@NonNull Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) {
                return 0;
            }
            ExifInterface exif = new ExifInterface(is);
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            switch (orientation) {
                case ExifInterface.ORIENTATION_ROTATE_90:
                    return 90;
                case ExifInterface.ORIENTATION_ROTATE_180:
                    return 180;
                case ExifInterface.ORIENTATION_ROTATE_270:
                    return 270;
                default:
                    return 0;
            }
        } catch (Exception e) {
            return 0;
        }
    }
}
