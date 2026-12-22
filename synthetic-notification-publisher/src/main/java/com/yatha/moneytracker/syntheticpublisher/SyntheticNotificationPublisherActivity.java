package com.yatha.moneytracker.syntheticpublisher;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Test utility that publishes only conspicuously fictional local notifications. */
public final class SyntheticNotificationPublisherActivity extends Activity {
    private static final String CHANNEL_ID = "fictional_validation_samples";
    private static final int REQUEST_NOTIFICATIONS = 10;
    private static final int PADDING_DP = 20;
    private NotificationManager notificationManager;
    private TextView permissionStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        notificationManager = getSystemService(NotificationManager.class);
        createChannel();
        setContentView(createContent());
        refreshPermissionStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) refreshPermissionStatus();
    }

    private ScrollView createContent() {
        ScrollView scrollView = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(PADDING_DP * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);

        TextView title = new TextView(this);
        title.setText(R.string.publisher_title);
        title.setTextAppearance(android.R.style.TextAppearance_Material_Headline);
        content.addView(title, matchWidth());

        TextView explanation = new TextView(this);
        explanation.setText(R.string.publisher_explanation);
        explanation.setTextAppearance(android.R.style.TextAppearance_Material_Body1);
        content.addView(explanation, matchWidth());

        permissionStatus = new TextView(this);
        permissionStatus.setTextAppearance(android.R.style.TextAppearance_Material_Subhead);
        content.addView(permissionStatus, matchWidth());

        if (Build.VERSION.SDK_INT >= 33) {
            content.addView(button(R.string.request_notification_permission, view ->
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS)
            ), matchWidth());
        }
        content.addView(button(R.string.publish_payment, view -> publish(
            100,
            getString(R.string.synthetic_payment_title),
            getString(R.string.synthetic_payment_body)
        )), matchWidth());
        content.addView(button(R.string.publish_identifiers, view -> publish(
            101,
            getString(R.string.synthetic_identifier_title),
            getString(R.string.synthetic_identifier_body)
        )), matchWidth());
        content.addView(button(R.string.publish_otp, view -> publish(
            102,
            getString(R.string.synthetic_otp_title),
            getString(R.string.synthetic_otp_body)
        )), matchWidth());
        content.addView(button(R.string.publish_batch, view -> publishBatch()), matchWidth());
        content.addView(button(R.string.publish_pending, view -> publish(
            200,
            getString(R.string.synthetic_update_title),
            getString(R.string.synthetic_pending_body)
        )), matchWidth());
        content.addView(button(R.string.publish_success_update, view -> publish(
            200,
            getString(R.string.synthetic_update_title),
            getString(R.string.synthetic_success_body)
        )), matchWidth());
        content.addView(button(R.string.clear_notifications, view -> notificationManager.cancelAll()), matchWidth());

        scrollView.addView(content);
        return scrollView;
    }

    private Button button(int label, android.view.View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
        button.setOnClickListener(listener);
        return button;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            );
            channel.setDescription(getString(R.string.channel_description));
            notificationManager.createNotificationChannel(channel);
        }
    }

    private void publishBatch() {
        for (int index = 1; index <= 21; index++) {
            publish(
                1_000 + index,
                getString(R.string.synthetic_batch_title, index),
                getString(R.string.synthetic_batch_body, index, index)
            );
        }
    }

    private void publish(int id, String title, String body) {
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build();
        notificationManager.notify(id, notification);
    }

    private void refreshPermissionStatus() {
        if (permissionStatus == null) return;
        boolean granted = Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        permissionStatus.setText(granted
            ? R.string.notification_permission_granted
            : R.string.notification_permission_not_granted);
    }

    private LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }
}
