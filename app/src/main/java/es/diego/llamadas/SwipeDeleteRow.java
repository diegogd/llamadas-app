package es.diego.llamadas;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A swipe reveals an explicit delete action. Swiping alone can never delete a recording. */
final class SwipeDeleteRow extends FrameLayout {
    private final View foreground;
    private final float reveal;
    private final int slop;
    private float downX, downY, initial;
    private boolean dragging;
    SwipeDeleteRow(Context context, View content, Runnable open, Runnable delete) {
        super(context);
        foreground = content;
        float density = getResources().getDisplayMetrics().density;
        reveal = 82 * density; slop = ViewConfiguration.get(context).getScaledTouchSlop();
        GradientDrawable background = new GradientDrawable(); background.setColor(Color.rgb(137,47,44)); background.setCornerRadius(20*density);
        setBackground(background); setClipToOutline(true);
        LinearLayout trash = new LinearLayout(context); trash.setOrientation(LinearLayout.VERTICAL); trash.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(context); icon.setImageResource(R.drawable.ic_delete);
        trash.addView(icon, new LinearLayout.LayoutParams((int)(26*density), (int)(26*density)));
        TextView label = new TextView(context); label.setText("Borrar"); label.setTextSize(12); label.setTextColor(Color.WHITE);
        label.setGravity(Gravity.CENTER);
        trash.addView(label); trash.setContentDescription("Borrar grabación"); trash.setFocusable(true);
        trash.setOnClickListener(v -> delete.run());
        addView(trash, new FrameLayout.LayoutParams((int)reveal, -1, Gravity.END));
        addView(content, new FrameLayout.LayoutParams(-1, -2));
        content.setOnClickListener(v -> { if (content.getTranslationX() < -1) settle(false); else open.run(); });
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                foreground.animate().cancel();
                downX = event.getX(); downY = event.getY(); initial = foreground.getTranslationX(); dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - downX, dy = event.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.3f && (dx < 0 || initial < 0)) {
                    dragging = true; getParent().requestDisallowInterceptTouchEvent(true); return true;
                }
                break;
        }
        return super.onInterceptTouchEvent(event);
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            foreground.setTranslationX(Math.max(-reveal, Math.min(0, initial + event.getX() - downX)));
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            settle(foreground.getTranslationX() < -reveal / 2);
            dragging = false; getParent().requestDisallowInterceptTouchEvent(false);
        }
        return true;
    }
    private void settle(boolean opened) { foreground.animate().translationX(opened ? -reveal : 0).setDuration(150).start(); }
}
