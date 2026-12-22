package com.khalifa.qamoosi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

public class FloatingButtonService extends Service {
    private static final String CHANNEL = "qamoosi-floating";
    private WindowManager windows;
    private TextView button;
    private TextView closeTarget;
    private WindowManager.LayoutParams closeTargetParams;
    private boolean dragged;
    private boolean overCloseTarget;

    static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                .putBoolean("floatingButton", enabled).apply();
        Intent service = new Intent(context, FloatingButtonService.class);
        if (enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } else {
            context.stopService(service);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        windows = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        button = new TextView(this);
        button.setText("ق");
        button.setTextSize(22);
        button.setTextColor(Color.WHITE);
        button.setGravity(Gravity.CENTER);
        button.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(19, 105, 121), Color.rgb(15, 76, 92)});
        background.setShape(GradientDrawable.OVAL);
        background.setStroke(dp(2), Color.argb(210, 255, 255, 255));
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(90, 255, 255, 255)), background, mask));
        button.setElevation(dp(8));
        button.setContentDescription("قاموسي العائم. اضغط لفتح الكلمة المنسوخة، اسحب لتحريكه أو إلى علامة × لإيقافه.");

        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                dp(58), dp(58), overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.x = dp(12);
        params.y = dp(120);
        params.x = getSharedPreferences("settings", MODE_PRIVATE).getInt("floatingX", params.x);
        params.y = getSharedPreferences("settings", MODE_PRIVATE).getInt("floatingY", params.y);
        params.x = Math.max(0, Math.min(params.x, windows.getDefaultDisplay().getWidth() - params.width));
        params.y = Math.max(0, Math.min(params.y, windows.getDefaultDisplay().getHeight() - params.height));

        button.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private int startX;
            private int startY;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = event.getRawX();
                    downY = event.getRawY();
                    startX = params.x;
                    startY = params.y;
                    dragged = false;
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    int dx = Math.round(event.getRawX() - downX);
                    int dy = Math.round(event.getRawY() - downY);
                    if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) {
                        dragged = true;
                        showCloseTarget();
                    }
                    if (dragged) {
                        params.x = Math.max(0, Math.min(startX + dx,
                                windows.getDefaultDisplay().getWidth() - button.getWidth()));
                        params.y = Math.max(0, Math.min(startY + dy,
                                windows.getDefaultDisplay().getHeight() - button.getHeight()));
                        windows.updateViewLayout(button, params);
                        setCloseTargetHovered(isOverCloseTarget(event.getRawX(), event.getRawY()));
                    }
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    if (dragged) {
                        boolean close = isOverCloseTarget(event.getRawX(), event.getRawY());
                        hideCloseTarget();
                        if (close) {
                            getSharedPreferences("settings", MODE_PRIVATE).edit()
                                    .putBoolean("floatingButton", false).apply();
                            stopSelf();
                        } else {
                            savePosition(params);
                        }
                    } else {
                        openCopiedWord();
                    }
                    dragged = false;
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_CANCEL) {
                    hideCloseTarget();
                    if (dragged) savePosition(params);
                    dragged = false;
                    return true;
                }
                return true;
            }
        });
        windows.addView(button, params);
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void showCloseTarget() {
        if (closeTarget != null) return;
        closeTarget = new TextView(this);
        closeTarget.setText("×");
        closeTarget.setTextSize(40);
        closeTarget.setTextColor(Color.WHITE);
        closeTarget.setGravity(Gravity.CENTER);
        closeTarget.setContentDescription("أفلت هنا لإغلاق الزر العائم");
        closeTarget.setBackground(circle(Color.rgb(184, 58, 58)));
        closeTarget.setElevation(dp(8));

        int size = dp(72);
        closeTargetParams = new WindowManager.LayoutParams(
                size, size, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        closeTargetParams.gravity = Gravity.TOP | Gravity.LEFT;
        closeTargetParams.x = Math.max(0,
                (windows.getDefaultDisplay().getWidth() - size) / 2);
        closeTargetParams.y = Math.max(0,
                windows.getDefaultDisplay().getHeight() - size - dp(36));
        windows.addView(closeTarget, closeTargetParams);
    }

    private boolean isOverCloseTarget(float x, float y) {
        return closeTargetParams != null
                && x >= closeTargetParams.x && x <= closeTargetParams.x + closeTargetParams.width
                && y >= closeTargetParams.y && y <= closeTargetParams.y + closeTargetParams.height;
    }

    private void setCloseTargetHovered(boolean hovered) {
        if (closeTarget == null || overCloseTarget == hovered) return;
        overCloseTarget = hovered;
        closeTarget.setBackground(circle(hovered
                ? Color.rgb(139, 34, 34) : Color.rgb(184, 58, 58)));
        closeTarget.setScaleX(hovered ? 1.12f : 1f);
        closeTarget.setScaleY(hovered ? 1.12f : 1f);
    }

    private void hideCloseTarget() {
        if (closeTarget != null) {
            windows.removeView(closeTarget);
            closeTarget = null;
            closeTargetParams = null;
            overCloseTarget = false;
        }
    }

    private GradientDrawable circle(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        shape.setStroke(dp(2), Color.argb(210, 255, 255, 255));
        return shape;
    }

    private void savePosition(WindowManager.LayoutParams params) {
        getSharedPreferences("settings", MODE_PRIVATE).edit()
                .putInt("floatingX", params.x).putInt("floatingY", params.y).apply();
    }

    private void openCopiedWord() {
        Intent i = new Intent(this, AddActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startAsForeground();
        return START_STICKY;
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "زر قاموسي العائم",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("زر للوصول السريع للكلمات المنسوخة");
            nm.createNotificationChannel(channel);
        }
        Intent i = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 77, i,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23
                        ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        builder.setContentTitle("قاموسي")
                .setContentText("الزر العائم مفعل")
                .setSmallIcon(android.R.drawable.ic_menu_add)
                .setContentIntent(pending)
                .setOngoing(true);
        startForeground(77, builder.build());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        if (windows != null && closeTarget != null) windows.removeView(closeTarget);
        if (windows != null && button != null) windows.removeView(button);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
