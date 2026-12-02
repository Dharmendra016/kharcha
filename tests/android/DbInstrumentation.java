package com.dharay.kharcha;
import static com.dharay.kharcha.Db.n;

import android.app.Instrumentation;
import android.app.Notification;
import android.content.ContentValues;
import android.os.Bundle;
import org.json.JSONObject;

/** Runs on Android against an isolated test database, never the user's ledger. */
public class DbInstrumentation extends Instrumentation {
    int checks = 0;
    void ok(boolean b, String message) {
        checks++;
        if (!b)
            throw new AssertionError(message);
    }
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }
    public void onStart() {
        Bundle results = new Bundle();
        String name = "kharcha-instrumentation.db";
        getTargetContext().deleteDatabase(name);
        try (Db db = new Db(getTargetContext(), name)) {
            Notification messageNotification =
                new Notification.Builder(getTargetContext(), "test")
                    .setContentTitle("Messages")
                    .setContentText("2 new messages")
                    .setStyle(new Notification.MessagingStyle("Me")
                            .addMessage("Old debit Rs 100", 1000, "BANK-ALERT")
                            .addMessage("Account credited Rs 500", 2000, "BANK-ALERT"))
                    .build();
            NotificationPayload payload = NotificationPayload.read(messageNotification, 3000);
            ok(payload.body.equals("Account credited Rs 500"),
                "Messaging-style latest text extracted instead of summary");
            ok(payload.time == 2000 && payload.eventSuffix.equals(":message:2000"),
                "Message timestamp gives stable event identity");
            ok(payload.title.equals("BANK-ALERT"), "Message sender used as title");
            Notification inbox = new Notification();
            inbox.extras = new Bundle();
            inbox.extras.putCharSequence(Notification.EXTRA_TEXT, "2 new messages");
            inbox.extras.putCharSequenceArray(Notification.EXTRA_TEXT_LINES,
                new CharSequence[] {"Old entry", "Account debited Rs 500"});
            ok(NotificationPayload.read(inbox, 3000).body.equals("Account debited Rs 500"),
                "Inbox lines take precedence over summary text");
            inbox.extras.putCharSequence(Notification.EXTRA_BIG_TEXT, "Full debit NPR 700");
            ok(NotificationPayload.read(inbox, 3000).body.equals("Full debit NPR 700"),
                "Expanded content used when present");
            inbox.extras = null;
            ok(NotificationPayload.read(inbox, 3000).body.isEmpty(),
                "Missing extras handled safely");
            ContentValues a = new ContentValues();
            a.put("name", "NIC");
            a.put("institution", "NIC Asia");
            a.put("suffix", "1234");
            long nic = db.insert("accounts", a);
            a = new ContentValues();
            a.put("name", "Global");
            a.put("institution", "Global IME");
            a.put("suffix", "5678");
            long global = db.insert("accounts", a);
            String debit = "Account XX1234 debited NPR 500.00 Ref: TRANS1234",
                   credit = "Account XX5678 credited NPR 500.00 Ref: TRANS1234";
            long now = System.currentTimeMillis();
            db.capture("bank.app", "one", debit, now, "NIC Asia");
            db.capture("sms.app", "two", debit, now + 1000, "NIC Asia");
            ok(db.rows("SELECT * FROM entries").size() == 1, "App/SMS reference deduplication");
            ok(db.rows("SELECT * FROM evidence").size() == 2, "Both evidence retained");
            db.capture("sms.app", "two", debit, now + 2000, "NIC Asia");
            ok(db.rows("SELECT * FROM evidence").size() == 2, "Reposted notification idempotency");
            db.capture("global.app", "three", credit, now + 3000, "Global IME");
            ok(db.rows("SELECT * FROM entries WHERE link>0").size() == 2,
                "Both transfer legs linked");
            ok(db.rows("SELECT * FROM entries WHERE id=link").size() == 1,
                "Only one visible transfer");
            ok(n(db.rows("SELECT COALESCE(SUM(amount),0) AS total FROM entries WHERE "
                       + "kind='expense' AND link=0 AND duplicate_of=0")
                       .get(0),
                   "total")
                    == 0,
                "Transfer excluded from spending");
            db.capture("bank.app", "four", "Account XX1234 paid NPR 500.00 Ref: BUY00001",
                now + 4000, "NIC Asia");
            db.capture("bank.app", "five", "Account XX1234 paid NPR 500.00 Ref: BUY00002",
                now + 5000, "NIC Asia");
            ok(db.rows("SELECT * FROM entries WHERE link=0").size() == 2,
                "Equal real purchases stay separate");
            db.capture("bank.app", "six", "Account XX9999 debited NPR 300 Ref: MISSING1",
                now + 6000, "NIC Asia");
            ok(n(db.rows("SELECT * FROM entries WHERE ref='MISSING1'").get(0), "account") == 0,
                "Unregistered account not guessed");
            int evidenceCount = db.rows("SELECT * FROM evidence").size();
            db.capture(
                "bank.app", "seven", "OTP 555555 for payment NPR 300", now + 7000, "NIC Asia");
            db.capture("bank.app", "eight", "Paid NPR 300 failed", now + 8000, "NIC Asia");
            ok(db.rows("SELECT * FROM evidence").size() == evidenceCount,
                "OTP and failed alert not retained");
            String backup = db.backup();
            int entries = db.rows("SELECT * FROM entries").size();
            db.restore(backup);
            ok(db.rows("SELECT * FROM entries").size() == entries, "Roundtrip preserves ledger");
            ok(db.rows("SELECT * FROM evidence").size() == evidenceCount,
                "Roundtrip preserves evidence");
            JSONObject malformed = new JSONObject(backup);
            malformed.getJSONArray("entries").getJSONObject(0).put("amount", -1);
            try {
                db.restore(malformed.toString());
                throw new AssertionError("Invalid backup accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
            }
            ok(db.backup().equals(backup), "Invalid restore rolls back all changes");
            ContentValues expense = db.rows("SELECT * FROM entries WHERE ref='BUY00001'").get(0),
                          income = new ContentValues();
            income.put("amount", 50000);
            income.put("kind", "income");
            income.put("account", global);
            income.put("time", now);
            long incomeId = db.insert("entries", income);
            db.link(n(expense, "id"), incomeId);
            ok(db.rows("SELECT * FROM entries WHERE link>0").size() == 4,
                "Manual transfer linking");
            try {
                db.link(n(expense, "id"), incomeId);
                throw new AssertionError("Already linked transfer accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
            }
            String unrecognized = "Account debited Rs 700 to eSewa";
            ok(db.capture("sms", "unknown", unrecognized, now, "Unknown source").equals("entry"),
                "Unknown SMS sender captured");
            ok(n(db.rows("SELECT * FROM entries WHERE amount=70000").get(0), "account") == 0,
                "Unknown SMS not assigned to recipient wallet");
            ok(db.capture("sms", "unknown", unrecognized, now, "Unknown source").equals("existing"),
                "Replay reports existing instead of pretending a new capture");
            ok(db.capture("sms", "format", "Payment completed for Rs 500", now, "Unknown source")
                    .equals("review"),
                "Unparsed plain-Rs format retained");
            ok(!db.rows("SELECT * FROM evidence WHERE entry_id=0 AND event_key='format'").isEmpty(),
                "Unparsed alert visible to review");
            results.putString("stream", "PASS: " + checks + " SQLite integration checks\n");
            finish(-1, results);
        } catch (Throwable t) {
            results.putString("stream", "FAIL: " + t.toString() + "\n");
            finish(0, results);
        } finally {
            getTargetContext().deleteDatabase(name);
        }
    }
}
