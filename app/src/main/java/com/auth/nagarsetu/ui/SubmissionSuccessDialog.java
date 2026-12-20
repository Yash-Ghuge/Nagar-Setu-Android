package com.auth.nagarsetu.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.auth.nagarsetu.R;
import com.auth.nagarsetu.ui.views.ConfettiView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Displays a clean celebratory submission popup with foreground confetti, real blurred
 * backdrop, a non-repeating motivational citizen line, and a thank-you from Nagar Sathi.
 */
public final class SubmissionSuccessDialog {

    private static final String PREFS_NAME = "nagar_setu_motivation_prefs";
    private static final String KEY_QUEUE = "motivation_queue";
    private static final String KEY_LAST_INDEX = "motivation_last_index";

    private static final String[] MOTIVATIONAL_LINES = {
            "A cleaner, safer city begins with one citizen who refuses to walk past a problem.",
            "Every issue you report today makes tomorrow's commute safer for hundreds of neighbors.",
            "True civic pride isn't waiting for change — it's speaking up to build it.",
            "Small civic actions compound into extraordinary neighborhoods when citizens care.",
            "Your sharp eyes and willingness to act are what keep our city moving forward.",
            "Responsible citizens don't just live in a city — they help shape and protect it.",
            "One photo and one minute from you can prevent an accident for someone else.",
            "Cities thrive when citizens and authorities work hand in hand for common good.",
            "Reporting a problem early turns a minor hazard into a timely fix.",
            "Leadership in a community starts with noticing what needs care and taking action.",
            "Every street you help repair leaves your city kinder than you found it.",
            "Your voice as an active citizen turns overlooked corners into safer spaces.",
            "Good governance grows stronger every time an alert citizen lights the way.",
            "Better roads, cleaner streets, brighter lights — it all starts with citizens like you.",
            "You didn't ignore it; you reported it — and that mindset transforms cities.",
            "Progress happens when caring people bridge what is broken with what can be fixed.",
            "A responsible citizen sees a public issue and becomes the first step toward the solution.",
            "Your contribution today helps keep children, elders, and commuters safer on the road.",
            "Great cities are built brick by brick — and maintained report by report.",
            "Taking two minutes for your neighborhood shows real pride in where you live.",
            "Awareness is powerful, and turning awareness into action makes you a true changemaker.",
            "When one citizen speaks up responsibly, an entire ward benefits.",
            "Care for shared public spaces is the hallmark of an empowered community.",
            "Every resolved issue starts with someone like you deciding it matters.",
            "Thank you for choosing responsibility over indifference — your city notices.",
            "Strong communities aren't accidental; they are built by citizens who look out for others.",
            "Your report adds real momentum to making local streets cleaner and more reliable.",
            "A safer neighborhood is a shared gift — thank you for adding your part today.",
            "Real civic strength is measured by citizens who act before someone gets hurt.",
            "Together, one thoughtful report at a time, we build a city everyone is proud of."
    };

    private SubmissionSuccessDialog() {
    }

    public static void show(@NonNull Context context,
                            @NonNull String complaintId,
                            @NonNull Runnable onTrackMyIssues) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_submission_success, null);

        View card = view.findViewById(R.id.cardSubmissionSuccess);
        View badgeCheck = view.findViewById(R.id.badgeSubmissionCheck);
        TextView tvBadge = view.findViewById(R.id.tvSuccessComplaintBadge);
        TextView tvMotivation = view.findViewById(R.id.tvMotivationalLine);
        TextView tvThanks = view.findViewById(R.id.tvNagarSathiThanks);
        View btnDone = view.findViewById(R.id.btnSubmissionDone);
        View btnTrack = view.findViewById(R.id.btnSubmissionMyIssues);
        ConfettiView confettiView = view.findViewById(R.id.confettiOverlay);

        tvBadge.setText("ID: " + complaintId + "  •  Pending");
        tvMotivation.setText("“" + nextUniqueMotivationalLine(context) + "”");
        tvThanks.setText(formatThanksText());

        Dialog dialog = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(view);
        dialog.setCancelable(true);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams lp = window.getAttributes();
                lp.setBlurBehindRadius(42);
                window.setAttributes(lp);
            }
        }

        View blurTarget = resolveBlurTarget(context);
        if (blurTarget != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurTarget.setRenderEffect(
                    RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP)
            );
        }

        btnDone.setOnClickListener(v -> dialog.dismiss());
        btnTrack.setOnClickListener(v -> {
            dialog.dismiss();
            onTrackMyIssues.run();
        });
        dialog.setOnDismissListener(d -> {
            confettiView.stopConfetti();
            if (blurTarget != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blurTarget.setRenderEffect(null);
            }
        });

        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.setAlpha(0f);
        badgeCheck.setScaleX(0.45f);
        badgeCheck.setScaleY(0.45f);

        dialog.show();

        card.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(250)
                .setInterpolator(new OvershootInterpolator(1.04f))
                .start();

        badgeCheck.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay(70)
                .setDuration(360)
                .setInterpolator(new OvershootInterpolator(1.5f))
                .start();

        confettiView.post(confettiView::startConfetti);
    }

    @NonNull
    private static SpannableString formatThanksText() {
        String text = "Thank you from Nagar Sathi for helping build a better city.";
        SpannableString span = new SpannableString(text);
        String brand = "Nagar Sathi";
        int start = text.indexOf(brand);
        if (start >= 0) {
            int end = start + brand.length();
            span.setSpan(new ForegroundColorSpan(0xFF2563EB), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return span;
    }

    @Nullable
    private static View resolveBlurTarget(@NonNull Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) {
                Window w = ((Activity) current).getWindow();
                return w != null ? w.getDecorView().findViewById(android.R.id.content) : null;
            }
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }

    /**
     * Returns a non-repeating motivational line per submission by iterating through
     * a persisted shuffled deck of all quotes before reshuffling.
     */
    @NonNull
    public static synchronized String nextUniqueMotivationalLine(@NonNull Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        int lastIndex = prefs.getInt(KEY_LAST_INDEX, -1);
        List<Integer> queue = parseQueue(prefs.getString(KEY_QUEUE, ""));

        if (queue.isEmpty()) {
            queue = new ArrayList<>(MOTIVATIONAL_LINES.length);
            for (int i = 0; i < MOTIVATIONAL_LINES.length; i++) {
                queue.add(i);
            }
            Collections.shuffle(queue);
            if (queue.size() > 1 && queue.get(0) == lastIndex) {
                Collections.swap(queue, 0, queue.size() - 1);
            }
        }

        int chosenIndex = queue.remove(0);
        prefs.edit()
                .putString(KEY_QUEUE, serializeQueue(queue))
                .putInt(KEY_LAST_INDEX, chosenIndex)
                .apply();

        return MOTIVATIONAL_LINES[chosenIndex];
    }

    @NonNull
    private static List<Integer> parseQueue(@NonNull String raw) {
        List<Integer> list = new ArrayList<>();
        if (raw.trim().isEmpty()) {
            return list;
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            try {
                int idx = Integer.parseInt(part.trim());
                if (idx >= 0 && idx < MOTIVATIONAL_LINES.length) {
                    list.add(idx);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    @NonNull
    private static String serializeQueue(@NonNull List<Integer> queue) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < queue.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(queue.get(i));
        }
        return sb.toString();
    }
}
