package com.dharay.kharcha;

import android.content.Context;
import android.content.res.Configuration;

/** Design tokens. Light and dark palettes follow the system theme. */
final class T {
    static boolean dark;
    static int BG, SURFACE, SURFACE2, INK, MUTED, FAINT, LINE, PRIMARY, PRIMARY_SOFT, ON_PRIMARY, RED,
        RED_SOFT, GREEN, GREEN_SOFT, AMBER, AMBER_SOFT, HERO1, HERO2, HERO_INK, HERO_MUTED, RIPPLE;

    /** Category hues, chosen to stay distinguishable on both light and dark surfaces. */
    static final int[] PALETTE = {0xffF97316, 0xff22C55E, 0xff3B82F6, 0xffEC4899, 0xffEAB308,
        0xffEF4444, 0xff6366F1, 0xffA855F7, 0xff14B8A6, 0xff84CC16, 0xff06B6D4, 0xffF59E0B,
        0xff8B5CF6, 0xff10B981, 0xff64748B};

    static void apply(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            BG = 0xff0B1110;
            SURFACE = 0xff141C1B;
            SURFACE2 = 0xff1D2726;
            INK = 0xffE9F1EF;
            MUTED = 0xff94A4A0;
            FAINT = 0xff5D6B68;
            LINE = 0xff25302E;
            PRIMARY = 0xff34D3AE;
            PRIMARY_SOFT = 0xff133A32;
            ON_PRIMARY = 0xff03211A;
            RED = 0xffFF6B6B;
            RED_SOFT = 0xff3A1A1C;
            GREEN = 0xff4ADE80;
            GREEN_SOFT = 0xff13301F;
            AMBER = 0xffFBBF24;
            AMBER_SOFT = 0xff3A2E10;
            HERO1 = 0xff0E3A34;
            HERO2 = 0xff12715F;
            RIPPLE = 0x33FFFFFF;
        } else {
            BG = 0xffF3F5F4;
            SURFACE = 0xffFFFFFF;
            SURFACE2 = 0xffECF1EF;
            INK = 0xff0E1B1A;
            MUTED = 0xff667673;
            FAINT = 0xffA3B0AD;
            LINE = 0xffE3E9E7;
            PRIMARY = 0xff0C8A72;
            PRIMARY_SOFT = 0xffDCF3EB;
            ON_PRIMARY = 0xffFFFFFF;
            RED = 0xffDC3B45;
            RED_SOFT = 0xffFDE7E8;
            GREEN = 0xff11995A;
            GREEN_SOFT = 0xffDBF5E6;
            AMBER = 0xffC77F00;
            AMBER_SOFT = 0xffFDF0D5;
            HERO1 = 0xff0A3833;
            HERO2 = 0xff0F7E69;
            RIPPLE = 0x22000000;
        }
        HERO_INK = 0xffFFFFFF;
        HERO_MUTED = 0xffB9DDD4;
    }

    static int alpha(int color, int a) {
        return (color & 0x00ffffff) | (a << 24);
    }

    private T() {}
}
