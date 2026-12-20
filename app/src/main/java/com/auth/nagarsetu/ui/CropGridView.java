package com.auth.nagarsetu.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Interactive image view with pan/pinch-zoom and a 3x3 rule-of-thirds crop grid.
 */
public class CropGridView extends View {

    private static final float MAX_ZOOM_MULTIPLIER = 5.0f;

    private final Matrix imageMatrix = new Matrix();
    private final float[] matrixValues = new float[9];
    private final RectF cropRect = new RectF();
    private final Path overlayPath = new Path();

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private Bitmap sourceBitmap;
    private float minScale = 1f;
    private float maxScale = 5f;

    private ScaleGestureDetector scaleDetector;
    private float lastTouchX;
    private float lastTouchY;
    private boolean isDragging = false;
    private boolean matrixInitialized = false;

    public CropGridView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public CropGridView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CropGridView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(@NonNull Context context) {
        overlayPaint.setColor(0xA6000000);
        overlayPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(Color.WHITE);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dpToPx(1.5f));

        gridPaint.setColor(0x99FFFFFF);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dpToPx(1f));

        cornerPaint.setColor(0xFF9B6BFF);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(dpToPx(3.5f));
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (sourceBitmap == null) {
                    return false;
                }
                float currentScale = getCurrentScale();
                float scaleFactor = detector.getScaleFactor();
                float targetScale = currentScale * scaleFactor;
                if (targetScale < minScale) {
                    scaleFactor = minScale / currentScale;
                } else if (targetScale > maxScale) {
                    scaleFactor = maxScale / currentScale;
                }
                imageMatrix.postScale(scaleFactor, scaleFactor, detector.getFocusX(), detector.getFocusY());
                constrainImageToCropRect();
                invalidate();
                return true;
            }
        });
    }

    public void setImageBitmap(@NonNull Bitmap bitmap) {
        this.sourceBitmap = bitmap;
        this.matrixInitialized = false;
        requestLayout();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float margin = dpToPx(28f);
        float size = Math.max(1f, Math.min(w, h) - margin * 2f);
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        cropRect.set(left, top, left + size, top + size);
        matrixInitialized = false;
        initializeImageMatrix();
    }

    private void initializeImageMatrix() {
        if (sourceBitmap == null || cropRect.isEmpty() || matrixInitialized) {
            return;
        }
        float bw = sourceBitmap.getWidth();
        float bh = sourceBitmap.getHeight();
        if (bw <= 0f || bh <= 0f) {
            return;
        }

        minScale = Math.max(cropRect.width() / bw, cropRect.height() / bh);
        maxScale = minScale * MAX_ZOOM_MULTIPLIER;

        imageMatrix.reset();
        imageMatrix.postScale(minScale, minScale);
        float dx = cropRect.centerX() - (bw * minScale) / 2f;
        float dy = cropRect.centerY() - (bh * minScale) / 2f;
        imageMatrix.postTranslate(dx, dy);
        matrixInitialized = true;
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (sourceBitmap != null) {
            if (!matrixInitialized) {
                initializeImageMatrix();
            }
            canvas.drawBitmap(sourceBitmap, imageMatrix, bitmapPaint);
        }

        if (cropRect.isEmpty()) {
            return;
        }

        // Dim outside the crop square
        overlayPath.reset();
        overlayPath.addRect(0f, 0f, getWidth(), getHeight(), Path.Direction.CW);
        overlayPath.addRect(cropRect, Path.Direction.CCW);
        canvas.drawPath(overlayPath, overlayPaint);

        // 3x3 rule-of-thirds grid lines
        float thirdW = cropRect.width() / 3f;
        float thirdH = cropRect.height() / 3f;
        for (int i = 1; i <= 2; i++) {
            float x = cropRect.left + thirdW * i;
            canvas.drawLine(x, cropRect.top, x, cropRect.bottom, gridPaint);
            float y = cropRect.top + thirdH * i;
            canvas.drawLine(cropRect.left, y, cropRect.right, y, gridPaint);
        }

        // Outer crop border
        canvas.drawRect(cropRect, borderPaint);

        // Corner brackets
        float cornerLen = dpToPx(20f);
        // Top-left
        canvas.drawLine(cropRect.left, cropRect.top, cropRect.left + cornerLen, cropRect.top, cornerPaint);
        canvas.drawLine(cropRect.left, cropRect.top, cropRect.left, cropRect.top + cornerLen, cornerPaint);
        // Top-right
        canvas.drawLine(cropRect.right, cropRect.top, cropRect.right - cornerLen, cropRect.top, cornerPaint);
        canvas.drawLine(cropRect.right, cropRect.top, cropRect.right, cropRect.top + cornerLen, cornerPaint);
        // Bottom-left
        canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left + cornerLen, cropRect.bottom, cornerPaint);
        canvas.drawLine(cropRect.left, cropRect.bottom, cropRect.left, cropRect.bottom - cornerLen, cornerPaint);
        // Bottom-right
        canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right - cornerLen, cropRect.bottom, cornerPaint);
        canvas.drawLine(cropRect.right, cropRect.bottom, cropRect.right, cropRect.bottom - cornerLen, cornerPaint);
    }

    @Override
    public boolean onTouchEvent(@NonNull MotionEvent event) {
        if (sourceBitmap == null) {
            return false;
        }
        scaleDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                isDragging = true;
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isDragging && !scaleDetector.isInProgress() && event.getPointerCount() == 1) {
                    float dx = event.getX() - lastTouchX;
                    float dy = event.getY() - lastTouchY;
                    imageMatrix.postTranslate(dx, dy);
                    constrainImageToCropRect();
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerCount() > 1) {
                    int remainingIndex = event.getActionIndex() == 0 ? 1 : 0;
                    lastTouchX = event.getX(remainingIndex);
                    lastTouchY = event.getY(remainingIndex);
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                isDragging = false;
                return true;

            default:
                return super.onTouchEvent(event);
        }
    }

    private void constrainImageToCropRect() {
        if (sourceBitmap == null || cropRect.isEmpty()) {
            return;
        }
        RectF mapped = new RectF(0f, 0f, sourceBitmap.getWidth(), sourceBitmap.getHeight());
        imageMatrix.mapRect(mapped);

        float dx = 0f;
        float dy = 0f;
        if (mapped.left > cropRect.left) {
            dx = cropRect.left - mapped.left;
        } else if (mapped.right < cropRect.right) {
            dx = cropRect.right - mapped.right;
        }

        if (mapped.top > cropRect.top) {
            dy = cropRect.top - mapped.top;
        } else if (mapped.bottom < cropRect.bottom) {
            dy = cropRect.bottom - mapped.bottom;
        }

        imageMatrix.postTranslate(dx, dy);
    }

    private float getCurrentScale() {
        imageMatrix.getValues(matrixValues);
        return (float) Math.hypot(matrixValues[Matrix.MSCALE_X], matrixValues[Matrix.MSKEW_Y]);
    }

    /**
     * Renders the region inside the crop grid to a square bitmap of {@code outputSize} px.
     */
    @Nullable
    public Bitmap getCroppedBitmap(int outputSize) {
        if (sourceBitmap == null || cropRect.isEmpty()) {
            return null;
        }
        Bitmap output = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Matrix outputMatrix = new Matrix(imageMatrix);
        float scaleToOutput = outputSize / cropRect.width();
        outputMatrix.postTranslate(-cropRect.left, -cropRect.top);
        outputMatrix.postScale(scaleToOutput, scaleToOutput);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(sourceBitmap, outputMatrix, bitmapPaint);
        return output;
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }
}
