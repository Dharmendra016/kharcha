package com.dharay.kharcha;

import android.app.Notification;
import android.os.Bundle;
import android.os.Parcelable;

/** Reads the current alert, not the entire historical conversation bundled by SMS apps. */
final class NotificationPayload {
    final String title, body, eventSuffix;
    final long time;
    NotificationPayload(String title, String body, String suffix, long time) {
        this.title = title;
        this.body = body;
        this.eventSuffix = suffix;
        this.time = time;
    }
    @SuppressWarnings("deprecation")
    static NotificationPayload read(Notification notification, long postedAt) {
        Bundle extras = notification.extras;
        if (extras == null)
            return new NotificationPayload("", "", "", postedAt);
        String title = String.valueOf(extras.getCharSequence(Notification.EXTRA_TITLE, ""));
        Parcelable[] bundles = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (bundles != null && bundles.length > 0) {
            Notification.MessagingStyle.Message latest = null;
            for (Notification.MessagingStyle.Message message :
                Notification.MessagingStyle.Message.getMessagesFromBundleArray(bundles)) {
                if (message.getText() != null
                    && (latest == null || message.getTimestamp() >= latest.getTimestamp()))
                    latest = message;
            }
            if (latest != null) {
                long time = latest.getTimestamp() > 0 ? latest.getTimestamp() : postedAt;
                String sender = latest.getSender() == null ? title : latest.getSender().toString();
                return new NotificationPayload(
                    sender, latest.getText().toString(), ":message:" + time, time);
            }
        }
        CharSequence body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (body == null || body.toString().trim().isEmpty()) {
            CharSequence[] lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null && lines.length > 0)
                body = lines[lines.length - 1];
        }
        if (body == null || body.toString().trim().isEmpty())
            body = extras.getCharSequence(Notification.EXTRA_TEXT);
        return new NotificationPayload(title, body == null ? "" : body.toString(), "", postedAt);
    }
}
