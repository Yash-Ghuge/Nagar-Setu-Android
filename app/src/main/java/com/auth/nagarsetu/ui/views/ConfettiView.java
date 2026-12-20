package com.auth.nagarsetu.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Lightweight confetti celebration overlay with realistic paper flutter and air drag,
 * rendered cleanly in front of the submission confirmation card.
 */
public class ConfettiView extends View {

    private static final int PARTICLE_COUNT = 64;
    private static final long DURATION_MS = 3200L;
    private static final int[] CONFETTI_COLORS = {
            0xFF2563EB, // Civic Blue
            0xFF10B981, // Emerald
            0xFFF59E0B, // Warm Gold
            0xFFEC4899, // Rose
            0xFF38BDF8, // Sky Blue
            0xFFA855F7  // Violet
    };

    private final List<Particle> particles = new ArrayList<>(PARTICLE_COUNT);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Random random = new Random();

    @Nullable
    private ValueAnimator animator;
    private long lastFrameTimeNs = 0L;
    private float elapsedFraction = 0f;
    private boolean pendingStart = false;

    public ConfettiView(Context context) {
        super(context);
    }

    public ConfettiView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public ConfettiView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void startConfetti() {
        stopConfetti();
        if (getWidth() <= 0 || getHeight() <= 0) {
            pendingStart = true;
            return;
        }
        launchBurst();
    }

    public void stopConfetti() {
        pendingStart = false;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        particles.clear();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (pendingStart && w > 0 && h > 0) {
            pendingStart = false;
            launchBurst();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        stopConfetti();
        super.onDetachedFromWindow();
    }

    private void launchBurst() {
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        particles.clear();
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            Particle p = new Particle();
            int emitter = i % 3;
            if (emitter == 0) {
                // Top-center fountain burst
                p.x = width * (0.42f + random.nextFloat() * 0.16f);
                p.y = height * (0.20f + random.nextFloat() * 0.06f);
                p.vx = (random.nextFloat() - 0.5f) * 320f * density;
                p.vy = -(240f + random.nextFloat() * 260f) * density;
            } else if (emitter == 1) {
                // Left cannon inward
                p.x = width * (0.08f + random.nextFloat() * 0.10f);
                p.y = height * (0.24f + random.nextFloat() * 0.08f);
                p.vx = (90f + random.nextFloat() * 210f) * density;
                p.vy = -(220f + random.nextFloat() * 240f) * density;
            } else {
                // Right cannon inward
                p.x = width * (0.82f + random.nextFloat() * 0.10f);
                p.y = height * (0.24f + random.nextFloat() * 0.08f);
                p.vx = -(90f + random.nextFloat() * 210f) * density;
                p.vy = -(220f + random.nextFloat() * 240f) * density;
            }

            p.gravity = (360f + random.nextFloat() * 140f) * density;
            p.maxFallSpeed = (160f + random.nextFloat() * 90f) * density;
            p.width = (6.5f + random.nextFloat() * 3.5f) * density;
            p.height = (3.2f + random.nextFloat() * 2.2f) * density;
            p.isCircle = (i % 7 == 0);
            p.rotation = random.nextFloat() * 360f;
            p.rotationSpeed = (random.nextFloat() - 0.5f) * 320f;
            p.flipPhase = random.nextFloat() * (float) (Math.PI * 2);
            p.flipSpeed = 6f + random.nextFloat() * 6f;
            p.swayPhase = random.nextFloat() * (float) (Math.PI * 2);
            p.swayAmp = (18f + random.nextFloat() * 24f) * density;
            p.color = CONFETTI_COLORS[i % CONFETTI_COLORS.length];
            particles.add(p);
        }

        lastFrameTimeNs = System.nanoTime();
        elapsedFraction = 0f;

        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(DURATION_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(anim -> {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameTimeNs) / 1_000_000_000f));
            lastFrameTimeNs = now;
            elapsedFraction = anim.getAnimatedFraction();
            stepParticles(dt);
            invalidate();
        });
        animator.start();
    }

    private void stepParticles(float dt) {
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            p.vy = Math.min(p.maxFallSpeed, p.vy + p.gravity * dt);
            float drag = Math.max(0.86f, 1f - 1.6f * dt);
            p.vx *= drag;
            float flutter = (float) Math.sin(p.swayPhase + elapsedFraction * 14f) * p.swayAmp * dt;
            p.x += p.vx * dt + flutter;
            p.y += p.vy * dt;
            p.rotation += p.rotationSpeed * dt;
            p.flipPhase += p.flipSpeed * dt;
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (particles.isEmpty()) {
            return;
        }

        int globalAlpha = 255;
        if (elapsedFraction > 0.70f) {
            float fade = Math.max(0f, 1f - (elapsedFraction - 0.70f) / 0.30f);
            globalAlpha = Math.round(255 * fade);
        }
        if (globalAlpha <= 0) {
            return;
        }

        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            paint.setColor(p.color);
            paint.setAlpha(globalAlpha);

            canvas.save();
            canvas.translate(p.x, p.y);
            canvas.rotate(p.rotation);
            float scaleY = 0.25f + 0.75f * Math.abs((float) Math.cos(p.flipPhase));
            canvas.scale(1f, scaleY);

            if (p.isCircle) {
                canvas.drawCircle(0f, 0f, p.height * 0.75f, paint);
            } else {
                rect.set(-p.width * 0.5f, -p.height * 0.5f, p.width * 0.5f, p.height * 0.5f);
                canvas.drawRoundRect(rect, p.height * 0.25f, p.height * 0.25f, paint);
            }
            canvas.restore();
        }
    }

    private static final class Particle {
        float x;
        float y;
        float vx;
        float vy;
        float gravity;
        float maxFallSpeed;
        float width;
        float height;
        float rotation;
        float rotationSpeed;
        float flipPhase;
        float flipSpeed;
        float swayPhase;
        float swayAmp;
        int color;
        boolean isCircle;
    }
}
