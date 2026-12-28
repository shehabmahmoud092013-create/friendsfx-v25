package friendfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.*;

final class Fx {
    enum Type { ARRIVE, LEAVE, JACKPOT, GALAXY, PAY, SPECIAL, FAREWELL }

    record Friend(String name, PlayerInfo info) {}

    private static final class Effect {
        final Type type;
        List<Friend> friends;
        long start = -1, end;
        int cues, combo = 1;
        double amount;
        int style; // which animation and line this one uses

        Effect(Type type, List<Friend> friends) {
            this.type = type;
            this.friends = friends;
        }
    }

    private static final Deque<Effect> queue = new ArrayDeque<>();
    private static final int[] turn = new int[Type.values().length]; // takes turns, so you see them all

    private static final String[] ARRIVE_LINES = {"HAS ARRIVED", "CRASH LANDED", "WAS SUMMONED", "ENTERED THE ARENA",
            "IS BACK FOR REVENGE", "SPAWNED IN STYLE"};
    private static final String[] LEAVE_LINES = {"got swallowed", "blasted off", "turned to dust", "rage quit (maybe)"};
    private static final String[][] PAY_LINES = {
            {"EASY MONEY", "POCKET CHANGE", "CHA-CHING!", "SNACK MONEY"},
            {"NICE BAG!", "STACKS ON STACKS", "THE BANK IS HAPPY", "W PAYMENT"},
            {"HUGE DROP!", "YOU'RE LOADED", "ABSOLUTE W", "RICH ALERT"},
            {"MEGA PAYMENT", "JEFF BEZOS MODE", "ECONOMY = BROKEN", "GENERATIONAL WEALTH"}};

    static void add(Type type, List<Friend> friends) {
        if (queue.size() >= 6) return;
        Effect e = new Effect(type, friends);
        e.style = turn[type.ordinal()]++;
        queue.add(e);
    }

    static void clear() {
        queue.clear();
    }

    static boolean playing(Type type) {
        return !queue.isEmpty() && queue.peek().type == type;
    }

    static void render(GuiGraphics g) {
        Effect e = queue.peek();
        if (e == null) return;
        long now = System.currentTimeMillis();
        if (e.start < 0) {
            e.start = now;
            e.end = switch (e.type) {
                case ARRIVE -> 5200;
                case LEAVE -> 2600;
                case JACKPOT -> 7000;
                case GALAXY -> 6300;
                case SPECIAL -> 8500;
                case FAREWELL -> 4500;
                case PAY -> 1500 + tier(e.amount) * 1600;
            };
        }
        long t = now - e.start;
        if (t > e.end) {
            queue.poll();
            return;
        }
        switch (e.type) {
            case ARRIVE -> {
                if (e.style % 3 == 0) arrive(g, e, t);
                else if (e.style % 3 == 1) meteor(g, e, t);
                else lightning(g, e, t);
            }
            case LEAVE -> {
                if (e.style % 3 == 0) leave(g, e, t);
                else goodbye(g, e, t);
            }
            case JACKPOT -> jackpot(g, e, t);
            case GALAXY -> galaxy(g, e, t);
            case SPECIAL -> royal(g, e, t);
            case FAREWELL -> farewell(g, e, t);
            case PAY -> {
                int tier = Math.max(1, tier(e.amount));
                shower(g, t, tier * 14, tier, clamp((e.end - t) / 400f));
                switch (e.style % 6) {
                    case 0 -> portal(g, e, t);
                    case 1 -> payment(g, e, t);
                    case 2 -> shatter(g, e, t);
                    case 3 -> phoenix(g, e, t);
                    case 4 -> blades(g, e, t);
                    default -> storm(g, e, t);
                }
                if (Config.isSpecial(e.friends.get(0).name())) specialGift(g, t);
            }
        }
    }

    // ---- friend joins: black hole charges, implodes, goes supernova ----
    private static void arrive(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.38f;
        cue(e, 0, true, "charge");
        cue(e, 1, t >= 2100, "boom");
        if (t < 2100) {
            float grow = clamp(t / 900f), collapse = clamp((t - 1750) / 350f);
            float shake = t * t / 700000f;
            float sx = x + sin(t / 17.0) * shake, sy = y + cos(t / 13.0) * shake;
            float r = h * 0.12f * grow * (1 - collapse * 0.93f);
            g.fill(0, 0, w, h, argb(0.5f * grow, 0x12041F));
            inflow(g, sx, sy, r, t);
            blackHole(g, sx, sy, r, t * (float) t / 900000f);
            return;
        }
        long after = t - 2100;
        float fade = clamp((5200 - t) / 500f), pop = back(after / 500f);
        image(g, "rays", 256, x, y, w * 1.2f, w * 1.2f, after / 2500f, argb(fade * 0.6f, 0xFFC870));
        glow(g, x, y, h * 0.8f, argb(fade * 0.7f, 0x9050FF));
        head(g, f, x, y, h * 0.2f * pop * fade, (1 - clamp(after / 500f)) * 6.283f);
        explosion(g, x, y, after, true);
        float split = 6 * clamp(1 - after / 700f), ny = y + h * 0.15f;
        text(g, f.name(), x - split, ny, 3 * pop, argb(fade * 0.8f, 0xFF3070));
        text(g, f.name(), x + split, ny, 3 * pop, argb(fade * 0.8f, 0x30E0FF));
        text(g, f.name(), x, ny, 3 * pop, argb(fade, 0xFFFFFF));
        text(g, ARRIVE_LINES[e.style % ARRIVE_LINES.length], x, ny + 32, 1.5f * pop, argb(fade, 0xFFD040));
    }

    // ---- friend leaves: their head gets swallowed ----
    private static void leave(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.25f;
        cue(e, 0, true, "leave");
        if (t < 1900) {
            float r = h * 0.06f * clamp(t / 300f) * clamp((1900 - t) / 300f);
            inflow(g, x, y, r, t);
            blackHole(g, x, y, r, t / 150f);
            float p = clamp(t / 1600f);
            double a = p * p * 14;
            float d = (1 - p) * h * 0.2f;
            head(g, f, x + cos(a) * d, y + sin(a) * d * 0.6f, 32 * (1 - p), (float) a);
        } else {
            float q = clamp((t - 1900) / 600f);
            image(g, "ring", 256, x, y, q * h * 0.6f, q * h * 0.6f, 0, argb(1 - q, 0xB070FF));
            glow(g, x, y, (1 - q) * h * 0.25f, argb(1 - q, 0xFFFFFF));
        }
        text(g, f.name() + " " + LEAVE_LINES[0], x, y + h * 0.14f, 1.5f, argb(clamp((2600 - t) / 400f), 0xC8A8FF));
    }

    // ---- press B: friends orbit a black hole, which then blows them away ----
    private static void galaxy(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), n = e.friends.size();
        float x = w / 2f, y = h * 0.45f;
        cue(e, 0, true, "blackhole");
        cue(e, 1, t >= 4500, "boom");
        if (t >= 4500) {
            float p = (t - 4500) / 1800f;
            explosion(g, x, y, t - 4500, true);
            for (int i = 0; i < n; i++) {
                double a = 4.5 + i * Math.PI * 2 / n;
                head(g, e.friends.get(i), x + cos(a) * w * (0.28f + p * 0.5f), y + sin(a) * h * 0.2f + p * p * h * 0.6f,
                        28 * clamp(1 - p), p * 12);
            }
            return;
        }
        float grow = clamp(t / 800f);
        g.fill(0, 0, w, h, argb(0.6f * grow, 0x0A0218));
        for (int pass = 0; pass < 2; pass++) { // far side, then the hole, then near side
            for (int i = 0; i < n; i++) {
                double a = t / 1000.0 + i * Math.PI * 2 / n;
                if ((sin(a) >= 0) != (pass == 1)) continue;
                Friend f = e.friends.get(i);
                float depth = 1 + 0.35f * sin(a);
                float hx = x + cos(a) * w * 0.28f * grow, hy = y + sin(a) * h * 0.2f * grow;
                for (int k = 1; k <= 10; k++) {
                    double b = a - k * 0.07;
                    glow(g, x + cos(b) * w * 0.28f * grow, y + sin(b) * h * 0.2f * grow, (20 - k * 1.5f) * depth,
                            argb(0.5f - k * 0.045f, 0x9A5CFF));
                }
                head(g, f, hx, hy, 24 * depth, 0);
                text(g, f.name(), hx, hy + 14 * depth, depth, -1);
            }
            if (pass == 0) {
                float r = h * 0.09f * grow * (1 + 0.25f * clamp((t - 3800) / 700f));
                inflow(g, x, y, r, t);
                blackHole(g, x, y, r, t / 500f);
            }
        }
        text(g, n == 1 ? "1 FRIEND ONLINE" : n + " FRIENDS ONLINE", x, h * 0.08f, 2 * grow, 0xFFFFD040);
    }

    // ---- three or more friends: slot machine and coin fountain ----
    private static void jackpot(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), n = e.friends.size();
        int bw = 196, bh = 96, x = 8;
        float out = clamp((t - 6500) / 500f);
        int y = (int) (-bh - 4 + (bh + 12) * back(t / 500f) - out * (bh + 20));
        float cx = x + bw / 2f, cy = y + bh / 2f;
        boolean won = t >= 2800;
        if (won) {
            image(g, "rays", 256, cx, cy, 460, 460, t / 1500f, argb(0.6f * (1 - out), 0xFFD040));
            glow(g, cx, cy, 340, argb(0.7f * (1 - out), 0xFF8020));
        }
        g.fill(x - 2, y - 2, x + bw + 2, y + bh + 2, won && t / 150 % 2 == 0 ? 0xFFFFF4A0 : 0xFF5A0A12);
        g.fill(x, y, x + bw, y + bh, 0xFFE0A020);
        g.fill(x + 3, y + 3, x + bw - 3, y + bh - 3, 0xFFA01828);
        g.fill(x + 8, y + 9, x + bw - 8, y + 27, 0xFF2A0810);
        for (int i = 0; i < 16; i++) {
            glow(g, x + 13 + i * 11, y + 6, 9, (i + t / 150) % 2 == 0 ? 0xFFFFF4A0 : 0xFF806020);
        }
        for (int i = 0; i < 3; i++) {
            int rx = x + 10 + i * 60, ry = y + 31, rw = 56, rh = 48;
            long stop = 1400 + i * 700;
            g.fill(rx, ry, rx + rw, ry + rh, 0xFFF4ECD8);
            g.enableScissor(rx, ry, rx + rw, ry + rh);
            if (t < stop) {
                float offset = t % 90 / 90f * 28;
                for (int row = -1; row < 3; row++) {
                    int index = (int) Math.floorMod(t / 90 - row + i, (long) n);
                    head(g, e.friends.get(index), rx + rw / 2f, ry - 4 + row * 28 + offset, 22, 0);
                }
            } else {
                Friend f = e.friends.get(i % n);
                float since = clamp((t - stop) / 300f);
                float bounce = sin(since * Math.PI * 2) * 6 * (1 - since);
                head(g, f, rx + rw / 2f, ry + 19 + bounce, 28, 0);
                float scale = Math.min(1f, (rw - 4) / (float) Math.max(1, Minecraft.getInstance().font.width(f.name())));
                text(g, f.name(), rx + rw / 2f, ry + 37 + bounce, scale, 0xFF202020);
            }
            g.disableScissor();
            cue(e, i, t >= stop, "stop");
        }
        cue(e, 3, won, "jackpot");
        int[] rainbow = {0xFFFF5555, 0xFFFFAA00, 0xFFFFFF55, 0xFF55FF55, 0xFF55FFFF, 0xFF5599FF, 0xFFFF55FF};
        text(g, won ? "JACKPOT" : "SPINNING...", cx, y + 14, won ? 1.4f : 1f,
                won ? rainbow[(int) (t / 120 % rainbow.length)] : -1);
        text(g, n + (n == 1 ? " friend online" : " friends online"), cx, y + 83, 1f, -1);
        if (won) {
            float q = clamp((t - 2800) / 700f);
            image(g, "ring", 256, cx, cy, q * w * 1.5f, q * w * 1.5f, 0, argb(1 - q, 0xFFE080));
            coins(g, cx, cy, t - 2800, w * 0.12f, 140);
        }
    }

    // ---- small always-on list of friends who are online ----
    static void panel(GuiGraphics g, Collection<Friend> friends) {
        var font = Minecraft.getInstance().font;
        int shown = 0;
        int y = Config.corner < 2 ? 4 : g.guiHeight() - Math.min(8, friends.size()) * 16 - 40;
        for (Friend f : friends) {
            if (shown++ == 8) break;
            int width = font.width(f.name()) + 32;
            int left = Config.corner % 2 == 0 ? 4 : g.guiWidth() - width - 4;
            g.fill(left, y, left + width, y + 14, 0xA0100820);
            boolean vip = Config.isSpecial(f.name());
            g.fill(left, y, left + 2, y + 14, vip ? 0xFFFFC830 : 0xFF9A5CFF);
            if (vip) glow(g, left + 10, y + 7, 24, argb(0.6f + 0.3f * sin(System.currentTimeMillis() / 200.0), 0xFFC830));
            head(g, f, left + 10, y + 7, 10, 0);
            if (vip) crown(g, left + 10, y - 1, 10, 1);
            g.drawString(font, f.name(), left + 18, y + 3, vip ? 0xFFFFD040 : -1, true);
            glow(g, left + width - 7, y + 7, 10, argb(0.7f + 0.3f * sin(System.currentTimeMillis() / 250.0), 0x55FF77));
            y += 16;
        }
    }

    // ---- money: bigger payments get bigger animations ----
    private static int tier(double amount) { // 0 = too small to animate
        for (int i = 3; i >= 0; i--) {
            if (amount >= Config.amounts[i]) return i + 1;
        }
        return 0;
    }

    static void pay(Friend from, double amount) {
        for (Effect e : queue) {
            if (e.type != Type.PAY) continue; // payments close together stack into a combo
            int before = tier(e.amount);
            e.amount += amount;
            e.combo++;
            e.friends = List.of(from);
            if (tier(e.amount) > before) { // upgraded: replay as the bigger animation
                e.start = -1;
                e.cues = 0;
            } else if (e.start >= 0) {
                e.end = Math.max(e.end, System.currentTimeMillis() - e.start + 2500);
            }
            return;
        }
        if (tier(amount) == 0) return;
        Effect e = new Effect(Type.PAY, List.of(from));
        e.amount = amount;
        e.style = turn[Type.PAY.ordinal()]++;
        queue.add(e);
    }

    private static void payment(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float x = w / 2f, y = h * 0.35f, fade = clamp((e.end - t) / 400f);
        long boom = tier == 1 ? 0 : tier == 2 ? 1800 : 2100;
        cue(e, 0, true, tier == 1 ? "cash" : tier == 2 ? "blackhole" : "charge");
        if (t < boom) { // a black hole charges up and eats coins
            float grow = clamp(t / 700f), collapse = clamp((t - boom + 300) / 300f);
            float r = h * (tier == 2 ? 0.08f : 0.12f) * grow * (1 - collapse * 0.9f);
            float shake = tier == 2 ? 0 : t * t / 700000f;
            float sx = x + sin(t / 17.0) * shake, sy = y + cos(t / 13.0) * shake;
            if (tier > 2) g.fill(0, 0, w, h, argb(0.5f * grow, 0x12041F));
            inflow(g, sx, sy, r, t);
            blackHole(g, sx, sy, r, t * (float) t / 900000f);
            for (int i = 0; i < tier * 20; i++) {
                float p = (t - i * 20) / 1000f;
                if (p <= 0 || p >= 1) continue;
                double a = i * 2.4 + p * 5;
                float d = (1 - p) * h * 0.5f, size = 14 * (1 - p * 0.6f);
                image(g, "shuriken", 64, sx + cos(a) * d, sy + sin(a) * d * 0.5f, size, size, (float) a, -1);
            }
            return;
        }
        long after = t - boom;
        if (tier > 1) cue(e, 1, true, tier == 2 ? "cash" : "boom");
        if (tier >= 3) {
            image(g, "rays", 256, x, y, w * 1.2f, w * 1.2f, after / 2500f, argb(fade * 0.6f, 0xFFD040));
            glow(g, x, y, h * 0.9f, argb(fade * 0.7f, tier == 4 ? 0xFF8020 : 0x9050FF));
            explosion(g, x, y, after, true);
        } else {
            glow(g, x, y, h * 0.5f, argb(fade * 0.7f, 0xFFB020));
            if (tier == 2 && after < 600) {
                image(g, "ring", 256, x, y, after / 600f * w, after / 600f * w, 0, argb(1 - after / 600f, 0xB070FF));
            }
        }
        coins(g, x, y, after, 0, tier == 4 ? 220 : tier * 30);
        if (tier == 4) { // fireworks
            explosion(g, w * 0.2f, h * 0.3f, after - 900, false);
            explosion(g, w * 0.8f, h * 0.35f, after - 1800, false);
            explosion(g, x, h * 0.75f, after - 2700, false);
            cue(e, 2, after >= 900, "jackpot");
        }
        float pop = back(after / 400f), scale = (1.5f + tier * 0.5f) * pop;
        card(g, x, y - 6, pop, fade, tier, t);
        double value = e.amount * (1 - Math.pow(1 - clamp(after / 1200f), 3)); // counts up
        int color = tier < 4 ? 0x55FF55 : t / 150 % 2 == 0 ? 0xFFD040 : 0xFF55FF;
        text(g, "+$" + String.format(Locale.US, "%,.0f", value), x, y - 4 * scale, scale, argb(fade, color));
        if (tier == 4) text(g, payLine(e), x, y - 4 * scale - 22, 2 * pop, argb(fade, 0xFFD040));
        Friend from = e.friends.get(0);
        head(g, from, x, y + 30, 28 * pop * fade, 0);
        text(g, "from " + from.name(), x, y + 48, 1.2f * pop, argb(fade, 0xFFFFFF));
        if (e.combo > 1) text(g, "COMBO x" + e.combo, x, y + 64, 1.5f, argb(fade, 0xFFAA00));
    }

    private static String payLine(Effect e) {
        String[] lines = PAY_LINES[Math.max(1, tier(e.amount)) - 1];
        return lines[e.style % lines.length];
    }

    private static void arrivalText(GuiGraphics g, Effect e, float x, float y, long since, float fade) {
        float pop = back(since / 400f);
        text(g, e.friends.get(0).name(), x, y, 3 * pop, argb(fade, 0xFFFFFF));
        text(g, ARRIVE_LINES[e.style % ARRIVE_LINES.length], x, y + 32, 1.5f * pop, argb(fade, 0xFFD040));
    }

    private static void meteor(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.4f;
        cue(e, 0, true, "leave");
        cue(e, 1, t >= 1300, "boom");
        if (t < 1300) {
            float p = t / 1300f;
            for (int k = 30; k >= 0; k--) { // burning tail
                float q = Math.max(0, p - k * 0.012f);
                float qx = w * 1.05f + (x - w * 1.05f) * q * q, qy = -30 + (y + 30) * q * q;
                glow(g, qx + sin(k * 7 + t / 40.0) * 4, qy, 60 - k * 1.6f, argb(1 - k / 31f, k < 8 ? 0xFFF0B0 : 0xFF6A20));
            }
            head(g, f, w * 1.05f + (x - w * 1.05f) * p * p, -30 + (y + 30) * p * p, 30, t / 90f);
            return;
        }
        long after = t - 1300;
        float fade = clamp((5200 - t) / 500f);
        explosion(g, x, y, after, true);
        for (int i = 0; i < 40; i++) { // flying rocks
            float p = after / 1200f, side = (i % 2 == 0 ? 1 : -1) * (30 + i * 9 % 170);
            float py = y + 20 - (90 + i * 13 % 110) * p + 200 * p * p;
            int px = (int) (x + side * p), s = 3 + i % 5;
            if (p < 1.5f) g.fill(px, (int) py, px + s, (int) py + s, argb(fade, i % 3 == 0 ? 0xFF7A20 : 0x6B4A35));
        }
        head(g, f, x, y, h * 0.2f * back(after / 450f) * fade, 0);
        arrivalText(g, e, x, y + h * 0.15f, after, fade);
    }

    private static void bolt(GuiGraphics g, float x, float endY, int seed, float alpha) {
        float px = x;
        for (int y = 0; y < endY; y += 4) {
            px += sin(seed * 91.7 + y * 1.37) * 5 + (x - px) * 0.08f;
            g.fill((int) px - 4, y, (int) px + 5, y + 4, argb(alpha * 0.35f, 0x60B0FF));
            g.fill((int) px - 1, y, (int) px + 2, y + 4, argb(alpha, 0xF0FAFF));
        }
    }

    private static void lightning(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        float x = w / 2f, y = h * 0.4f, fade = clamp((5200 - t) / 500f);
        cue(e, 0, true, "charge");
        cue(e, 1, t >= 1500, "boom");
        g.fill(0, 0, w, h, argb(0.5f * fade * clamp(t / 500f), 0x081020));
        image(g, "ring", 256, x, y + 30, h * 0.5f, h * 0.16f, 0, argb(fade, 0x60D0FF));
        for (int i = 0; i < 30; i++) { // sparks circling the rune
            double a = i * Math.PI / 15 + t / 300.0;
            glow(g, x + cos(a) * h * 0.22f, y + 30 + sin(a) * h * 0.07f, 9, argb(fade, 0xA0E8FF));
        }
        if (t < 1500) {
            if (t % 400 < 120) bolt(g, x + sin(t / 400 * 5.0) * w * 0.25f, y + 30, (int) (t / 400), 0.8f);
            return;
        }
        long after = t - 1500;
        if (after < 450) {
            for (int i = -1; i <= 1; i++) bolt(g, x + i * 14, y + 30, i + 7, 1 - after / 450f);
        }
        if (Config.flashes && after < 250) g.fill(0, 0, w, h, argb(0.6f * (1 - after / 250f), 0xD8F0FF));
        head(g, e.friends.get(0), x, y, h * 0.2f * back(after / 400f) * fade, 0);
        arrivalText(g, e, x, y + h * 0.17f, after, fade);
    }

    // friend leaves: rocket launch or turning to dust
    private static void goodbye(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.4f, fade = clamp((2600 - t) / 400f);
        cue(e, 0, true, "leave");
        if (e.style % 3 == 1) {
            float p = clamp((t - 700) / 1200f), hy = y - p * p * h;
            float hx = x + (t < 700 ? sin(t / 15.0) * 3 : 0);
            for (int k = 0; k < 25; k++) {
                float drop = (t / 250f + k * 0.13f) % 1f;
                glow(g, hx + sin(k * 9.0) * 10 * drop, hy + 18 + drop * (20 + p * 90), 16 * (1 - drop),
                        argb((1 - drop) * fade, k % 2 == 0 ? 0xFFD040 : 0xFF5020));
            }
            head(g, f, hx, hy, 32, 0);
        } else {
            float p = clamp((t - 500) / 1600f);
            head(g, f, x, y, 40 * (1 - p), 0);
            for (int i = 0; i < 160; i++) {
                float start = (i % 16) / 40f, q = clamp((p - start) * 1.6f);
                if (p <= start || q >= 1) continue;
                int px = (int) (x - 20 + i % 16 * 2.5f + q * q * (60 + i * 7 % 90));
                int py = (int) (y - 20 + i / 16 * 4 - q * (10 + i * 11 % 40));
                g.fill(px, py, px + 3, py + 3, argb(1 - q, i % 3 == 0 ? 0xD8C0FF : i % 3 == 1 ? 0xB58A6A : 0x8A8A9A));
            }
        }
        text(g, f.name() + " " + LEAVE_LINES[e.style % 3 == 1 ? 1 : 2], x, y + h * 0.14f, 1.5f, argb(fade, 0xC8A8FF));
    }

    // shared by the new payment animations: counting amount, line, sender and combo
    private static void payText(GuiGraphics g, Effect e, float x, float y, long since, float fade) {
        int tier = Math.max(1, tier(e.amount));
        float pop = back(since / 400f);
        double value = e.amount * (1 - Math.pow(1 - clamp(since / 1200f), 3));
        card(g, x, y - 6, pop, fade, tier, since);
        text(g, payLine(e), x, y - 26, (1.2f + tier * 0.2f) * pop, argb(fade, 0xFFD040));
        text(g, "+$" + String.format(Locale.US, "%,.0f", value), x, y, (1.5f + tier * 0.4f) * pop, argb(fade, 0x55FF55));
        Friend from = e.friends.get(0);
        head(g, from, x, y + 40, 24 * pop * fade, 0);
        text(g, "from " + from.name(), x, y + 56, 1.2f * pop, argb(fade, 0xFFFFFF));
        if (e.combo > 1) text(g, "COMBO x" + e.combo, x, y + 72, 1.5f, argb(fade, 0xFFAA00));
    }

    private static void storm(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float fade = clamp((e.end - t) / 400f);
        cue(e, 0, true, "boom");
        cue(e, 1, t >= 300, "cash");
        g.fill(0, 0, w, h, argb(0.3f * fade, 0x06200C));
        shower(g, t + 4000, tier * 30, tier, fade);
        if (tier >= 2 && t % 700 < 110) bolt(g, (t / 700 * 0.37f % 1f) * w, h * 0.7f, (int) (t / 700), fade);
        payText(g, e, w / 2f, h * 0.35f, t, fade);
    }

    // ---- special friends ----
    private static void crown(GuiGraphics g, float cx, float bottom, int size, float alpha) {
        int left = (int) (cx - size / 2f), base = (int) bottom, tall = Math.max(2, size / 2);
        g.fill(left, base - size / 5 - 1, left + size, base, argb(alpha, 0xFFC020));
        for (int i = 0; i < size; i++) { // three points
            float peak = 1 - Math.min(1, Math.min(Math.abs(i - 1), Math.min(Math.abs(i - size / 2f), Math.abs(i - size + 2))) / (size / 5f + 1));
            g.fill(left + i, base - (int) (tall * peak) - size / 5 - 1, left + i + 1, base - size / 5, argb(alpha, 0xFFE060));
        }
        glow(g, cx, base - size / 6f, size / 4f + 2, argb(alpha, 0xFF3050)); // jewel
    }

    private static void wings(GuiGraphics g, float cx, float cy, float size, long t, float alpha) {
        float flap = sin(t / 280.0);
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 9; i++) {
                float reach = size * (2.3f - i * 0.17f);
                for (int k = 0; k < 14; k++) {
                    float q = k / 13f;
                    float px = cx + side * (size * 0.45f + q * reach);
                    float py = cy + i * size * 0.13f * (0.5f + q) - sin(q * 2.4) * size * (0.8f - i * 0.06f)
                            - flap * q * q * size * 0.55f;
                    glow(g, px, py, size * 0.34f * (1 - q * 0.6f), argb(alpha * (0.85f - q * 0.35f), i < 3 ? 0xFFFFFF : i < 6 ? 0xFFE8A0 : 0xFFB830));
                }
            }
        }
    }

    // big gold letters that ripple like a wave
    private static void waveText(GuiGraphics g, String s, float cx, float y, float scale, long t, float alpha) {
        if (scale <= 0) return;
        var font = Minecraft.getInstance().font;
        float x = cx - font.width(s) * scale / 2;
        int[] gold = {0xFFFFFF, 0xFFF2A0, 0xFFD040, 0xFFAA20, 0xFFD040, 0xFFF2A0};
        for (int i = 0; i < s.length(); i++) {
            String letter = String.valueOf(s.charAt(i));
            float wide = font.width(letter) * scale;
            float wave = sin(t / 160.0 - i * 0.6) * scale * 1.2f;
            text(g, letter, x + wide / 2, y + wave, scale, argb(alpha, gold[(int) ((t / 90 + i) % gold.length)]));
            x += wide;
        }
    }

    private static void bars(GuiGraphics g, float amount) { // movie style black bars
        int size = (int) (g.guiHeight() * 0.11f * amount);
        g.fill(0, 0, g.guiWidth(), size, 0xFF000000);
        g.fill(0, g.guiHeight() - size, g.guiWidth(), g.guiHeight(), 0xFF000000);
        g.fill(0, size, g.guiWidth(), size + 1, 0xFFFFC830);
        g.fill(0, g.guiHeight() - size - 1, g.guiWidth(), g.guiHeight() - size, 0xFFFFC830);
    }

    private static void royal(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, y = h * 0.42f;
        float fade = clamp((8500 - t) / 700f), cinema = clamp(t / 500f) * fade;
        cue(e, 0, true, "royal");
        cue(e, 1, t >= 2200, "boom");
        g.fill(0, 0, w, h, argb(0.65f * cinema, 0x0C0620));
        for (int i = 0; i < 80; i++) { // twinkling stars
            float sx = (i * 0.618034f % 1f) * w, sy = (i * 0.754877f % 1f) * h;
            glow(g, sx, sy, 4 + 4 * Math.abs(sin(t / 300.0 + i)), argb(cinema, 0xFFF4C0));
        }
        if (t < 2200) { // a golden summoning circle draws itself
            float draw = clamp(t / 1700f), r = h * 0.3f * (1 - 0.3f * clamp((t - 1900) / 300f));
            for (int i = 0; i < 120 * draw; i++) {
                double a = i * Math.PI / 60 + t / 900.0;
                glow(g, x + cos(a) * r, y + sin(a) * r, 8, 0xFFFFD040);
                glow(g, x + cos(-a) * r * 0.72f, y + sin(-a) * r * 0.72f, 6, 0xFFFFF4C0);
            }
            for (int i = 0; i < 6; i++) { // star inside
                double a = i * Math.PI / 3 - t / 700.0, b = a + Math.PI * 2 / 3;
                for (int k = 0; k < 24 * draw; k++) {
                    float q = k / 24f;
                    glow(g, x + (cos(a) * (1 - q) + cos(b) * q) * r, y + (sin(a) * (1 - q) + sin(b) * q) * r, 5, 0xFFFFAA20);
                }
                float pillar = x + (i - 2.5f) * w * 0.15f, rise = h * clamp((t - 300 - i * 180) / 500f);
                g.fill((int) pillar - 7, (int) (h - rise), (int) pillar + 7, h, argb(0.2f, 0xFFD040));
                g.fill((int) pillar - 2, (int) (h - rise), (int) pillar + 2, h, argb(0.8f, 0xFFF8D0));
            }
            inflow(g, x, y, h * 0.09f, t);
            glow(g, x, y, h * (0.1f + 0.5f * clamp((t - 1400) / 800f)), argb(0.9f, 0xFFF4C0));
        } else {
            long after = t - 2200;
            image(g, "rays", 256, x, y, w * 1.5f, w * 1.5f, after / 3000f, argb(0.7f * fade, 0xFFD040));
            image(g, "rays", 256, x, y, w * 1.1f, w * 1.1f, -after / 2200f, argb(0.5f * fade, 0xFFFFFF));
            glow(g, x, y, h, argb(0.6f * fade, 0xFF9020));
            float pop = back(after / 600f), size = h * 0.2f * pop * fade;
            wings(g, x, y, size, t, fade);
            head(g, f, x, y, size, 0);
            crown(g, x, y - size * 0.55f - 3 + sin(t / 250.0) * 2, (int) (size * 0.75f), fade);
            for (int i = 0; i < 8; i++) { // orbiting stars
                double a = i * Math.PI / 4 + t / 600.0;
                text(g, "\u2605", x + cos(a) * size * 1.5f, y + sin(a) * size * 0.45f + size * 0.3f, 1.5f, argb(fade, 0xFFF080));
            }
            explosion(g, x, y, after, true);
            explosion(g, w * 0.18f, h * 0.3f, after - 800, false);
            explosion(g, w * 0.82f, h * 0.3f, after - 1500, false);
            explosion(g, w * 0.3f, h * 0.7f, after - 2600, false);
            explosion(g, w * 0.7f, h * 0.7f, after - 3400, false);
            if (after < 500) {
                for (int i = 0; i < 6; i++) bolt(g, w * (0.08f + i * 0.17f), y + h * 0.3f, i + 3, 1 - after / 500f);
            }
            coins(g, x, h * 0.15f, after - 400, 0, 90);
            waveText(g, f.name(), x, h * 0.66f, 4 * pop, t, fade);
            text(g, "\u2605 THE LEGEND HAS ARRIVED \u2605", x, h * 0.66f + 42, 1.6f * pop, argb(fade, 0xFFFFFF));
        }
        bars(g, cinema);
    }

    private static void farewell(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight();
        Friend f = e.friends.get(0);
        float x = w / 2f, fade = clamp((4500 - t) / 600f), cinema = clamp(t / 400f) * fade;
        float up = clamp((t - 1500) / 2200f), y = h * 0.45f - up * up * h * 0.7f;
        cue(e, 0, true, "leave");
        cue(e, 1, t >= 1500, "jackpot");
        g.fill(0, 0, w, h, argb(0.55f * cinema, 0x0C0620));
        int beam = (int) (h * 0.16f * clamp((t - 700) / 600f));
        g.fill((int) x - beam, 0, (int) x + beam, h, argb(0.18f * fade, 0xFFF0B0));
        g.fill((int) x - beam / 2, 0, (int) x + beam / 2, h, argb(0.22f * fade, 0xFFFFFF));
        for (int i = 0; i < 50; i++) { // falling feathers
            float fall = (t * 0.00025f + i * 0.618f) % 1f;
            glow(g, (i * 0.7549f % 1f) * w + sin(t / 350.0 + i) * 16, fall * h, 7, argb(0.8f * cinema, 0xFFFFFF));
        }
        float size = h * 0.14f;
        wings(g, x, y, size, t * 2, fade * clamp(t / 500f));
        head(g, f, x, y, size, 0);
        crown(g, x, y - size * 0.55f - 3, (int) (size * 0.75f), fade);
        waveText(g, f.name(), x, h * 0.72f, 3, t, cinema);
        text(g, "UNTIL NEXT TIME...", x, h * 0.72f + 34, 1.4f, argb(cinema, 0xC8E0FF));
        bars(g, cinema);
    }

    private static void specialGift(GuiGraphics g, long t) { // extra flair on top of a payment
        int w = g.guiWidth(), h = g.guiHeight();
        explosion(g, w * 0.15f, h * 0.25f, t - 400, false);
        explosion(g, w * 0.85f, h * 0.25f, t - 900, false);
        crown(g, w / 2f, 22, 22, 1);
        waveText(g, "\u2605 SPECIAL FRIEND GIFT \u2605", w / 2f, 26, 1.4f, t, 1);
    }

    // ---- textured loot ----
    private static final String[] LOOT = {"star", "butterfly", "crystal", "flame", "shuriken", "sword", "skull", "star"};
    private static final int[] TIER_COLORS = {0xE8A070, 0xC8E0FF, 0xFFD040, 0x70F0FF};

    private static void sprite(GuiGraphics g, String name, float x, float y, float size, float angle, float alpha) {
        int tex = name.equals("phoenix") || name.equals("rune") || name.equals("portal") ? 256 : 64;
        image(g, name, tex, x, y, size, size, angle, argb(alpha, 0xFFFFFF));
    }

    private static String loot(int i, int tier) { // richer payments rain richer things
        return LOOT[i % Math.min(LOOT.length, tier * 2)];
    }

    private static void shower(GuiGraphics g, long t, int count, int tier, float alpha) {
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; i < count; i++) {
            float fall = t * (0.00025f + i % 5 * 0.00004f) - (i * 0.381966f % 1f);
            if (fall < 0) continue;
            float x = (i * 0.754877f % 1f) * w + sin(t / 350.0 + i) * 12;
            sprite(g, loot(i, tier), x, (fall % 1f) * (h + 40) - 20, 13 + i % 4 * 3, sin(t / 300.0 + i * 2) * 0.7f, alpha * 0.9f);
        }
    }

    private static void burst(GuiGraphics g, float x, float y, long t, int tier, float alpha) {
        for (int i = 0; i < tier * 25; i++) {
            float age = (t - i * 9) / 1000f;
            if (age < 0 || age > 2.5f) continue;
            float px = x + cos(i * 2.39996) * (30 + i % 9 * 22) * age;
            float py = y - (110 + i % 6 * 35) * age + 210 * age * age;
            sprite(g, loot(i, tier), px, py, 14 + i % 3 * 4, age * (i % 2 == 0 ? 5 : -5), alpha);
        }
    }

    private static void card(GuiGraphics g, float x, float y, float pop, float alpha, int tier, long t) {
        if (pop <= 0) return;
        int color = TIER_COLORS[tier - 1];
        glow(g, x, y, 300 * pop, argb(alpha * 0.45f, color));
        image(g, "card", 256, x, y, 250 * pop, 80 * pop, 0, argb(alpha, color));
        String badge = tier == 1 ? "star" : tier == 2 ? "crystal" : tier == 3 ? "flame" : "skull";
        float bob = sin(t / 220.0) * 4;
        sprite(g, badge, x - 138 * pop, y + bob, 44 * pop, sin(t / 400.0) * 0.2f, alpha);
        sprite(g, badge, x + 138 * pop, y - bob, 44 * pop, -sin(t / 400.0) * 0.2f, alpha);
        for (int i = 0; i < 14; i++) { // twinkles around the card
            float twinkle = Math.max(0, sin(t / 170.0 + i * 1.9));
            sprite(g, "sparkle", x + cos(i * 2.39996) * 150, y + sin(i * 2.39996) * 56, 16 * twinkle, t / 500f, alpha);
        }
    }

    private static void portal(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float x = w / 2f, y = h * 0.72f, fade = clamp((e.end - t) / 400f);
        cue(e, 0, true, "charge");
        cue(e, 1, t >= 1400, "boom");
        float size = h * (0.3f + tier * 0.04f) * back(t / 900f) * fade;
        image(g, "rune", 256, x, y, size * 1.8f, size * 1.8f, t / 900f, argb(fade, 0xC890FF));
        sprite(g, "portal", x, y, size, -t / 220f, fade);
        if (t < 1400) {
            inflow(g, x, y, size * 0.2f, t);
            return;
        }
        explosion(g, x, y, t - 1400, tier >= 3);
        burst(g, x, y, t - 1400, tier, fade);
        payText(g, e, x, h * 0.26f, t - 1400, fade);
    }

    private static void shatter(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float x = w / 2f, y = h * 0.68f, fade = clamp((e.end - t) / 400f), size = h * (0.28f + tier * 0.04f);
        cue(e, 0, true, "charge");
        cue(e, 1, t >= 1500, "boom");
        if (t < 1500) {
            float charge = t / 1500f, shake = sin(t / 18.0) * charge * charge * 6;
            glow(g, x, y, size * (1 + charge), argb(0.8f * charge, 0xB060FF));
            sprite(g, "crystal", x + shake, y, size * back(t / 500f), shake / 60f, 1);
            for (int i = 0; i < (int) (charge * 7); i++) bolt(g, x + sin(i * 4.0) * size * 0.3f, y - size * 0.2f, i + (int) (t / 90), 0.5f);
            return;
        }
        long after = t - 1500;
        float p = after / 1000f;
        explosion(g, x, y, after, true);
        for (int i = 0; i < 36; i++) { // shards fly everywhere
            float d = (90 + i * 37 % 220) * p;
            sprite(g, "crystal", x + cos(i * 2.39996) * d, y + sin(i * 2.39996) * d + 90 * p * p, 16 + i % 5 * 6, p * 7 + i, fade * clamp(1.8f - p));
        }
        burst(g, x, y, after, tier, fade);
        payText(g, e, x, h * 0.26f, after, fade);
    }

    private static void phoenix(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float fade = clamp((e.end - t) / 400f), rise = 1 - (float) Math.pow(1 - clamp(t / 1400f), 3);
        float x = w / 2f, y = h * 1.3f - h * 0.62f * rise + sin(t / 220.0) * 5, size = h * (0.42f + tier * 0.06f);
        cue(e, 0, true, "leave");
        cue(e, 1, t >= 1400, "boom");
        g.fill(0, 0, w, h, argb(0.3f * fade, 0x200600));
        for (int i = 0; i < 70; i++) { // embers
            float up = (t * 0.0005f + i * 0.618f) % 1f;
            sprite(g, "flame", (i * 0.7549f % 1f) * w + sin(t / 300.0 + i) * 10, h * (1 - up), 6 + i % 6 * 2, 0, fade * (1 - up));
        }
        for (int k = 14; k >= 1; k--) sprite(g, "flame", x + sin(t / 90.0 + k) * k, y + size * 0.3f + k * 9, 44 - k * 2.4f, 0, fade * (1 - k / 15f));
        float flap = 1 + sin(t / 130.0) * 0.14f;
        image(g, "phoenix", 256, x, y, size * flap, size, 0, argb(fade, 0xFFFFFF));
        if (t < 1400) return;
        explosion(g, x, y, t - 1400, false);
        burst(g, x, y, t - 1400, tier, fade);
        payText(g, e, x, h * 0.22f, t - 1400, fade);
    }

    private static void slash(GuiGraphics g, float x, float y, float angle, float length, long age) {
        if (age < 0 || age > 450) return;
        float reach = length * clamp(age / 120f), alpha = 1 - age / 450f;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate(angle);
        g.fill((int) -reach, -7, (int) reach, 7, argb(alpha * 0.35f, 0x40D0FF));
        g.fill((int) -reach, -2, (int) reach, 2, argb(alpha, 0xFFFFFF));
        g.pose().popMatrix();
    }

    private static void blades(GuiGraphics g, Effect e, long t) {
        int w = g.guiWidth(), h = g.guiHeight(), tier = Math.max(1, tier(e.amount));
        float x = w / 2f, y = h * 0.4f, fade = clamp((e.end - t) / 400f);
        cue(e, 0, true, "leave");
        cue(e, 1, t >= 500, "stop");
        cue(e, 2, t >= 900, "boom");
        g.fill(0, 0, w, h, argb(0.45f * fade, 0x020814));
        slash(g, x, y, 0.5f, w * 0.7f, t - 100);
        slash(g, x, y, -0.5f, w * 0.7f, t - 500);
        slash(g, x, y, 0, w * 0.7f, t - 900);
        if (t < 900) return;
        long after = t - 900;
        float land = back(after / 400f), size = h * (0.3f + tier * 0.03f);
        image(g, "rune", 256, x, y, size * 2.4f * land, size * 2.4f * land, -after / 1200f, argb(0.6f * fade, 0x60D0FF));
        sprite(g, "sword", x - w * 0.3f, y, size * land, sin(after / 300.0) * 0.08f, fade);
        sprite(g, "sword", x + w * 0.3f, y, size * land, -1.5708f - sin(after / 300.0) * 0.08f, fade);
        explosion(g, x, y, after, true);
        burst(g, x, y, after, tier, fade);
        payText(g, e, x, h * 0.3f, after, fade);
    }

    // ---- building blocks ----
    private static void blackHole(GuiGraphics g, float x, float y, float r, float spin) {
        if (r < 1) return;
        int cy = Math.max(0, Math.min(g.guiHeight(), (int) y));
        glow(g, x, y, r * 9, 0x907A3CFF);
        g.enableScissor(0, 0, g.guiWidth(), cy);
        image(g, "disc", 512, x, y, r * 6, r * 1.9f, spin, -1);
        g.disableScissor();
        image(g, "disc", 512, x, y, r * 3.2f, r * 3.2f, -spin * 0.6f, -1);
        image(g, "core", 512, x, y, r * 4, r * 4, 0, -1);
        g.enableScissor(0, cy, g.guiWidth(), g.guiHeight()); // front of the disc covers the core
        image(g, "disc", 512, x, y, r * 6, r * 1.9f, spin, -1);
        g.disableScissor();
    }

    private static void inflow(GuiGraphics g, float x, float y, float r, long t) {
        for (int i = 0; i < 90; i++) {
            float p = (t / 900f + i * 0.618f) % 1f;
            for (int k = 0; k < 7; k++) {
                float d = r * (6 - p * 4.8f) + k * r * 0.09f;
                double a = i * 2.39996 + p * 2.5 - k * 0.035;
                int px = (int) (x + cos(a) * d), py = (int) (y + sin(a) * d * 0.6f), s = k < 2 ? 2 : 1;
                g.fill(px, py, px + s, py + s, argb(p * (0.9f - k * 0.12f), i % 3 == 0 ? 0xFFB060 : 0xD8C0FF));
            }
        }
    }

    // shockwaves, sparks and one flash; t is the time since the blast
    private static void explosion(GuiGraphics g, float x, float y, long t, boolean flash) {
        if (t < 0 || t > 1800) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float p = t / 1800f, ease = 1 - (1 - p) * (1 - p) * (1 - p);
        for (int i = 0; i < 3; i++) {
            float q = (t - i * 140) / 900f;
            if (q <= 0 || q >= 1) continue;
            float size = (1 - (1 - q) * (1 - q) * (1 - q)) * w * (1.4f - i * 0.3f);
            image(g, "ring", 256, x, y, size, size, 0, argb(1 - q, i == 0 ? 0xFFFFFF : i == 1 ? 0xFFB050 : 0xA060FF));
        }
        for (int i = 0; i < 220; i++) {
            double a = i * 2.39996;
            float dist = (0.2f + (i * 0.754877f) % 1f * 0.6f) * w * ease;
            glow(g, x + cos(a) * dist, y + sin(a) * dist * 0.75f + p * p * h * 0.25f, (1 - p) * (i % 9 == 0 ? 24 : 10),
                    argb(1 - p, i % 3 == 0 ? 0xFFF4C8 : i % 3 == 1 ? 0xFF8A30 : 0xB070FF));
        }
        if (flash && Config.flashes && t < 500) g.fill(0, 0, w, h, argb(0.7f * (1 - t / 500f), 0xFFF0DC));
    }

    private static void coins(GuiGraphics g, float x, float y, long t, float drift, int count) {
        for (int i = 0; i < count; i++) {
            float age = (t - i * 18) / 1000f;
            if (age < 0) continue;
            float px = x + (cos(i * 2.39996) * (40 + i % 7 * 30) + drift) * age;
            float py = y - (100 + i % 5 * 45) * age + 240 * age * age;
            if (py > g.guiHeight()) continue;
            float flip = Math.max(0.15f, Math.abs(cos(age * 9 + i)));
            image(g, LOOT[i % 3], 64, px, py, 16 * flip, 16, 0, -1);
        }
    }

    private static void image(GuiGraphics g, String name, int tex, float x, float y, float w, float h, float angle, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / tex, h / tex);
        g.pose().rotate(angle);
        g.blit(RenderPipelines.GUI_TEXTURED, id("textures/" + name + ".png"), -tex / 2, -tex / 2, 0f, 0f,
                tex, tex, tex, tex, color);
        g.pose().popMatrix();
    }

    private static void glow(GuiGraphics g, float x, float y, float size, int color) {
        image(g, "glow", 128, x, y, size, size, 0, color);
    }

    private static void head(GuiGraphics g, Friend f, float x, float y, float size, float angle) {
        if (f.info() == null || size < 1) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().rotate(angle);
        g.pose().scale(size / 32f, size / 32f);
        PlayerFaceRenderer.draw(g, f.info().getSkin(), -16, -16, 32);
        g.pose().popMatrix();
    }

    private static void text(GuiGraphics g, String s, float x, float y, float scale, int color) {
        if (scale <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.drawCenteredString(Minecraft.getInstance().font, s, 0, 0, color);
        g.pose().popMatrix();
    }

    private static void cue(Effect e, int number, boolean due, String sound) {
        Minecraft mc = Minecraft.getInstance();
        if (!due || e.cues != number || mc.player == null) return;
        e.cues++;
        if (Config.sounds) mc.player.playSound(SoundEvent.createVariableRangeEvent(id(sound)), 0.9f, 1f);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("friendfx", path);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    private static float back(float p) { // ease with a little overshoot
        float q = clamp(p) - 1;
        return 1 + 2.7f * q * q * q + 1.7f * q * q;
    }

    private static int argb(float alpha, int rgb) {
        return ((int) (clamp(alpha) * 255) << 24) | rgb;
    }
}
