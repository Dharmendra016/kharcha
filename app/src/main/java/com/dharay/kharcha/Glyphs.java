package com.dharay.kharcha;

import android.content.Context;
import android.graphics.*;
import java.util.*;

/**
 * Kharcha's own line-icon set, drawn on a 24×24 grid with round 1.8-unit strokes so every icon
 * shares one visual weight. Usable as a view (optionally on a tinted circle) or as a drawable
 * inside text (buttons, chips, pills).
 */
final class Glyphs {
    /** Icons offered when the owner writes a custom category. */
    static final String[] PICKER = {"food", "coffee", "cart", "car", "bus", "fuel", "plane", "bag",
        "shirt", "bolt", "drop", "wifi", "phone", "home", "health", "heart", "education", "book",
        "film", "music", "game", "gym", "paw", "gift", "drink", "briefcase", "trend", "coins",
        "bank", "receipt", "card", "star", "box", "tag"};

    static final Set<String> KNOWN = new HashSet<>(Arrays.asList("food", "coffee", "cart", "car",
        "bus", "fuel", "plane", "bag", "shirt", "bolt", "drop", "wifi", "phone", "home", "health",
        "heart", "education", "book", "film", "music", "game", "gym", "paw", "gift", "drink",
        "briefcase", "trend", "coins", "bank", "receipt", "card", "star", "box", "tag", "question",
        "percent", "cash", "wallet", "out", "in", "swap", "clipboard", "review", "check",
        "check-circle", "alert", "search", "plus", "back", "left", "right", "list", "chart",
        "settings", "edit", "trash", "copy", "undo", "unlink", "target", "shield", "pulse", "bell",
        "clock", "download", "refresh", "file", "info", "sparkle", "calendar", "chat", "lock", "dot",
        "x", "sprout", "link"));

    static boolean known(String name) {
        return name != null && KNOWN.contains(name);
    }

    private static final RectF R = new RectF();

    private static void dot(Canvas c, float x, float y, float r, Paint p) {
        Paint.Style s = p.getStyle();
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, y, r, p);
        p.setStyle(s);
    }

    private static void rr(Canvas c, float l, float t, float r, float b, float rad, Paint p) {
        c.drawRoundRect(l, t, r, b, rad, rad, p);
    }

    private static Path poly(float... xy) {
        Path path = new Path();
        path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i + 1]);
        return path;
    }

    private static Path heart() {
        Path h = new Path();
        h.moveTo(12, 20);
        h.cubicTo(5, 15.5f, 3, 12, 3, 8.6f);
        h.cubicTo(3, 6, 5, 4, 7.5f, 4);
        h.cubicTo(9.5f, 4, 11, 5, 12, 6.6f);
        h.cubicTo(13, 5, 14.5f, 4, 16.5f, 4);
        h.cubicTo(19, 4, 21, 6, 21, 8.6f);
        h.cubicTo(21, 12, 19, 15.5f, 12, 20);
        h.close();
        return h;
    }

    /** Draws {@code name} in 24-unit space with a stroke paint. */
    static void draw(Canvas c, String name, Paint p) {
        Path path = new Path();
        switch (name) {
            case "food":
                c.drawLine(7, 3, 7, 21, p);
                c.drawLine(4.5f, 3, 4.5f, 8, p);
                c.drawLine(9.5f, 3, 9.5f, 8, p);
                path.moveTo(4.5f, 8);
                path.quadTo(4.5f, 11, 7, 11);
                path.quadTo(9.5f, 11, 9.5f, 8);
                c.drawPath(path, p);
                path.reset();
                path.moveTo(16.5f, 21);
                path.lineTo(16.5f, 3);
                path.quadTo(20, 5, 20, 11);
                path.quadTo(20, 13.5f, 16.5f, 13.5f);
                c.drawPath(path, p);
                break;
            case "coffee":
                path.moveTo(5, 9);
                path.lineTo(16, 9);
                path.lineTo(16, 15);
                path.quadTo(16, 19.5f, 11.5f, 19.5f);
                path.lineTo(9.5f, 19.5f);
                path.quadTo(5, 19.5f, 5, 15);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(16, 11);
                path.lineTo(17.5f, 11);
                path.quadTo(20, 11, 20, 13.5f);
                path.quadTo(20, 16, 17.5f, 16);
                path.lineTo(16, 16);
                c.drawPath(path, p);
                c.drawLine(8.5f, 3.5f, 8.5f, 6, p);
                c.drawLine(12.5f, 3.5f, 12.5f, 6, p);
                break;
            case "cart":
                c.drawPath(poly(2.5f, 4, 5.3f, 4, 7.8f, 15, 18, 15, 20.3f, 7.5f, 6.4f, 7.5f), p);
                dot(c, 9, 19, 1.5f, p);
                dot(c, 17, 19, 1.5f, p);
                break;
            case "car":
                rr(c, 3.5f, 11, 20.5f, 17, 2.2f, p);
                path.moveTo(6, 11);
                path.lineTo(7.4f, 7);
                path.quadTo(7.8f, 6, 9, 6);
                path.lineTo(15, 6);
                path.quadTo(16.2f, 6, 16.6f, 7);
                path.lineTo(18, 11);
                c.drawPath(path, p);
                c.drawLine(6.5f, 17, 6.5f, 19.5f, p);
                c.drawLine(17.5f, 17, 17.5f, 19.5f, p);
                dot(c, 7.3f, 14, 1, p);
                dot(c, 16.7f, 14, 1, p);
                break;
            case "bus":
                rr(c, 5, 3.5f, 19, 18, 3, p);
                c.drawLine(5, 11, 19, 11, p);
                dot(c, 8.5f, 14.5f, 1, p);
                dot(c, 15.5f, 14.5f, 1, p);
                c.drawLine(8, 18, 8, 20.5f, p);
                c.drawLine(16, 18, 16, 20.5f, p);
                break;
            case "fuel":
                rr(c, 4, 3.5f, 13, 20.5f, 2, p);
                c.drawLine(4, 10, 13, 10, p);
                path.moveTo(13, 8);
                path.lineTo(15.5f, 8);
                path.quadTo(17, 8, 17, 9.5f);
                path.lineTo(17, 16);
                path.quadTo(17, 17.5f, 18.5f, 17.5f);
                path.quadTo(20, 17.5f, 20, 16);
                path.lineTo(20, 8);
                path.lineTo(17.5f, 5.5f);
                c.drawPath(path, p);
                break;
            case "plane":
                c.drawPath(poly(21, 3, 3, 10.5f, 10, 13.8f, 13.5f, 21, 21, 3), p);
                c.drawLine(21, 3, 10, 13.8f, p);
                break;
            case "bag":
                c.drawPath(poly(5, 8, 19, 8, 18, 20.5f, 6, 20.5f, 5, 8), p);
                path.moveTo(9, 10.5f);
                path.lineTo(9, 7);
                path.quadTo(9, 4, 12, 4);
                path.quadTo(15, 4, 15, 7);
                path.lineTo(15, 10.5f);
                c.drawPath(path, p);
                break;
            case "shirt":
                path.moveTo(8, 3.5f);
                path.lineTo(3, 6.5f);
                path.lineTo(5, 11);
                path.lineTo(7, 10);
                path.lineTo(7, 20.5f);
                path.lineTo(17, 20.5f);
                path.lineTo(17, 10);
                path.lineTo(19, 11);
                path.lineTo(21, 6.5f);
                path.lineTo(16, 3.5f);
                path.quadTo(14.5f, 6, 12, 6);
                path.quadTo(9.5f, 6, 8, 3.5f);
                path.close();
                c.drawPath(path, p);
                break;
            case "bolt":
                c.drawPath(poly(13.5f, 2.5f, 5, 13.5f, 11.5f, 13.5f, 10.5f, 21.5f, 19, 10.5f, 12.5f,
                               10.5f, 13.5f, 2.5f),
                    p);
                break;
            case "drop":
                path.moveTo(12, 3.5f);
                path.cubicTo(12, 3.5f, 5.5f, 10.5f, 5.5f, 14.5f);
                path.cubicTo(5.5f, 18.2f, 8.4f, 21, 12, 21);
                path.cubicTo(15.6f, 21, 18.5f, 18.2f, 18.5f, 14.5f);
                path.cubicTo(18.5f, 10.5f, 12, 3.5f, 12, 3.5f);
                path.close();
                c.drawPath(path, p);
                break;
            case "wifi":
                for (float r : new float[] {9, 5.5f}) {
                    R.set(12 - r, 19 - r, 12 + r, 19 + r);
                    c.drawArc(R, 225, 90, false, p);
                }
                dot(c, 12, 18.3f, 1.3f, p);
                break;
            case "phone":
                rr(c, 6.5f, 2.5f, 17.5f, 21.5f, 2.8f, p);
                c.drawLine(10.5f, 18.3f, 13.5f, 18.3f, p);
                break;
            case "home":
                c.drawPath(poly(3.5f, 10.5f, 12, 3.8f, 20.5f, 10.5f), p);
                rr(c, 5.5f, 9.5f, 18.5f, 20.5f, 2.5f, p);
                c.drawPath(poly(10, 20.5f, 10, 15, 14, 15, 14, 20.5f), p);
                break;
            case "health":
                rr(c, 3.5f, 3.5f, 20.5f, 20.5f, 5, p);
                c.drawLine(12, 8, 12, 16, p);
                c.drawLine(8, 12, 16, 12, p);
                break;
            case "heart":
                c.drawPath(heart(), p);
                break;
            case "education":
                c.drawPath(poly(2.5f, 9.5f, 12, 5, 21.5f, 9.5f, 12, 14, 2.5f, 9.5f), p);
                path.moveTo(6.5f, 11.5f);
                path.lineTo(6.5f, 16);
                path.quadTo(12, 20, 17.5f, 16);
                path.lineTo(17.5f, 11.5f);
                c.drawPath(path, p);
                c.drawLine(21.5f, 9.5f, 21.5f, 14.5f, p);
                break;
            case "book":
                path.moveTo(12, 6.5f);
                path.quadTo(8.5f, 4, 3.5f, 5);
                path.lineTo(3.5f, 18.5f);
                path.quadTo(8.5f, 17.5f, 12, 20);
                path.quadTo(15.5f, 17.5f, 20.5f, 18.5f);
                path.lineTo(20.5f, 5);
                path.quadTo(15.5f, 4, 12, 6.5f);
                path.close();
                c.drawPath(path, p);
                c.drawLine(12, 6.5f, 12, 20, p);
                break;
            case "film":
                rr(c, 3, 5, 21, 19, 3, p);
                c.drawPath(poly(10, 9, 15, 12, 10, 15, 10, 9), p);
                break;
            case "music":
                c.drawCircle(7, 17.5f, 2.5f, p);
                c.drawCircle(17, 15.5f, 2.5f, p);
                c.drawPath(poly(9.5f, 17.5f, 9.5f, 6, 19.5f, 4, 19.5f, 15.5f), p);
                c.drawLine(9.5f, 9.5f, 19.5f, 7.5f, p);
                break;
            case "game":
                rr(c, 2.5f, 7, 21.5f, 18, 5.5f, p);
                c.drawLine(7.5f, 10.5f, 7.5f, 14.5f, p);
                c.drawLine(5.5f, 12.5f, 9.5f, 12.5f, p);
                dot(c, 15.5f, 11.3f, 1.1f, p);
                dot(c, 17.8f, 13.7f, 1.1f, p);
                break;
            case "gym":
                c.drawLine(7, 12, 17, 12, p);
                rr(c, 4, 7.5f, 7, 16.5f, 1.2f, p);
                rr(c, 17, 7.5f, 20, 16.5f, 1.2f, p);
                c.drawLine(2.2f, 10, 2.2f, 14, p);
                c.drawLine(21.8f, 10, 21.8f, 14, p);
                break;
            case "paw":
                R.set(8, 12, 16, 19.5f);
                c.drawOval(R, p);
                dot(c, 6, 10.3f, 1.7f, p);
                dot(c, 9.5f, 6.5f, 1.7f, p);
                dot(c, 14.5f, 6.5f, 1.7f, p);
                dot(c, 18, 10.3f, 1.7f, p);
                break;
            case "gift":
                rr(c, 4.5f, 11, 19.5f, 20.5f, 1.5f, p);
                rr(c, 3, 7.5f, 21, 11, 1.2f, p);
                c.drawLine(12, 7.5f, 12, 20.5f, p);
                path.moveTo(12, 7.5f);
                path.quadTo(8, 7.5f, 8, 5.3f);
                path.quadTo(8, 3.5f, 9.8f, 3.5f);
                path.quadTo(11.6f, 3.5f, 12, 7.5f);
                path.quadTo(12.4f, 3.5f, 14.2f, 3.5f);
                path.quadTo(16, 3.5f, 16, 5.3f);
                path.quadTo(16, 7.5f, 12, 7.5f);
                c.drawPath(path, p);
                break;
            case "drink":
                c.drawPath(poly(6, 4, 18, 4, 16.5f, 20.5f, 7.5f, 20.5f, 6, 4), p);
                c.drawLine(6.6f, 10, 17.4f, 10, p);
                break;
            case "briefcase":
                rr(c, 3, 7.5f, 21, 19.5f, 2.2f, p);
                path.moveTo(9, 7.5f);
                path.lineTo(9, 5.5f);
                path.quadTo(9, 4.3f, 10.2f, 4.3f);
                path.lineTo(13.8f, 4.3f);
                path.quadTo(15, 4.3f, 15, 5.5f);
                path.lineTo(15, 7.5f);
                c.drawPath(path, p);
                c.drawLine(3, 12.5f, 21, 12.5f, p);
                break;
            case "trend":
                c.drawPath(poly(3, 17, 9, 11, 13, 15, 20.5f, 7.5f), p);
                c.drawPath(poly(15, 7.5f, 20.5f, 7.5f, 20.5f, 13), p);
                break;
            case "coins":
                R.set(5, 3.5f, 19, 8.5f);
                c.drawOval(R, p);
                path.moveTo(5, 6);
                path.lineTo(5, 11);
                path.quadTo(5, 13.5f, 12, 13.5f);
                path.quadTo(19, 13.5f, 19, 11);
                path.lineTo(19, 6);
                path.moveTo(5, 11);
                path.lineTo(5, 16.5f);
                path.quadTo(5, 19, 12, 19);
                path.quadTo(19, 19, 19, 16.5f);
                path.lineTo(19, 11);
                c.drawPath(path, p);
                break;
            case "bank":
                c.drawPath(poly(3, 9, 12, 4, 21, 9, 3, 9), p);
                for (float x : new float[] {6, 10, 14, 18}) c.drawLine(x, 11.5f, x, 17, p);
                c.drawLine(3, 20, 21, 20, p);
                break;
            case "receipt":
                c.drawPath(poly(5.5f, 3, 18.5f, 3, 18.5f, 21, 16.3f, 19.5f, 14.2f, 21, 12, 19.5f,
                               9.8f, 21, 7.7f, 19.5f, 5.5f, 21, 5.5f, 3),
                    p);
                c.drawLine(9, 8, 15, 8, p);
                c.drawLine(9, 11.5f, 15, 11.5f, p);
                c.drawLine(9, 15, 12.5f, 15, p);
                break;
            case "card":
                rr(c, 2.5f, 5.5f, 21.5f, 18.5f, 2.5f, p);
                c.drawLine(2.5f, 10, 21.5f, 10, p);
                c.drawLine(6, 14.5f, 10, 14.5f, p);
                break;
            case "cash":
                rr(c, 2.5f, 6, 21.5f, 18, 2.2f, p);
                c.drawCircle(12, 12, 2.8f, p);
                dot(c, 6, 12, 0.9f, p);
                dot(c, 18, 12, 0.9f, p);
                break;
            case "wallet":
                rr(c, 3, 6.5f, 21, 20, 2.5f, p);
                path.moveTo(4, 7);
                path.lineTo(15.5f, 3.8f);
                path.quadTo(17, 3.5f, 17, 5);
                path.lineTo(17, 6.5f);
                c.drawPath(path, p);
                rr(c, 14.5f, 11, 21, 15.5f, 1.6f, p);
                dot(c, 17.3f, 13.25f, 0.8f, p);
                break;
            case "star": {
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float r = i % 2 == 0 ? 9.2f : 4f;
                    float x = 12 + (float) Math.cos(a) * r, y = 12.8f + (float) Math.sin(a) * r;
                    if (i == 0)
                        path.moveTo(x, y);
                    else
                        path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                break;
            }
            case "box":
                c.drawPath(poly(12, 3, 20.5f, 7.5f, 20.5f, 16.5f, 12, 21, 3.5f, 16.5f, 3.5f, 7.5f, 12, 3), p);
                c.drawPath(poly(3.5f, 7.5f, 12, 12, 20.5f, 7.5f), p);
                c.drawLine(12, 12, 12, 21, p);
                break;
            case "tag":
                c.drawPath(poly(3.5f, 3.5f, 11.5f, 3.5f, 20.5f, 12.5f, 12.5f, 20.5f, 3.5f, 11.5f,
                               3.5f, 3.5f),
                    p);
                dot(c, 8, 8, 1.4f, p);
                break;
            case "question":
                c.drawCircle(12, 12, 9, p);
                path.moveTo(9.3f, 9.6f);
                path.quadTo(9.3f, 7, 12, 7);
                path.quadTo(14.7f, 7, 14.7f, 9.4f);
                path.quadTo(14.7f, 11.2f, 12, 12.2f);
                path.lineTo(12, 13.6f);
                c.drawPath(path, p);
                dot(c, 12, 16.9f, 1, p);
                break;
            case "percent":
                c.drawCircle(7.5f, 7.5f, 2.4f, p);
                c.drawCircle(16.5f, 16.5f, 2.4f, p);
                c.drawLine(18.5f, 5.5f, 5.5f, 18.5f, p);
                break;
            case "out":
                c.drawLine(7, 17, 17, 7, p);
                c.drawPath(poly(8.5f, 7, 17, 7, 17, 15.5f), p);
                break;
            case "in":
                c.drawLine(17, 7, 7, 17, p);
                c.drawPath(poly(7, 8.5f, 7, 17, 15.5f, 17), p);
                break;
            case "swap":
                c.drawLine(4, 8.5f, 19, 8.5f, p);
                c.drawPath(poly(15.5f, 5, 19, 8.5f, 15.5f, 12), p);
                c.drawLine(20, 15.5f, 5, 15.5f, p);
                c.drawPath(poly(8.5f, 12, 5, 15.5f, 8.5f, 19), p);
                break;
            case "clipboard":
                rr(c, 5, 4.5f, 19, 21, 2.5f, p);
                rr(c, 9, 2.8f, 15, 6.3f, 1.3f, p);
                c.drawLine(8.5f, 11, 15.5f, 11, p);
                c.drawLine(8.5f, 15, 13.5f, 15, p);
                break;
            case "review":
                rr(c, 3.5f, 4, 20.5f, 20, 3.5f, p);
                c.drawPath(poly(3.5f, 13.5f, 8, 13.5f, 9.5f, 16, 14.5f, 16, 16, 13.5f, 20.5f, 13.5f), p);
                break;
            case "check":
                c.drawPath(poly(5, 12.5f, 10, 17.5f, 19.5f, 7), p);
                break;
            case "check-circle":
                c.drawCircle(12, 12, 9, p);
                c.drawPath(poly(8, 12.3f, 11, 15.3f, 16.3f, 9.3f), p);
                break;
            case "alert":
                path.moveTo(10.3f, 4.5f);
                path.quadTo(12, 1.8f, 13.7f, 4.5f);
                path.lineTo(21, 17.8f);
                path.quadTo(22.4f, 20.5f, 19.4f, 20.5f);
                path.lineTo(4.6f, 20.5f);
                path.quadTo(1.6f, 20.5f, 3, 17.8f);
                path.close();
                c.drawPath(path, p);
                c.drawLine(12, 9.5f, 12, 13.8f, p);
                dot(c, 12, 17, 1, p);
                break;
            case "search":
                c.drawCircle(10.5f, 10.5f, 6, p);
                c.drawLine(15, 15, 20, 20, p);
                break;
            case "plus":
                c.drawLine(12, 5, 12, 19, p);
                c.drawLine(5, 12, 19, 12, p);
                break;
            case "x":
                c.drawLine(6.5f, 6.5f, 17.5f, 17.5f, p);
                c.drawLine(17.5f, 6.5f, 6.5f, 17.5f, p);
                break;
            case "back":
                c.drawPath(poly(14.5f, 5, 7.5f, 12, 14.5f, 19), p);
                break;
            case "left":
                c.drawPath(poly(14, 6, 8, 12, 14, 18), p);
                break;
            case "right":
                c.drawPath(poly(10, 6, 16, 12, 10, 18), p);
                break;
            case "list":
                for (int i = 0; i < 3; i++) {
                    float y = 6.5f + i * 5.5f;
                    c.drawLine(9, y, 20, y, p);
                    dot(c, 4.8f, y, 1.3f, p);
                }
                break;
            case "chart":
                c.drawLine(5, 20, 5, 13, p);
                c.drawLine(10, 20, 10, 6, p);
                c.drawLine(15, 20, 15, 10, p);
                c.drawLine(20, 20, 20, 4, p);
                break;
            case "settings":
                c.drawCircle(12, 12, 3.2f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI / 4 * i;
                    c.drawLine(12 + (float) Math.cos(a) * 6.3f, 12 + (float) Math.sin(a) * 6.3f,
                        12 + (float) Math.cos(a) * 8.8f, 12 + (float) Math.sin(a) * 8.8f, p);
                }
                c.drawCircle(12, 12, 6.3f, p);
                break;
            case "edit":
                path.moveTo(4, 20);
                path.lineTo(4.8f, 16);
                path.lineTo(15.4f, 5.4f);
                path.quadTo(16.5f, 4.3f, 17.6f, 5.4f);
                path.lineTo(18.6f, 6.4f);
                path.quadTo(19.7f, 7.5f, 18.6f, 8.6f);
                path.lineTo(8, 19.2f);
                path.close();
                c.drawPath(path, p);
                c.drawLine(13.5f, 7.3f, 16.7f, 10.5f, p);
                break;
            case "trash":
                c.drawLine(4, 6.5f, 20, 6.5f, p);
                c.drawPath(poly(9, 6.5f, 9, 4, 15, 4, 15, 6.5f), p);
                c.drawPath(poly(6, 6.5f, 7, 20.5f, 17, 20.5f, 18, 6.5f), p);
                c.drawLine(10, 10.5f, 10, 16.5f, p);
                c.drawLine(14, 10.5f, 14, 16.5f, p);
                break;
            case "copy":
                rr(c, 8.5f, 8.5f, 20, 20, 2.5f, p);
                path.moveTo(15.5f, 8.5f);
                path.lineTo(15.5f, 5.5f);
                path.quadTo(15.5f, 4, 14, 4);
                path.lineTo(5.5f, 4);
                path.quadTo(4, 4, 4, 5.5f);
                path.lineTo(4, 14);
                path.quadTo(4, 15.5f, 5.5f, 15.5f);
                path.lineTo(8.5f, 15.5f);
                c.drawPath(path, p);
                break;
            case "undo":
                c.drawPath(poly(9, 5, 4, 10, 9, 15), p);
                path.moveTo(4, 10);
                path.lineTo(14.5f, 10);
                path.quadTo(20, 10, 20, 15);
                path.quadTo(20, 20, 14.5f, 20);
                path.lineTo(11, 20);
                c.drawPath(path, p);
                break;
            case "link":
            case "unlink":
                path.moveTo(10, 14);
                path.lineTo(14, 10);
                if (name.equals("link"))
                    c.drawPath(path, p);
                path.reset();
                path.moveTo(11, 6.5f);
                path.lineTo(12.5f, 5);
                path.quadTo(15.5f, 2, 18.5f, 5);
                path.quadTo(21.5f, 8, 18.5f, 11);
                path.lineTo(17, 12.5f);
                path.moveTo(13, 17.5f);
                path.lineTo(11.5f, 19);
                path.quadTo(8.5f, 22, 5.5f, 19);
                path.quadTo(2.5f, 16, 5.5f, 13);
                path.lineTo(7, 11.5f);
                c.drawPath(path, p);
                if (name.equals("unlink")) {
                    c.drawLine(3, 3, 6, 6, p);
                    c.drawLine(18, 18, 21, 21, p);
                }
                break;
            case "target":
                c.drawCircle(12, 12, 9, p);
                c.drawCircle(12, 12, 5.3f, p);
                dot(c, 12, 12, 1.8f, p);
                break;
            case "shield":
                path.moveTo(12, 3);
                path.lineTo(19.5f, 6);
                path.lineTo(19.5f, 11.5f);
                path.quadTo(19.5f, 17.5f, 12, 21);
                path.quadTo(4.5f, 17.5f, 4.5f, 11.5f);
                path.lineTo(4.5f, 6);
                path.close();
                c.drawPath(path, p);
                c.drawPath(poly(8.8f, 12, 11.2f, 14.4f, 15.5f, 9.8f), p);
                break;
            case "pulse":
                c.drawPath(poly(2.5f, 12, 7, 12, 9.5f, 6, 14, 18, 16.5f, 12, 21.5f, 12), p);
                break;
            case "bell":
                path.moveTo(6, 16.5f);
                path.lineTo(6, 11);
                path.quadTo(6, 5, 12, 5);
                path.quadTo(18, 5, 18, 11);
                path.lineTo(18, 16.5f);
                path.lineTo(19.5f, 18);
                path.lineTo(4.5f, 18);
                path.close();
                c.drawPath(path, p);
                c.drawLine(12, 3, 12, 5, p);
                path.reset();
                path.moveTo(10, 20.8f);
                path.quadTo(12, 22.3f, 14, 20.8f);
                c.drawPath(path, p);
                break;
            case "clock":
                c.drawCircle(12, 12, 9, p);
                c.drawPath(poly(12, 7, 12, 12, 15.5f, 14), p);
                break;
            case "download":
                c.drawLine(12, 4, 12, 15, p);
                c.drawPath(poly(7.5f, 10.5f, 12, 15, 16.5f, 10.5f), p);
                c.drawPath(poly(4.5f, 16.5f, 4.5f, 20, 19.5f, 20, 19.5f, 16.5f), p);
                break;
            case "refresh":
                R.set(4.5f, 4.5f, 19.5f, 19.5f);
                c.drawArc(R, 30, 300, false, p);
                c.drawPath(poly(19.3f, 3.6f, 18.5f, 8.25f, 13.9f, 7.5f), p);
                break;
            case "file":
                c.drawPath(poly(6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3), p);
                c.drawPath(poly(14, 3, 14, 8, 19, 8), p);
                c.drawLine(9, 13, 16, 13, p);
                c.drawLine(9, 17, 14, 17, p);
                break;
            case "info":
                c.drawCircle(12, 12, 9, p);
                c.drawLine(12, 11, 12, 16.5f, p);
                dot(c, 12, 7.8f, 1.1f, p);
                break;
            case "sparkle":
                path.moveTo(12, 3);
                path.quadTo(13, 10, 21, 12);
                path.quadTo(13, 14, 12, 21);
                path.quadTo(11, 14, 3, 12);
                path.quadTo(11, 10, 12, 3);
                path.close();
                c.drawPath(path, p);
                break;
            case "calendar":
                rr(c, 3.5f, 5, 20.5f, 20.5f, 2.5f, p);
                c.drawLine(3.5f, 10, 20.5f, 10, p);
                c.drawLine(8, 3, 8, 6.5f, p);
                c.drawLine(16, 3, 16, 6.5f, p);
                break;
            case "chat":
                path.moveTo(5, 4.5f);
                path.lineTo(19, 4.5f);
                path.quadTo(21, 4.5f, 21, 6.5f);
                path.lineTo(21, 14.5f);
                path.quadTo(21, 16.5f, 19, 16.5f);
                path.lineTo(10.5f, 16.5f);
                path.lineTo(6, 20);
                path.lineTo(6, 16.5f);
                path.lineTo(5, 16.5f);
                path.quadTo(3, 16.5f, 3, 14.5f);
                path.lineTo(3, 6.5f);
                path.quadTo(3, 4.5f, 5, 4.5f);
                path.close();
                c.drawPath(path, p);
                break;
            case "lock":
                rr(c, 5, 10.5f, 19, 20.5f, 2.5f, p);
                path.moveTo(8, 10.5f);
                path.lineTo(8, 8);
                path.quadTo(8, 4, 12, 4);
                path.quadTo(16, 4, 16, 8);
                path.lineTo(16, 10.5f);
                c.drawPath(path, p);
                break;
            case "sprout":
                c.drawLine(12, 21, 12, 11, p);
                path.moveTo(12, 13);
                path.quadTo(5, 13, 4.5f, 6);
                path.quadTo(11.5f, 6, 12, 13);
                path.moveTo(12, 11);
                path.quadTo(12.5f, 4, 19.5f, 3.5f);
                path.quadTo(19.5f, 10.5f, 12, 11);
                c.drawPath(path, p);
                break;
            case "dot":
                dot(c, 12, 12, 5, p);
                break;
            default:
                draw(c, "tag", p);
        }
    }

    static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    /** Icon as a view; with a non-zero {@code circle} colour it sits on a filled circle. */
    static class View extends android.view.View {
        String name;
        final Paint p;
        int circle;
        float scale = 0.5f;
        String number;
        final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
        View(Context c, String name, int color, int circle) {
            super(c);
            this.name = name;
            this.circle = circle;
            p = paint(color);
            bg.setColor(circle);
            label.setColor(color);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            if (circle == 0)
                scale = 1f;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        void color(int c) {
            p.setColor(c);
            label.setColor(c);
            invalidate();
        }
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), side = Math.min(w, h);
            if (circle != 0)
                c.drawCircle(w / 2, h / 2, side / 2, bg);
            if (number != null) {
                label.setTextSize(side * 0.4f);
                c.drawText(number, w / 2, h / 2 - (label.descent() + label.ascent()) / 2, label);
                return;
            }
            float s = side * scale / 24f;
            c.save();
            c.translate((w - 24 * s) / 2, (h - 24 * s) / 2);
            c.scale(s, s);
            Glyphs.draw(c, name, p);
            c.restore();
        }
    }

    /** Icon as a drawable for compound positions in text views. */
    static class Drawable extends android.graphics.drawable.Drawable {
        final String name;
        final Paint p;
        final int size;
        Drawable(String name, int color, int sizePx) {
            this.name = name;
            this.size = sizePx;
            p = paint(color);
            p.setStrokeWidth(2f);
            setBounds(0, 0, sizePx, sizePx);
        }
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            float s = Math.min(b.width(), b.height()) / 24f;
            c.save();
            c.translate(b.left, b.top);
            c.scale(s, s);
            Glyphs.draw(c, name, p);
            c.restore();
        }
        public int getIntrinsicWidth() {
            return size;
        }
        public int getIntrinsicHeight() {
            return size;
        }
        public void setAlpha(int a) {
            p.setAlpha(a);
        }
        public void setColorFilter(ColorFilter f) {
            p.setColorFilter(f);
        }
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private Glyphs() {}
}
