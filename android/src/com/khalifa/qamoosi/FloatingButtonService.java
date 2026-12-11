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
    private boolean dragged;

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
        button.setContentDescription("قاموسي العائم. اسحب لتحريكه، واضغط لفتح الكلمة المنسوخة.");

        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        final WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                dp(58), dp(58), type,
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
                    if (Math.abs(dx) > dp(5) || Math.abs(dy) > dp(5)) dragged = true;
                    if (dragged) {
                        params.x = Math.max(0, Math.min(startX + dx,
                                windows.getDefaultDisplay().getWidth() - button.getWidth()));
                        params.y = Math.max(0, Math.min(startY + dy,
                                windows.getDefaultDisplay().getHeight() - button.getHeight()));
                        windows.updateViewLayout(button, params);
                    }
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    if (dragged) {
                        getSharedPreferences("settings", MODE_PRIVATE).edit()
                                .putInt("floatingX", params.x).putInt("floatingY", params.y).apply();
                    } else {
                        openCopiedWord();
                    }
                    return true;
                }
                return true;
            }
        });
        windows.addView(button, params);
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
        if (windows != null && button != null) windows.removeView(button);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
