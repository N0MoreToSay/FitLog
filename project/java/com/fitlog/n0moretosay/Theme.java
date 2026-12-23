package com.fitlog.n0moretosay;

import android.content.Context;
import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;

/**
 * FitLog 设计令牌。
 *
 * 收敛后的规则（所有页面共用，不再各自发明）：
 * 1. 字号只有四档：20 标题 / 16 模块标题 / 14 正文 / 12 辅助备注；字重只有 400 / 500 / 600。
 * 2. 颜色只有三档文字 + 一个主色；主色低饱和，深色下不换色，只提亮强调文字。
 * 3. 圆角：卡片 16、主按钮 12；卡片内边距 20 / 16，卡片之间 18。
 * 4. 表面三级：BG（画布）→ CARD（卡片，带极淡投影）→ CARD2/CARD3（卡内嵌入块）。
 */
final class Theme {
    /* ---- 字号 / 字重 / 圆角 / 间距 ---- */
    static final float S_TITLE = 20f, S_HEAD = 16f, S_BODY = 14.5f, S_NOTE = 12.5f;
    static final int W_REG = 450, W_MED = 550, W_SEMI = 650;
    static final float R_CARD = 16f, R_BTN = 12f, GAP = 18f;
    static final float PAD_V = 20f, PAD_H = 16f;
    static final float LINE_MULT = 1.45f;

    static final String[] ACCENT_IDS = {"mint", "blue", "teal", "moss", "clay", "rose", "violet", "graphite"};
    static final String[] ACCENT_NAMES = {"松绿", "靛青", "青瓷", "苔绿", "陶土", "绛红", "墨紫", "石墨"};

    /* ---- 表面 ---- */
    static int BG, CARD, CARD2, CARD3;
    /* ---- 分隔 ---- */
    static int LINE, LINE2;
    /* ---- 文字 ---- */
    static int TX, TX2, TX3;
    /* ---- 强调 ---- */
    static int ACC, ACC2, ACC_BG, ACC_LINE, ACC_RGB, ON_ACC;
    /* ---- 语义 ---- */
    static int DANGER, DANGER_BG;
    /* ---- 杂项 ---- */
    static int NAV_BG, SCRIM, SHADOW, GRID;

    static boolean LIGHT;
    static String MODE = "auto", ACCENT = "mint";

    /** 浅色主题下的八个取值：同一个低饱和区间（S 32–48% / L 28–40%）。 */
    private static final int[] LIGHT_ACCENTS = {
            0xFF207559, 0xFF2C5F7C, 0xFF2E6E6B, 0xFF5A6B3B,
            0xFF8A5A3B, 0xFF9B4A5A, 0xFF5B4A72, 0xFF4A5568};
    static void apply(Context c) {
        MODE = Store.s("theme", "auto");
        ACCENT = Store.s("accent", "mint");
        boolean dark = "dark".equals(MODE);
        if ("auto".equals(MODE)) {
            int ui = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            dark = ui != android.content.res.Configuration.UI_MODE_NIGHT_NO;
        }
        LIGHT = !dark;
        if (LIGHT) {
            BG = 0xFFFBFBF9; CARD = 0xFFFFFFFF; CARD2 = 0xFFF6F6F2; CARD3 = 0xFFEEEEEA;
            LINE = 0x0F000000; LINE2 = 0x1F000000;
            TX = 0xFF000000; TX2 = 0xFF454A50; TX3 = 0xFF62676E;
            DANGER = 0xFFB3261E; DANGER_BG = 0xFFFBEAE8;
            NAV_BG = 0xF7FBFBF9; SCRIM = 0x66000000; SHADOW = 0x0D000000; GRID = 0x12000000;
        } else {
            /* 深色模式保留四级表面，但扩大相邻层级亮度差，避免卡片融进背景。 */
            BG = 0xFF15181C; CARD = 0xFF22272D; CARD2 = 0xFF2D333A; CARD3 = 0xFF39414A;
            LINE = 0x24FFFFFF; LINE2 = 0x3DFFFFFF;
            TX = 0xFFFFFFFF; TX2 = 0xFFF0F3F6; TX3 = 0xFFCBD1D8;
            DANGER = 0xFFFFB4AB; DANGER_BG = 0xFF3B2220;
            NAV_BG = 0xF715181C; SCRIM = 0xB0000000; SHADOW = 0x80000000; GRID = 0x32FFFFFF;
        }
        if ("custom".equals(ACCENT)) {
            int custom;
            try { custom = Color.parseColor(Store.s("accent_custom", "#207559")); }
            catch (Throwable ignored) { custom = 0xFF207559; }
            set(0xFF000000 | (custom & 0x00FFFFFF));
            return;
        }
        int idx = 0;
        for (int i = 0; i < ACCENT_IDS.length; i++) if (ACCENT_IDS[i].equals(ACCENT)) idx = i;
        set(LIGHT_ACCENTS[idx]);
    }

    /** 两种模式展示并使用完全相同的强调色，切换明暗时不再发生色值漂移。 */
    static int[] swatches() {
        return LIGHT_ACCENTS.clone();
    }

    /** 核心强调色固定；深色模式仅提高辅助文字和细图标的亮度。 */
    private static void set(int acc) {
        ACC = acc;
        ACC2 = LIGHT ? acc : mix(acc, 0xFFFFFFFF, .46f);
        ACC_BG = LIGHT ? withAlpha(acc, 26) : withAlpha(ACC2, 54);
        ACC_LINE = LIGHT ? withAlpha(acc, 64) : withAlpha(ACC2, 104);
        ACC_RGB = acc;
        ON_ACC = 0xFFFFFFFF;
    }

    /** 图表与按钮使用同一个核心强调色。 */
    static int fill() { return ACC; }

    /** 热度格：0 是空位，1–4 逐级加深。 */
    static int heat(int level) {
        int base = fill();
        if (level <= 0) return withAlpha(base, LIGHT ? 20 : 26);
        int a = level == 1 ? 74 : level == 2 ? 122 : level == 3 ? 186 : 255;
        return withAlpha(base, a);
    }

    /** 系统栏跟随画布色，图标明暗随主题切换。 */
    static void applySystemBars(Activity activity) {
        if (Build.VERSION.SDK_INT < 21) return;
        Window window = activity.getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (LIGHT) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    static int withAlpha(int base, int a255) { return (a255 << 24) | (base & 0xFFFFFF); }

    static int mix(int c1, int c2, float t) {
        float u = 1f - t;
        return 0xFF000000
                | (Math.round(Color.red(c1) * u + Color.red(c2) * t) << 16)
                | (Math.round(Color.green(c1) * u + Color.green(c2) * t) << 8)
                | Math.round(Color.blue(c1) * u + Color.blue(c2) * t);
    }

    static String label(String id) {
        if ("custom".equals(id)) return "自定义";
        for (int i = 0; i < ACCENT_IDS.length; i++) if (ACCENT_IDS[i].equals(id)) return ACCENT_NAMES[i];
        return "松绿";
    }
}
