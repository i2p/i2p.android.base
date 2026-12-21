package net.i2p.android.router.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Looper;

import androidx.core.app.NotificationCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import net.i2p.android.I2PActivity;
import net.i2p.android.router.R;
import net.i2p.sam.SAMSecureSessionInterface;

import java.util.ArrayDeque;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The SAM handshake runs on a worker. Only an in-app decision grants access. */
public final class AndroidSAMSecureSession implements SAMSecureSessionInterface {
    private static final String CHANNEL = "sam_requests";
    private static final int NOTIFICATION = 7656;
    private static final MutableLiveData<Request> current = new MutableLiveData<>();
    private static final ArrayDeque<Request> pending = new ArrayDeque<>();
    private final Context app;
    private boolean closed;

    public AndroidSAMSecureSession(Context context) {
        app = context.getApplicationContext();
    }

    public static LiveData<Request> requests() {
        return current;
    }

    public static final class Request {
        private final CountDownLatch answered = new CountDownLatch(1);
        private final AndroidSAMSecureSession owner;
        public final String name;
        private boolean approved;

        private Request(AndroidSAMSecureSession owner, String name) {
            this.owner = owner;
            this.name = name;
        }

        public void answer(boolean allow) {
            synchronized (pending) {
                if (pending.peek() == this && answered.getCount() != 0) {
                    approved = allow;
                    answered.countDown();
                }
            }
        }
    }

    @Override
    public boolean approveOrDenySecureSession(Properties i2cp, Properties props) {
        if (Looper.myLooper() == Looper.getMainLooper())
            return false;
        String name = props.getProperty("USER", i2cp.getProperty("inbound.nickname",
                i2cp.getProperty("outbound.nickname", props.getProperty("ID", ""))));
        // The client supplies this label. Never use it to match or reuse authorizations.
        name = name.substring(0, Math.min(80, name.length())).replaceAll("[\\p{Cc}\\p{Cf}]", " ");
        Request request = new Request(this, name);
        synchronized (pending) {
            if (closed || pending.size() >= 8)
                return false;
            pending.add(request);
            if (pending.peek() == request)
                publish();
        }
        try {
            return request.answered.await(60, TimeUnit.SECONDS) && request.approved;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            synchronized (pending) {
                boolean active = pending.peek() == request;
                pending.remove(request);
                if (active)
                    publish();
            }
        }
    }

    void shutdown() {
        synchronized (pending) {
            closed = true;
            for (Request request : pending) {
                if (request.owner == this)
                    request.answered.countDown();
            }
        }
    }

    private void publish() {
        current.postValue(pending.peek());
        NotificationManager manager = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (pending.isEmpty()) {
            manager.cancel(NOTIFICATION);
            return;
        }
        if (!androidx.core.app.NotificationManagerCompat.from(app).areNotificationsEnabled())
            return;
        String title = app.getString(R.string.sam_request);
        if (Build.VERSION.SDK_INT >= 26)
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, title,
                    NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(app, I2PActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        NotificationCompat.Builder notification = new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_router_active)
                .setContentTitle(title)
                .setContentText(app.getString(R.string.settings_confirm_sam))
                .setContentIntent(PendingIntent.getActivity(app, NOTIFICATION, open, flags))
                .setAutoCancel(true);
        try {
            manager.notify(NOTIFICATION, notification.build());
        } catch (SecurityException denied) {
            // Permission may change during delivery. The in-app prompt remains available.
        }
    }
}
