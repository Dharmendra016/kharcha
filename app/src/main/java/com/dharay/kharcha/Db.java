package com.dharay.kharcha;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;
import org.json.*;

public class Db extends SQLiteOpenHelper {
    public Db(Context c) {
        this(c, "kharcha.db");
    }
    Db(Context c, String name) {
        super(c, name, null, 1);
    }
    public void onCreate(SQLiteDatabase d) {
        d.execSQL(
            "CREATE TABLE accounts(id INTEGER PRIMARY KEY, name TEXT NOT NULL, institution TEXT "
            + "NOT NULL, suffix TEXT NOT NULL DEFAULT '', opening INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE entries(id INTEGER PRIMARY KEY, amount INTEGER NOT NULL, kind TEXT "
            + "NOT NULL, account INTEGER NOT NULL DEFAULT 0, category TEXT NOT NULL DEFAULT "
            + "'Uncategorized', merchant TEXT NOT NULL DEFAULT '', note TEXT NOT NULL "
            + "DEFAULT '', time INTEGER NOT NULL, ref TEXT NOT NULL DEFAULT '', verified "
            + "INTEGER NOT NULL DEFAULT 0, reason TEXT NOT NULL DEFAULT '', link INTEGER NOT "
            + "NULL DEFAULT 0, duplicate_of INTEGER NOT NULL DEFAULT 0)");
        d.execSQL("CREATE TABLE evidence(id INTEGER PRIMARY KEY, entry_id INTEGER NOT NULL DEFAULT "
            + "0, source TEXT NOT NULL, event_key TEXT NOT NULL, text TEXT NOT NULL, time "
            + "INTEGER NOT NULL, UNIQUE(source,event_key,text))");
        d.execSQL(
            "CREATE TABLE rules(merchant TEXT PRIMARY KEY COLLATE NOCASE, category TEXT NOT NULL)");
        d.execSQL("CREATE INDEX entry_time ON entries(time)");
        createCategories(d);
    }
    static void createCategories(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE IF NOT EXISTS categories(name TEXT PRIMARY KEY COLLATE NOCASE, "
            + "emoji TEXT NOT NULL DEFAULT '', color INTEGER NOT NULL DEFAULT 0)");
    }
    // User-written categories are an additive table: older ledgers gain it without a schema bump,
    // so an older APK can still open the same database.
    public void onOpen(SQLiteDatabase d) {
        super.onOpen(d);
        if (!d.isReadOnly())
            createCategories(d);
    }
    public void onUpgrade(SQLiteDatabase d, int old, int next) {
        throw new IllegalStateException("Unsupported database version");
    }
    public List<ContentValues> rows(String sql, String... args) {
        List<ContentValues> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, args)) {
            while (c.moveToNext()) {
                ContentValues v = new ContentValues();
                for (int i = 0; i < c.getColumnCount(); i++) {
                    if (c.getType(i) == Cursor.FIELD_TYPE_INTEGER)
                        v.put(c.getColumnName(i), c.getLong(i));
                    else
                        v.put(c.getColumnName(i), c.getString(i));
                }
                out.add(v);
            }
        }
        return out;
    }
    public long insert(String table, ContentValues v) {
        return getWritableDatabase().insertOrThrow(table, null, v);
    }
    public void update(long id, ContentValues v) {
        getWritableDatabase().update("entries", v, "id=?", new String[] {"" + id});
    }
    public static long n(ContentValues v, String k) {
        Long x = v.getAsLong(k);
        return x == null ? 0 : x;
    }
    public static String s(ContentValues v, String k) {
        String x = v.getAsString(k);
        return x == null ? "" : x;
    }
    public long accountFor(Engine.Parsed p) {
        List<ContentValues> a = rows("SELECT * FROM accounts WHERE institution=?", p.institution);
        if (!p.suffix.isEmpty()) {
            List<ContentValues> matching = new ArrayList<>();
            for (ContentValues x : a)
                if (p.suffix.equals(s(x, "suffix")))
                    matching.add(x);
            if (matching.size() == 1)
                return n(matching.get(0), "id");
            return 0;
        }
        // Wallets have one identity; bank alerts without account identifiers require review.
        if (a.size() == 1 && (p.institution.equals("eSewa") || p.institution.equals("Khalti")))
            return n(a.get(0), "id");
        return 0;
    }
    public synchronized String capture(
        String source, String key, String text, long time, String hint) {
        if (Engine.ignored(text))
            return "ignored";
        Engine.Parsed p = Engine.parse(text, hint);
        if (p == null && !Engine.captureEligible(text, hint))
            return "ignored";
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            if (!rows("SELECT id FROM evidence WHERE source=? AND event_key=? AND text=?", source,
                    key, text)
                    .isEmpty()) {
                d.setTransactionSuccessful();
                return "existing";
            }
            long id = 0;
            if (p != null) {
                long account = accountFor(p);
                if (!p.reference.isEmpty() && account > 0) {
                    for (ContentValues x :
                        rows("SELECT * FROM entries WHERE account=? AND amount=? AND kind=? AND "
                                + "duplicate_of=0 AND time BETWEEN ? AND ?",
                            "" + account, "" + p.amount, p.direction, "" + (time - 7 * 86400000L),
                            "" + (time + 7 * 86400000L))) {
                        if (Engine.strongDuplicate(p.amount, p.direction, account, p.reference,
                                n(x, "amount"), s(x, "kind"), n(x, "account"), s(x, "ref"))) {
                            id = n(x, "id");
                            break;
                        }
                    }
                }
                if (id == 0) {
                    ContentValues v = new ContentValues();
                    v.put("amount", p.amount);
                    v.put("kind", p.direction);
                    v.put("account", account);
                    v.put("category", p.category);
                    v.put("merchant", p.merchant);
                    v.put("time", time);
                    v.put("ref", p.reference);
                    v.put("reason", account == 0 ? "Choose your account; " + p.reason : p.reason);
                    List<ContentValues> rule = rows(
                        "SELECT category FROM rules WHERE merchant=? COLLATE NOCASE", p.merchant);
                    if (!rule.isEmpty())
                        v.put("category", s(rule.get(0), "category"));
                    id = insert("entries", v);
                    // Only shared references plus distinct owned accounts justify automatic
                    // transfer linking.
                    if (account > 0 && !p.reference.isEmpty() && !p.reason.startsWith("Both")) {
                        List<Long> candidates = new ArrayList<>();
                        for (ContentValues x : rows("SELECT * FROM entries WHERE id!=? AND link=0 "
                                     + "AND duplicate_of=0 AND verified=0",
                                 "" + id)) {
                            if (!s(x, "reason").contains("Both debit")
                                && p.reference.equalsIgnoreCase(s(x, "ref"))
                                && Engine.transferCandidate(p.amount, p.direction, account, time,
                                    n(x, "amount"), s(x, "kind"), n(x, "account"), n(x, "time")))
                                candidates.add(n(x, "id"));
                        }
                        if (candidates.size() == 1)
                            link(id, candidates.get(0));
                    }
                }
            }
            ContentValues e = new ContentValues();
            e.put("entry_id", id);
            e.put("source", source);
            e.put("event_key", key);
            e.put("text", text);
            e.put("time", time);
            insert("evidence", e);
            d.setTransactionSuccessful();
            return id == 0 ? "review" : "entry";
        } finally {
            d.endTransaction();
        }
    }
    public void link(long a, long b) {
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            ContentValues x = rows("SELECT * FROM entries WHERE id=?", "" + a).get(0),
                          y = rows("SELECT * FROM entries WHERE id=?", "" + b).get(0);
            if (n(x, "amount") != n(y, "amount") || n(x, "account") == 0 || n(y, "account") == 0
                || n(x, "account") == n(y, "account") || n(x, "link") != 0 || n(y, "link") != 0
                || n(x, "duplicate_of") != 0 || n(y, "duplicate_of") != 0
                || !((s(x, "kind").equals("expense") && s(y, "kind").equals("income"))
                    || (s(y, "kind").equals("expense") && s(x, "kind").equals("income"))))
                throw new IllegalArgumentException("Transfers need equal amounts, opposite "
                    + "directions and two different accounts.");
            ContentValues v = new ContentValues();
            v.put("link", Math.min(a, b));
            v.put("reason", "Matched own-account transfer");
            update(a, v);
            update(b, v);
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }
    public String backup() throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", "kharcha");
        root.put("version", 1);
        for (String table :
            new String[] {"accounts", "entries", "evidence", "rules", "categories"}) {
            JSONArray arr = new JSONArray();
            for (ContentValues v : rows("SELECT * FROM " + table)) {
                JSONObject o = new JSONObject();
                for (String k : v.keySet()) o.put(k, v.get(k));
                arr.put(o);
            }
            root.put(table, arr);
        }
        return root.toString(2);
    }
    public void restore(String input) throws Exception {
        JSONObject root = new JSONObject(input);
        if (!root.getString("format").equals("kharcha") || root.getInt("version") != 1)
            throw new IllegalArgumentException("Not a supported Kharcha backup");
        SQLiteDatabase d = getWritableDatabase();
        d.beginTransaction();
        try {
            boolean categories = root.has("categories");
            for (String table : new String[] {"evidence", "entries", "accounts", "rules"})
                d.delete(table, null, null);
            if (categories)
                d.delete("categories", null, null);
            for (String table :
                new String[] {"accounts", "entries", "evidence", "rules", "categories"}) {
                if (table.equals("categories") && !categories)
                    continue;
                JSONArray arr = root.getJSONArray(table);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    ContentValues v = new ContentValues();
                    Iterator<String> keys = o.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        Object val = o.get(k);
                        if (val instanceof Number)
                            v.put(k, ((Number) val).longValue());
                        else if (val instanceof String)
                            v.put(k, (String) val);
                        else
                            throw new IllegalArgumentException("Invalid backup field");
                    }
                    insert(table, v);
                }
            }
            for (ContentValues e : rows("SELECT * FROM entries")) {
                if (n(e, "amount") <= 0
                    || !Arrays.asList("expense", "income", "refund", "borrowed")
                        .contains(s(e, "kind")))
                    throw new IllegalArgumentException("Invalid transaction");
                if (n(e, "account") != 0
                    && rows("SELECT id FROM accounts WHERE id=?", "" + n(e, "account")).isEmpty())
                    throw new IllegalArgumentException("Missing account");
                if (n(e, "link") != 0) {
                    List<ContentValues> pair =
                        rows("SELECT * FROM entries WHERE link=?", "" + n(e, "link"));
                    if (pair.size() != 2 || n(pair.get(0), "amount") != n(pair.get(1), "amount")
                        || n(pair.get(0), "account") == n(pair.get(1), "account")
                        || !(s(pair.get(0), "kind") + s(pair.get(1), "kind"))
                            .matches("expenseincome|incomeexpense"))
                        throw new IllegalArgumentException("Invalid transfer");
                }
            }
            for (ContentValues ev : rows("SELECT * FROM evidence WHERE entry_id!=0"))
                if (rows("SELECT id FROM entries WHERE id=?", "" + n(ev, "entry_id")).isEmpty())
                    throw new IllegalArgumentException("Orphaned alert");
            for (ContentValues en : rows("SELECT * FROM entries WHERE duplicate_of!=0")) {
                List<ContentValues> target =
                    rows("SELECT * FROM entries WHERE id=?", "" + n(en, "duplicate_of"));
                if (target.size() != 1 || n(target.get(0), "duplicate_of") != 0
                    || n(en, "duplicate_of") == n(en, "id") || n(en, "link") != 0)
                    throw new IllegalArgumentException("Invalid duplicate link");
            }
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }
}
