package com.dharay.kharcha;

import static com.dharay.kharcha.Db.n;
import static com.dharay.kharcha.Db.s;

import android.content.ContentValues;
import java.util.*;

/** Built-in and user-written categories, each with an icon and a colour. */
final class Cats {
    static final class Cat {
        final String name, icon;
        final int color;
        final boolean custom;
        Cat(String name, String emoji, int color, boolean custom) {
            this.name = name;
            this.icon = emoji;
            this.color = color;
            this.custom = custom;
        }
    }

    // The "emoji" column now stores a Glyphs icon name; older values fall back to "tag".
    private static final Object[][] BUILTIN = {{"Food & dining", "food", 0xffF97316},
        {"Groceries", "cart", 0xff22C55E}, {"Transport", "car", 0xff3B82F6},
        {"Shopping", "bag", 0xffEC4899}, {"Bills", "bolt", 0xffEAB308}, {"Health", "health", 0xffEF4444},
        {"Education", "education", 0xff6366F1}, {"Entertainment", "film", 0xffA855F7},
        {"Fees", "percent", 0xff64748B}, {"Salary", "briefcase", 0xff10B981},
        {"Business", "trend", 0xff06B6D4}, {"Interest", "coins", 0xff84CC16},
        {"Gifts", "gift", 0xffF59E0B}, {"Other", "box", 0xff8B5CF6},
        {"Uncategorized", "question", 0xff94A3B8}};

    final LinkedHashMap<String, Cat> all = new LinkedHashMap<>();

    static Cats load(Db db) {
        Cats c = new Cats();
        for (Object[] b : BUILTIN)
            c.all.put(((String) b[0]).toLowerCase(Locale.ROOT),
                new Cat((String) b[0], (String) b[1], (Integer) b[2], false));
        for (ContentValues v : db.rows("SELECT * FROM categories ORDER BY name COLLATE NOCASE")) {
            String name = s(v, "name");
            if (!c.all.containsKey(name.toLowerCase(Locale.ROOT)))
                c.all.put(name.toLowerCase(Locale.ROOT),
                    new Cat(name, Glyphs.known(s(v, "emoji")) ? s(v, "emoji") : "tag",
                        (int) n(v, "color"), true));
        }
        return c;
    }

    Cat get(String name) {
        Cat c = all.get(name.toLowerCase(Locale.ROOT));
        if (c != null)
            return c;
        // A category from a restored backup or an old rule that is no longer defined.
        int hue = T.PALETTE[Math.abs(name.hashCode()) % T.PALETTE.length];
        return new Cat(name, "tag", hue, true);
    }

    /** Choosable categories: everything except the "Uncategorized" placeholder. */
    List<Cat> choosable() {
        List<Cat> out = new ArrayList<>();
        for (Cat c : all.values())
            if (!c.name.equals("Uncategorized"))
                out.add(c);
        return out;
    }

    List<Cat> custom() {
        List<Cat> out = new ArrayList<>();
        for (Cat c : all.values())
            if (c.custom)
                out.add(c);
        return out;
    }

    boolean exists(String name) {
        return all.containsKey(name.trim().toLowerCase(Locale.ROOT));
    }

    static int nextColor(Cats cats) {
        return T.PALETTE[cats.custom().size() % T.PALETTE.length];
    }

    static void add(Db db, String name, String emoji, int color) {
        String clean = name.trim().replaceAll("\\s+", " ");
        if (clean.isEmpty())
            throw new IllegalArgumentException("Type a category name.");
        if (clean.length() > 32)
            throw new IllegalArgumentException("Keep the category name under 32 characters.");
        ContentValues v = new ContentValues();
        v.put("name", clean);
        v.put("emoji", emoji);
        v.put("color", color);
        db.getWritableDatabase().insertWithOnConflict(
            "categories", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
    }

    /** Renames a custom category and moves its entries and merchant rules along with it. */
    static void rename(Db db, String from, String to, String emoji, int color) {
        android.database.sqlite.SQLiteDatabase d = db.getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("categories", "name=?", new String[] {from});
            add(db, to, emoji, color);
            String clean = to.trim().replaceAll("\\s+", " ");
            ContentValues v = new ContentValues();
            v.put("category", clean);
            d.update("entries", v, "category=?", new String[] {from});
            d.update("rules", v, "category=?", new String[] {from});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }

    /** Deletes a custom category; its entries fall back to Uncategorized for review. */
    static void delete(Db db, String name) {
        android.database.sqlite.SQLiteDatabase d = db.getWritableDatabase();
        d.beginTransaction();
        try {
            d.delete("categories", "name=?", new String[] {name});
            ContentValues v = new ContentValues();
            v.put("category", "Uncategorized");
            v.put("verified", 0);
            d.update("entries", v, "category=?", new String[] {name});
            d.delete("rules", "category=?", new String[] {name});
            d.setTransactionSuccessful();
        } finally {
            d.endTransaction();
        }
    }
}
