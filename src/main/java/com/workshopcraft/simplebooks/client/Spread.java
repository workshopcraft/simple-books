package com.workshopcraft.simplebooks.client;

import com.workshopcraft.simplebooks.SimpleBooks;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Draws one spread in spread units: 1600 x 1000 for the whole book, each page's content box 644 x 920.
 * Text scale 1 is the Minecraft font at 2 units per font pixel.
 */
public class Spread {
    public static final int W = 1600, H = 1000;
    static final int PX0 = 58, PX1 = 1542, PT = 40, PBOT = 960, SPINE = 800, FADE = 34, M = 32;
    public static final int L = PX0 + M, R = SPINE + FADE + M, CW = SPINE - FADE - M - L;
    private static final Map<String, String> DEFAULT_VARS = Map.ofEntries(Map.entry("ink", "#3f2a14"), Map.entry("soft", "#785c3c"),
            Map.entry("head", "#802c16"), Map.entry("link", "#284896"), Map.entry("rule", "#c4ac82"), Map.entry("page", "#f1e4c2"),
            Map.entry("arrow", "#5c3e22"), Map.entry("cover", "#60361a"), Map.entry("error", "#b01818"),
            Map.entry("edge", "#aa8c60"), Map.entry("cover_edge", "#3a200e"), Map.entry("badge", "$head"),
            Map.entry("badge_edge", "#c4785a"), Map.entry("badge_text", "#faeed2"), Map.entry("frame", "#5c4028"),
            Map.entry("frame_inner", "#1e1610"), Map.entry("placeholder", "#decea8"), Map.entry("placeholder_hatch", "#d4c298"),
            Map.entry("slot", "#8b8b8b"), Map.entry("slot_shadow", "#373737"), Map.entry("slot_light", "#ffffff"),
            Map.entry("mark", "#802c16"), Map.entry("mark_hover", "#a83a1e"), Map.entry("mark_line", "#e0b080"),
            Map.entry("tabs", "#802c16,#2c5a80,#3c6a2c,#8a6a1c,#5a2c70"), Map.entry("tab_text", "$page"), Map.entry("tab_edge", "$cover_edge"),
            Map.entry("button_tint", "#ffffff"),
            Map.entry("done", "#3c6a2c"), Map.entry("locked", "#9a8a70"), Map.entry("claim", "#802c16"),
            Map.entry("claim_hover", "#a83a1e"), Map.entry("closed", "#b4a07c"), Map.entry("line", "#decea8"),
            Map.entry("line_done", "#3c6a2c"), Map.entry("line_todo", "#b4a07c"), Map.entry("tree_done", "#e0e8c4"));
    public static final int TAB_ROOT = 1556, TAB_OUT = 34, TAB_MARGIN = 48;
    /** Real pixels per spread unit on screen, set by the book screen. */
    public static float renderScale = 1;

    /** A click target that turns to a spread, with a label for its tooltip. */
    public record Jump(int spread, Component label) {}

    public record Hit(float x0, float y0, float x1, float y1, Object target) {
        boolean contains(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    private final @Nullable Gfx g;
    private final Font font;
    private final Book book;
    private final Book.@Nullable Page page;
    private final int spreadNo;
    public final List<Hit> hits = new ArrayList<>();
    private final Map<String, Integer> cursors = new HashMap<>();
    private int stepNo;
    private boolean draw = true;
    private final List<String> runtimeErrors = new ArrayList<>();
    private final List<String> arrows = new ArrayList<>();
    private record Box(float x0, float y0, float x1, float y1, String what, boolean icon) {}
    private final List<Box> boxes = new ArrayList<>();
    private final net.minecraft.network.chat.@Nullable Style fontDesc;
    private final Flow.@Nullable Half half;
    private final boolean onRight;
    private final int pageNo;
    private final Map<String, Float> bottoms = new HashMap<>();
    private boolean contentsLeft;
    private final boolean[] body = new boolean[2], linked = new boolean[2];
    private final List<String> roomNotes = new ArrayList<>();
    private float roomLeft;

    public Spread(@Nullable Gfx g, Font font, Book book, Book.@Nullable Page page, int spreadNo) {
        this(g, font, book, page, spreadNo, null, false, 0);
    }

    /** One page of a flowing book: the half says which template side and where the steps start, onRight where it goes. */
    public Spread(@Nullable Gfx g, Font font, Book book, Book.@Nullable Page page, int spreadNo,
                  Flow.@Nullable Half half, boolean onRight, int pageNo) {
        this.g = g;
        this.font = font;
        this.book = book;
        this.page = page;
        this.spreadNo = spreadNo;
        this.half = half;
        this.onRight = onRight;
        this.pageNo = pageNo;
        String f = var("font");
        Identifier fid = f == null ? null : Identifier.tryParse(f);
        this.fontDesc = fid == null || fid.equals(SimpleBooks.mc("default")) ? null : Texts.font(fid);
    }

    /** A style value: the page's own style, then the book's, then the template's vars, then the defaults. */
    public @Nullable String var(String k) {
        if (page != null && page.json().has("style") && page.json().get("style").isJsonObject()) {
            JsonElement v = page.json().getAsJsonObject("style").get(k);
            if (v != null && v.isJsonPrimitive()) return v.getAsString();
        }
        String v = book.vars().get(k);
        if (v == null && page != null && page.template() != null) v = page.template().vars().get(k);
        return v != null ? v : DEFAULT_VARS.get(k);
    }

    Component styled(Component c) {
        return fontDesc == null ? c : c.copy().withStyle(st -> st.withFont(fontDesc.getFont()));
    }

    private int width(String s) {
        return fontDesc == null ? font.width(s) : font.width(styled(Component.literal(s)));
    }

    // ---------- colours and styles ----------

    int color(@Nullable String spec) {
        if (spec == null) return 0xFF000000;
        for (int i = 0; i < 8 && spec.startsWith("$"); i++) {
            String v = var(spec.substring(1));
            spec = v == null ? "#000000" : v;
        }
        try {
            return 0xFF000000 | Integer.parseInt(spec.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0xFFFF00FF;
        }
    }

    /** Shown-locked ink: $locked when it contrasts with the page, otherwise $soft, $ink, or white/black. */
    int gatedColor() {
        int page = color("$page");
        int locked = color("$locked");
        if (contrastRatio(locked, page) >= 4.0) return locked;
        int soft = color("$soft");
        if (contrastRatio(soft, page) >= 4.0) return soft;
        int ink = color("$ink");
        if (contrastRatio(ink, page) >= 4.0) return ink;
        return relativeLuma(page) < 0.5 ? 0xFFFFFFFF : 0xFF1A120C;
    }

    private static double relativeLuma(int argb) {
        double r = srgb(((argb >> 16) & 255) / 255.0);
        double g = srgb(((argb >> 8) & 255) / 255.0);
        double b = srgb((argb & 255) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double srgb(double u) {
        return u <= 0.04045 ? u / 12.92 : Math.pow((u + 0.055) / 1.055, 2.4);
    }

    private static double contrastRatio(int a, int b) {
        double l1 = relativeLuma(a), l2 = relativeLuma(b);
        double hi = Math.max(l1, l2), lo = Math.min(l1, l2);
        return (hi + 0.05) / (lo + 0.05);
    }

    private static int rgb(int r, int gr, int b) {
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    private JsonObject style(@Nullable String name) {
        if (name == null || page == null || page.template() == null) return new JsonObject();
        JsonObject s = page.template().styles().get(name);
        return s == null ? new JsonObject() : s;
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : def;
    }

    private static boolean flag(JsonObject o, String k) {
        return !o.has(k) || o.get(k).getAsBoolean();
    }

    private static float num(JsonObject o, String k, float def) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsFloat() : def;
    }

    /** Field lookup with "a|b" fallbacks. */
    static @Nullable JsonElement bound(JsonObject page, String bind) {
        for (String k : bind.split("\\|")) {
            JsonElement e = page.get(k.trim());
            if (e != null && !e.isJsonNull()) return e;
        }
        return null;
    }

    // ---------- primitives ----------

    void fill(float x0, float y0, float x1, float y1, int col) {
        if (!draw || g == null) return;
        g.push();
        g.translate(x0, y0);
        g.fill(0, 0, Math.round(x1 - x0), Math.round(y1 - y0), col);
        g.pop();
    }

    /**
     * Custom fonts like uniform have one glyph pixel per spread unit at scale 1, so a screen scale just
     * under 1 drops whole glyph rows. Those sizes snap up to exactly one real pixel per glyph pixel.
     */
    float fs(float sc) {
        float r = renderScale * sc;
        return fontDesc != null && r >= 0.8f && r < 1 ? 1 / renderScale : sc;
    }

    float textW(Component c, float sc) {
        return font.width(styled(c)) * 2 * fs(sc);
    }

    float textW(FormattedCharSequence c, float sc) {
        return font.width(c) * 2 * fs(sc);
    }

    void text(FormattedCharSequence s, float x, float y, float sc, int col) {
        if (draw && g == null) note(s, x, y, sc);
        if (!draw || g == null) return;
        g.push();
        g.translate(x, y);
        g.snapToScreenPixels();
        g.scale(2 * fs(sc), 2 * fs(sc));
        g.text(font, s, 0, 0, col, false);
        g.pop();
    }

    void text(Component c, float x, float y, float sc, int col) {
        text(styled(c).getVisualOrderText(), x, y, sc, col);
    }

    /** Validation only: remembers where text went so overlaps can be reported. */
    private void note(FormattedCharSequence s, float x, float y, float sc) {
        StringBuilder b = new StringBuilder();
        s.accept((i, st, cp) -> {
            b.appendCodePoint(cp);
            return true;
        });
        String t = b.toString().strip();
        if (t.isEmpty()) return;
        if (t.matches("[a-z0-9_]+(\\.[a-z0-9_]+){2,}")) runtimeErrors.add("untranslated text '" + t + "'");
        boxes.add(new Box(x, y, x + textW(s, sc), y + (font.lineHeight - 1) * 2 * fs(sc), t, false));
    }


    private void checkLayout() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (int i = 0; i < boxes.size(); i++) {
            Box a = boxes.get(i);
            if (!a.icon) {
                float lo = a.x0 < SPINE ? L : R;
                if (a.x0 < lo - 6 || a.x1 > lo + CW + 6) out.add("text '" + a.what + "' runs off the page");
            }
            for (int j = i + 1; j < boxes.size(); j++) {
                Box b = boxes.get(j);
                if (a.icon && b.icon) continue;
                if (Math.min(a.x1, b.x1) - Math.max(a.x0, b.x0) > 2 && Math.min(a.y1, b.y1) - Math.max(a.y0, b.y0) > 2)
                    out.add("'" + a.what + "' overlaps '" + b.what + "'");
            }
        }
        runtimeErrors.addAll(out);
    }

    private float widest(List<FormattedCharSequence> ls, float sc) {
        float m = 0;
        for (FormattedCharSequence l : ls) m = Math.max(m, textW(l, sc));
        return m;
    }

    private boolean wordTooWide(Component c, float maxw, float sc) {
        for (String w : c.getString().split(" ")) if (textW(Component.literal(w), sc) > maxw + 2) return true;
        return false;
    }

    /** Shrink a name until every word fits the column, down to 0.5. */
    private List<FormattedCharSequence> fitWrap(Component name, float nw, float[] scOut) {
        float sc = 1;
        List<FormattedCharSequence> ls = wrap(name, nw, sc);
        if (ls.size() > 2 || widest(ls, sc) > nw + 2 || wordTooWide(name, nw, sc)) {
            for (float cand : new float[]{0.8f, 0.7f, 0.6f, 0.5f}) {
                sc = cand;
                ls = wrap(name, nw, sc);
                int max = sc < 0.8f ? 3 : 2;
                if (ls.size() <= max && widest(ls, sc) <= nw + 2 && !wordTooWide(name, nw, sc)) break;
            }
        }
        scOut[0] = sc;
        return ls;
    }

    private void cut(Component c, int lines, int max) {
        if (draw && g == null && lines > max) runtimeErrors.add("'" + c.getString() + "' needs " + lines + " lines, only " + max + " shown");
    }

    void ctext(Component c, float cx, float y, float sc, int col) {
        text(c, cx - textW(c, sc) / 2, y, sc, col);
    }

    /** Word wrap that never splits a word, like the mockup renderer. */
    List<FormattedCharSequence> wrap(Component c, float maxw, float sc) {
        int max = Math.max(1, (int) (maxw / (2 * fs(sc))));
        List<FormattedCharSequence> out = new ArrayList<>();
        for (String para : c.getString().split("\n")) {
            String cur = "";
            for (String w : para.split(" ")) {
                String t = cur.isEmpty() ? w : cur + " " + w;
                if (width(t) - 1 <= max || cur.isEmpty()) cur = t;
                else {
                    addLine(out, cur, max);
                    cur = w;
                }
            }
            addLine(out, cur, max);
        }
        return out;
    }

    /** Wrapped paragraph; returns the height used. */
    float para(Component c, float x, float y, float maxw, float sc, int col, float lh, String align) {
        List<FormattedCharSequence> lines = wrap(c, maxw, sc);
        for (int i = 0; i < lines.size(); i++) {
            float lx = switch (align) {
                case "center" -> x + (maxw - textW(lines.get(i), sc)) / 2;
                case "right" -> x + maxw - textW(lines.get(i), sc);
                default -> x;
            };
            text(lines.get(i), lx, y + i * lh, sc, col);
        }
        return lines.size() * lh;
    }

    private void addLine(List<FormattedCharSequence> out, String line, int max) {
        if (width(line) - 1 <= max) out.add(styled(Component.literal(line)).getVisualOrderText());
        else if (line.indexOf(' ') >= 0) out.add(styled(Component.literal(line)).getVisualOrderText());
        else out.addAll(font.split(styled(Component.literal(line)), max));
    }

    void clip(float x0, float y0, float x1, float y1) {
        if (draw && g != null) g.enableScissor(Math.round(x0), Math.round(y0), Math.round(x1), Math.round(y1));
    }

    void unclip() {
        if (draw && g != null) g.disableScissor();
    }

    /** A click target for a page of this book: a Jump with a tooltip when the page is in it. */
    Object link(Identifier id, Component label) {
        int i = book.indexOf(id);
        return i < 0 ? id : new Jump(i, label);
    }

    void rule(float x0, float x1, float y) {
        fill(x0, y - 1, x1, y + 1, color("$rule"));
    }

    void arrow(float x, float y, float length, boolean down, float u, int col) {
        float head = 4 * u;
        if (!down) {
            fill(x, y - u, x + length - head, y + u, col);
            for (int i = 0; i < 4; i++) {
                float hx = x + length - head + i * u, h = (4 - i) * u;
                fill(hx, y - h, hx + u, y + h, col);
            }
        } else {
            fill(x - u, y, x + u, y + length - head, col);
            for (int i = 0; i < 4; i++) {
                float hy = y + length - head + i * u, h = (4 - i) * u;
                fill(x - h, hy, x + h, hy + u, col);
            }
        }
    }

    /** Thick line from (x0,y0) to (x1,y1) as a rotated fill; half is half-thickness. */
    void thickLine(float x0, float y0, float x1, float y1, float half, int col) {
        if (!draw || g == null) return;
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.5f) return;
        g.push();
        g.translate(x0, y0);
        g.rotate((float) Math.atan2(dy, dx));
        g.fill(0, Math.round(-half), Math.round(len), Math.round(half), col);
        g.pop();
    }

    /** Arrowhead at (x,y) pointing along angle radians, tip on the tip. */
    void arrowAlong(float x, float y, float angle, float u, int col) {
        if (!draw || g == null) return;
        g.push();
        g.translate(x, y);
        g.rotate(angle);
        for (int i = 0; i < 5; i++) {
            float a = -2 - 2 * i, b = 2 + 2 * i;
            g.fill(Math.round(-2 - 2 * i), Math.round(a), Math.round(-2 * i), Math.round(b), col);
        }
        g.pop();
    }

    void slot(float x, float y, float s) {
        float k = Math.max(1, s / 18);
        int dark = color("$slot_shadow"), light = color("$slot_light");
        fill(x, y, x + s, y + s, color("$slot"));
        fill(x, y, x + s, y + k, dark);
        fill(x, y, x + k, y + s, dark);
        fill(x, y + s - k, x + s, y + s, light);
        fill(x + s - k, y, x + s, y + s, light);
    }

    void item(ItemRef ref, float x, float y, float size) {
        ItemStack stack = ref.stack();
        if (g == null && draw) {
            if (stack.isEmpty()) runtimeErrors.add("nothing to show for " + String.join(" or ", ref.ids()));
            else boxes.add(new Box(x, y, x + size, y + size, ref.name().getString(), true));
        }
        if (stack.isEmpty()) {
            float h = size / 2;
            fill(x, y, x + h, y + h, rgb(248, 0, 248));
            fill(x + h, y, x + size, y + h, rgb(0, 0, 0));
            fill(x, y + h, x + h, y + size, rgb(0, 0, 0));
            fill(x + h, y + h, x + size, y + size, rgb(248, 0, 248));
            ctext(Component.literal("?"), x + h, y + h - 8, 1, 0xFFFFFFFF);
            hits.add(new Hit(x, y, x + size, y + size, ref.name().copy().append(" (missing)")));
            return;
        }
        if (draw && g != null) {
            g.push();
            g.translate(x, y);
            g.scale(size / 16f, size / 16f);
            g.item(stack, 0, 0);
            if (ref.count() > 1) g.itemDecorations(font, stack, 0, 0, String.valueOf(ref.count()));
            g.pop();
        }
        hits.add(new Hit(x, y, x + size, y + size, stack));
    }

    void slotItem(ItemRef ref, float x, float y, float s) {
        slot(x, y, s);
        float isz = s <= 36 ? s - 4 : s - 12;
        item(ref, x + (s - isz) / 2, y + (s - isz) / 2, isz);
    }

    void badge(float x, float y, int n) {
        fill(x, y, x + 26, y + 26, color("$badge"));
        int edge = color("$badge_edge");
        fill(x + 2, y + 2, x + 24, y + 3, edge);
        fill(x + 2, y + 23, x + 24, y + 24, edge);
        fill(x + 2, y + 2, x + 3, y + 24, edge);
        fill(x + 23, y + 2, x + 24, y + 24, edge);
        ctext(Component.literal(String.valueOf(n)), x + 13, y + 5, 1, color("$badge_text"));
    }

    void image(@Nullable String tex, float x, float y, float w, float h, @Nullable String label) {
        image(tex, x, y, w, h, label, true);
    }

    void image(@Nullable String tex, float x, float y, float w, float h, @Nullable String label, boolean frame) {
        int[] size = tex == null ? null : BookRegistry.imageSize(SimpleBooks.parse(tex));
        if (size == null) {
            placeholder(x, y, w, h, Texts.of(label != null ? label : tex == null ? "?" : "Missing image: " + tex));
            return;
        }
        if (frame) {
            fill(x - 4, y - 4, x + w + 4, y + h + 4, color("$frame"));
            fill(x - 2, y - 2, x + w + 2, y + h + 2, color("$frame_inner"));
        }
        float r = Math.max(w / size[0], h / size[1]);
        float uw = w / r / size[0], vh = h / r / size[1];
        float u0 = (1 - uw) / 2, v0 = (1 - vh) / 2;
        if (draw && g != null) {
            g.push();
            g.translate(x, y);
            g.scale(0.5f, 0.5f);
            g.blit(SimpleBooks.parse(tex), 0, 0, Math.round(w * 2), Math.round(h * 2), u0, u0 + uw, v0, v0 + vh);
            g.pop();
        }
    }

    void placeholder(float x, float y, float w, float h, Component label) {
        int bg = color("$placeholder");
        fill(x, y, x + w, y + h, color("$frame"));
        fill(x + 3, y + 3, x + w - 3, y + h - 3, bg);
        int hatch = color("$placeholder_hatch");
        for (float i = -h; i < w; i += 18)
            for (float t = Math.max(0, -i); t < Math.min(h, w - i); t += 2)
                if (i + t > 3 && i + t < w - 5 && t > 3 && t < h - 5) fill(x + i + t, y + t, x + i + t + 2, y + t + 2, hatch);
        List<FormattedCharSequence> ls = wrap(label, w - 20, 1);
        float ty = y + (h - ls.size() * 20) / 2;
        for (FormattedCharSequence ln : ls) {
            float tw = textW(ln, 1);
            fill(x + (w - tw) / 2 - 3, ty - 2, x + (w + tw) / 2 + 2, ty + 17, bg);
            text(ln, x + (w - tw) / 2, ty, 1, color("$soft"));
            ty += 20;
        }
    }

    // ---------- frame ----------

    public void frame() {
        int cover = color("$cover"), edge = color("$cover_edge");
        roundRect(22, 18, W - 22, H - 18, 14, edge);
        roundRect(26, 22, W - 26, H - 22, 10, cover);
        paperHalf(true);
        paperHalf(false);
        edges();
    }

    /** One page's paper: colour, optional texture, and the shading towards the spine. */
    public void paperHalf(boolean left) {
        int paper = color("$page");
        int x0 = left ? PX0 : SPINE, x1 = left ? SPINE : PX1;
        fill(x0, PT, x1, PBOT, paper);
        String tex = var("page_texture");
        Identifier texId = tex == null ? null : Identifier.tryParse(tex);
        int[] size = texId == null ? null : BookRegistry.imageSize(texId);
        if (size != null) {
            String tile = var("page_tile");
            paper(texId, x0, x1, tile == null ? 0 : Float.parseFloat(tile), size);
        }
        int pr = paper >> 16 & 255, pg = paper >> 8 & 255, pb = paper & 255;
        for (int off = 0; off <= FADE; off++) {
            double k = Math.pow(1 - off / (double) FADE, 2.2) * 0.28;
            int c = size != null ? (int) (k * 255) << 24 : rgb((int) (pr - k * pr), (int) (pg - k * pg), (int) (pb - k * pb));
            if (left) fill(SPINE - off, PT, SPINE - off + 1, PBOT, c);
            else fill(SPINE + off, PT, SPINE + off + 1, PBOT, c);
        }
    }

    public void edges() {
        int line = color("$edge");
        fill(PX0, PT, PX1, PT + 2, line);
        fill(PX0, PBOT - 2, PX1, PBOT, line);
        fill(PX0, PT, PX0 + 2, PBOT, line);
        fill(PX1 - 2, PT, PX1, PBOT, line);
    }

    /** Page texture over one page, stretched, or tiled when tw (tile width in spread units) is set. */
    private void paper(Identifier tex, int x0, int x1, float tw, int[] size) {
        if (!draw || g == null) return;
        if (tw <= 0) {
            g.blit(tex, x0, PT, x1, PBOT, 0, 1, 0, 1);
            return;
        }
        float th = tw * size[1] / size[0];
        for (float y = PT; y < PBOT; y += th)
            for (float x = x0; x < x1; x += tw) {
                float w = Math.min(tw, x1 - x), h = Math.min(th, PBOT - y);
                g.blit(tex, Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), 0, w / tw, 0, h / th);
            }
    }

    /** Optional quest/chapter backdrop from page json, drawn over the paper before slots. */
    private void pageBackground() {
        if (!draw || g == null || page == null || !page.json().has("background")) return;
        JsonElement raw = page.json().get("background");
        String tex;
        String mode = "stretch";
        float tile = 0;
        if (raw.isJsonPrimitive() && raw.getAsJsonPrimitive().isString()) {
            tex = raw.getAsString();
            mode = str(page.json(), "background_mode", "stretch");
            if (page.json().has("background_tile") && page.json().get("background_tile").isJsonPrimitive())
                tile = page.json().get("background_tile").getAsFloat();
        } else if (raw.isJsonObject()) {
            JsonObject o = raw.getAsJsonObject();
            tex = str(o, "texture", "");
            mode = str(o, "mode", "stretch");
            if (o.has("tile") && o.get("tile").isJsonPrimitive()) tile = o.get("tile").getAsFloat();
        } else return;
        if (tex.isEmpty()) return;
        Identifier id = Identifier.tryParse(tex);
        if (id == null) return;
        int[] size = BookRegistry.imageSize(id);
        if (size == null) return;
        float tw = mode.equals("tile") ? (tile > 0 ? tile : 64) : 0;
        if (half != null) {
            int x0 = onRight ? SPINE : PX0, x1 = onRight ? PX1 : SPINE;
            paper(id, x0, x1, tw, size);
        } else {
            paper(id, PX0, SPINE, tw, size);
            paper(id, SPINE, PX1, tw, size);
        }
    }

    // ---------- chapter tabs ----------

    /** Tabs on the fore edge, drawn before the frame so their roots sit under the cover. */
    public void tabs(List<Book.Tab> tabs, float mx, float my) {
        if (tabs.isEmpty()) return;
        String[] palette = String.valueOf(var("tabs")).split(",");
        int current = -1;
        for (int i = 0; i < tabs.size(); i++) if (tabs.get(i).spread() <= spreadNo) current = i;
        float top = PT + 20, avail = PBOT - 20 - top, gap = 8;
        float h = Math.min(150, (avail - gap * (tabs.size() - 1)) / tabs.size());
        int edge = color("$tab_edge"), ink = color("$tab_text");
        for (int i = 0; i < tabs.size(); i++) {
            Book.Tab t = tabs.get(i);
            float y = top + i * (h + gap);
            Component label = sectionLabel(book, t.section());
            boolean hover = mx >= W - 22 && mx < W - 22 + TAB_OUT + 10 && my >= y && my < y + h;
            float out = TAB_OUT + (i == current || hover ? 10 : 0), x1 = W - 22 + out;
            boolean shut = false;
            for (Book.Page p : book.pages()) if (p.section().equals(t.section()) && questLocked(p.json())) shut = true;
            if (UnlockClient.sectionGreyed(book, t.section())) shut = true;
            if (shut) label = Component.translatable("simplebooks.quest.chapter_tab_locked", label);
            int col = color(shut ? "$closed" : t.color() != null ? t.color() : palette[i % palette.length].trim());
            fill(TAB_ROOT, y + 2, x1 - 2, y + h - 2, edge);
            fill(TAB_ROOT, y, x1 - 4, y + 2, edge);
            fill(TAB_ROOT, y + h - 2, x1 - 4, y + h, edge);
            fill(x1 - 2, y + 4, x1, y + h - 4, edge);
            fill(TAB_ROOT, y + 2, x1 - 4, y + h - 2, col);
            fill(x1 - 4, y + 4, x1 - 2, y + h - 4, col);
            float cx = W - 22 + out / 2;
            if (t.icon() != null) {
                item(ItemRef.parse(t.icon()), cx - 14, y + h / 2 - 14, 28);
                if (shut) fill(cx - 14, y + h / 2 - 14, cx + 14, y + h / 2 + 14, col & 0xFFFFFF | 0xAA000000);
            }
            else if (draw && g != null) {
                String str = font.plainSubstrByWidth(label.getString(), (int) ((h - 16) / (2 * fs(1))));
                Component c = styled(Component.literal(str));
                g.push();
                g.translate(cx + 8, y + (h - textW(c, 1)) / 2);
                g.rotate((float) (Math.PI / 2));
                g.scale(2 * fs(1), 2 * fs(1));
                g.text(font, c, 0, 0, ink, false);
                g.pop();
            }
            hits.add(0, new Hit(W - 22, y, x1, y + h, new Jump(t.spread(), label)));
        }
    }

    static Component sectionLabel(Book book, String sec) {
        JsonObject so = book.section(sec);
        if (so.has("title")) return Texts.of(so.get("title").getAsString());
        String key = "book." + book.id().getNamespace() + "." + book.id().getPath().replace('/', '.') + ".section." + sec;
        if (com.workshopcraft.simplebooks.quest.QuestClientStore.lang.containsKey(key)
                || net.minecraft.locale.Language.getInstance().has(key))
            return Texts.of(key);
        return Component.literal(sec.isEmpty() ? "Other" : Character.toUpperCase(sec.charAt(0)) + sec.substring(1).replace('_', ' '));
    }

    void roundRect(float x0, float y0, float x1, float y1, float r, int col) {
        fill(x0, y0 + r, x1, y1 - r, col);
        for (int i = 0; i < r; i++) {
            float dx = (float) (r - Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            fill(x0 + dx, y0 + i, x1 - dx, y0 + i + 1, col);
            fill(x0 + dx, y1 - i - 1, x1 - dx, y1 - i, col);
        }
    }

    // ---------- page ----------

    /** What one spread shows: its page file, or in a flowing book the one or two files on its pages. */
    public static List<Spread> sheet(@Nullable Gfx g, Font font, Book b, int spread) {
        Flow f = b.flow();
        if (f == null) return List.of(new Spread(g, font, b, b.pages().isEmpty() ? null : b.pages().get(Math.min(spread, b.pages().size() - 1)), spread));
        List<Spread> out = new ArrayList<>();
        for (int side = 0; side < 2; side++) {
            Flow.Half h = f.half(spread * 2 + side);
            if (h != null) out.add(new Spread(g, font, b, h.page(), spread, h, side == 1, spread * 2 + side + 1));
        }
        if (out.isEmpty()) out.add(new Spread(g, font, b, null, spread));
        return out;
    }

    void measure() {
        content();
    }

    /** True when every step list and the contents ran out on this page. */
    boolean finished() {
        if (page == null || page.template() == null) return true;
        if (contentsLeft) return false;
        for (var e : page.template().slots().entrySet()) {
            JsonObject sl = e.getValue();
            if (!str(sl, "type", "").equals("step_rows") || !sl.has("bind")) continue;
            String bind = sl.get("bind").getAsString();
            JsonElement list = bound(page.json(), bind);
            int size = list != null && list.isJsonArray() ? list.getAsJsonArray().size() : 0;
            if (cursors.getOrDefault(bind, 0) < size) return false;
        }
        return true;
    }

    /** True when a drawn slot ran past the bottom of its box. */
    boolean overflows(String slot) {
        Float b = bottoms.get(slot);
        JsonObject sl = page == null || page.template() == null ? null : page.template().slots().get(slot);
        if (b == null || sl == null || !sl.has("box")) return false;
        JsonArray box = sl.getAsJsonArray("box");
        return b > PT + box.get(1).getAsFloat() + box.get(3).getAsFloat() + 4;
    }

        Map<String, Integer> cursorState() {
        return Map.copyOf(cursors);
    }

    int stepCount() {
        return stepNo;
    }

    private boolean inHalf(String name, JsonObject slot) {
        String type = str(slot, "type", "");
        if (type.equals("link_list")) return half.last();
        if (type.equals("arrow") && half.last()) return false;
        return name.startsWith(half.rightSide() ? "right." : "left.");
    }

    private int side(boolean left) {
        return half != null ? (onRight ? 1 : 0) : left ? 0 : 1;
    }

    /**
     * Validation of the page plan: pages with nothing but a heading or links, and steps that went over to
     * the next page while there was room for them above.
     */
    public List<String> pageChecks() {
        List<String> out = new ArrayList<>(roomNotes);
        if (page == null || page.broken()) return out;
        for (int sd = 0; sd < 2; sd++) {
            if (half != null && sd != (onRight ? 1 : 0)) continue;
            if (body[sd]) continue;
            int n = half != null ? pageNo : spreadNo * 2 + sd + 1;
            out.add("page " + n + (linked[sd] ? " has only links" : " is blank"));
        }
        return out;
    }

    /** Room left under the last step once a step list ran out on this page, 0 when it did not. */
    public float roomLeft() {
        return roomLeft;
    }

    /** Height of the first step of a page file, laid out across a full page. */
    public float firstStepHeight() {
        if (page == null || page.broken()) return 0;
        JsonElement list = page.json().get("steps");
        if (list == null || !list.isJsonArray()) return 0;
        for (JsonElement e : list.getAsJsonArray()) {
            if (!e.isJsonObject() || !UnlockClient.shown(e)) continue;
            JsonObject el = e.getAsJsonObject();
            String kind = str(el, "kind", "text");
            if (kind.equals("page_break")) continue;
            if (UnlockClient.greyed(el)) return Math.max(24, wrap(UnlockClient.hintOf(el), CW, 1).size() * 20);
            boolean d = draw;
            draw = false;
            float h = element(el, kind, L, PT + 100, CW, 92);
            draw = d;
            hits.clear();
            return h;
        }
        return 0;
    }

    public void content() {
        if (page == null) return;
        if (page.broken()) {
            if (half == null || half.part() == 0) errorPage(page.file(), page.errors());
            return;
        }
        pageBackground();
        // measure the unlocked layout so a shown-locked entry keeps the same page count
        if (UnlockClient.pageGreyed(book, page) && g != null) {
            if (half == null || half.part() == 0) lockedPage();
            else body[onRight ? 1 : 0] = true;
            return;
        }
        Template t = page.template();
        if (half != null) {
            cursors.putAll(half.cursors());
            stepNo = half.stepNo();
        } else stepNo = (int) num(page.json(), "first_step", 1) - 1;
        for (var e : t.slots().entrySet()) {
            if (half != null && !inHalf(e.getKey(), e.getValue())) continue;
            try {
                slot(e.getKey(), e.getValue());
            } catch (Exception ex) {
                runtimeErrors.add("slot " + e.getKey() + ": " + ex);
            }
        }
        try {
            drawnRecipes();
        } catch (Exception ex) {
            runtimeErrors.add("drawn_recipes: " + ex);
        }
        if (half == null || half.last()) for (var c : cursors.entrySet()) {
            if (c.getKey().startsWith("$")) continue;
            JsonElement list = bound(page.json(), c.getKey());
            int size = list != null && list.isJsonArray() ? list.getAsJsonArray().size() : 0;
            if (c.getValue() < size) runtimeErrors.add("/" + c.getKey() + ": " + (size - c.getValue()) + " item(s) did not fit on the spread");
        }
        if (g == null) checkLayout();
        if (!runtimeErrors.isEmpty()) {
            float y = PBOT - 40 - runtimeErrors.size() * 18;
            for (String err : runtimeErrors) {
                text(Component.literal(err), R, y, 1, color("$error"));
                y += 18;
            }
        }
    }

    public List<String> arrows() {
        return arrows;
    }

    public List<String> runtimeErrors() {
        return runtimeErrors;
    }

    private void slot(String name, JsonObject slot) {
        boolean left = name.startsWith("left.");
        JsonArray b = slot.getAsJsonArray("box");
        int sd = side(left);
        float x = (half != null ? onRight ? R : L : left ? L : R) + b.get(0).getAsFloat(), y = PT + b.get(1).getAsFloat(), w = b.get(2).getAsFloat(), h = b.get(3).getAsFloat();
        String type = slot.get("type").getAsString();
        JsonObject json = page.json();
        JsonElement val = slot.has("bind") && slot.get("bind").isJsonPrimitive() ? bound(json, slot.get("bind").getAsString()) : null;
        JsonObject st = style(str(slot, "style", null));
        int col = color(str(st, "color", "$ink"));
        float sc = num(st, "scale", 1);
        String align = str(st, "align", "left");
        switch (type) {
            case "title" -> {
                if (val == null) return;
                Component c = Texts.of(val.getAsString());
                JsonElement icon = slot.has("icon") ? bound(json, slot.get("icon").getAsString()) : null;
                float room = w - (icon != null ? 2 * (num(slot, "icon_size", 40) + 10) : 0), sc0 = sc;
                if (textW(c, sc) > room) sc = Math.max(sc * 0.6f, sc * room / textW(c, sc));
                float tw = textW(c, sc), cx = align.equals("center") ? x + w / 2 : x + tw / 2;
                text(c, cx - tw / 2, y + 9 * (sc0 - sc), sc, col);
                if (icon != null) {
                    ItemRef ref = ItemRef.parse(icon);
                    float isz = num(slot, "icon_size", 40);
                    item(ref, cx - tw / 2 - isz - 10, y - 6, isz);
                    item(ref, cx + tw / 2 + 10, y - 6, isz);
                }
            }
            case "subtitle", "text" -> {
                if (val == null) return;
                bottoms.put(name, y + para(Texts.of(val.getAsString()), x, y, w, sc, col, num(st, "line_height", 18 * sc), align));
                if (type.equals("text")) body[sd] = true;
            }
            case "rule" -> rule(x, x + w, y);
            case "quest_list", "task_list", "reward_list", "quest_buttons", "team_list", "quest_graph", "quest_info", "quest_lock", "quest_board", "board_info" -> {
                Float above = below(slot);
                if (above != null) {
                    float ny = above + num(slot, "gap", 14);
                    h += y - ny;
                    y = ny;
                }
                new QuestSlots(this, json).draw(name, type, slot, x, y, w, h);
                body[sd] = true;
            }
            case "arrow" -> arrow(x, y, w > 0 ? w : h, w == 0, num(slot, "unit", 3), color("$arrow"));
            case "page_number" -> ctext(Component.translatable("simplebooks.page", half != null ? pageNo : spreadNo * 2 + (left ? 1 : 2)), x + w / 2, y, 1, color("$soft"));
            case "need_list", "ingredient_list", "tool_list" -> {
                bottoms.put(name, needList(slot, x, y, w, h));
                body[sd] = true;
            }
            case "step_rows" -> {
                // start under the slot named in "below" when it drew something, like a need list of any length
                Float above = below(slot);
                if (above != null) {
                    float ny = above + num(slot, "gap", 14);
                    h += y - ny;
                    y = ny;
                }
                // stop above a link list on the same side when the page has links
                for (var o : page.template().slots().entrySet()) {
                    JsonObject os = o.getValue();
                    boolean here = half != null ? half.last() : o.getKey().startsWith(left ? "left." : "right.");
                    if (!here || !str(os, "type", "").equals("link_list")) continue;
                    JsonElement lv = os.has("bind") ? bound(json, os.get("bind").getAsString()) : null;
                    if (lv != null && lv.isJsonArray() && !lv.getAsJsonArray().isEmpty()) h = Math.min(h, PT + os.getAsJsonArray("box").get(1).getAsFloat() - 10 - y);
                }
                Float need = null;
                for (var o : bottoms.entrySet())
                    if (o.getKey().startsWith(left ? "left." : "right.") && o.getKey().endsWith(".need")) need = o.getValue();
                if (stepRows(slot, x, y, w, h, above == null && need != null ? y - need - 14 : 0)) {
                    body[sd] = true;
                    bottoms.put(name, stepsEnd);
                }
            }
            case "link_list" -> {
                if (val != null && val.isJsonArray() && !val.getAsJsonArray().isEmpty()) {
                    linkGrid(val.getAsJsonArray(), x, y, w, (int) num(slot, "columns", 4));
                    linked[sd] = true;
                }
            }
            case "image_box" -> {
                if (val != null) {
                    image(val.getAsString(), x, y, w, h, str(slot, "placeholder", null), flag(slot, "frame"));
                    body[sd] = true;
                }
            }
            case "item_icon" -> {
                if (val != null) {
                    slotItem(ItemRef.parse(val), x, y, Math.min(w, h));
                    body[sd] = true;
                }
            }
            case "contents" -> {
                contents(x, y, w, h, (int) num(slot, "columns", 1));
                body[sd] = true;
            }
            case "grid" -> {
                if (val != null && val.isJsonObject()) {
                    grid(val.getAsJsonObject(), x, y);
                    body[sd] = true;
                }
            }
            default -> {}
        }
    }

    // ---------- recipes drawn into page pictures ----------

    /**
     * Recipes that are part of a page picture get hover tooltips over the drawn cells and result,
     * and a title plus named ingredient list, because line art cannot tell similar items apart.
     */
    private void drawnRecipes() {
        JsonElement all = page.json().get("drawn_recipes");
        if (all == null || !all.isJsonArray()) return;
        for (JsonElement re : all.getAsJsonArray()) {
            JsonObject r = re.getAsJsonObject();
            boolean rl = "left".equals(str(r, "side", "right"));
            if (half != null && rl == half.rightSide()) continue;
            float ox = half != null ? onRight ? R : L : rl ? L : R;
            body[side(rl)] = true;
            java.util.LinkedHashMap<String, Integer> counts = new java.util.LinkedHashMap<>();
            Map<String, ItemRef> refs = new HashMap<>();
            if (r.has("grid")) {
                JsonObject gr = r.getAsJsonObject("grid");
                JsonObject key = r.getAsJsonObject("key");
                JsonArray at = gr.getAsJsonArray("at");
                float cell = num(gr, "cell", 36), gx = ox + at.get(0).getAsFloat(), gy = PT + at.get(1).getAsFloat();
                JsonArray pat = gr.getAsJsonArray("pattern");
                for (int row = 0; row < pat.size(); row++) {
                    String line = pat.get(row).getAsString();
                    for (int col = 0; col < line.length(); col++) {
                        String k = String.valueOf(line.charAt(col));
                        if (k.isBlank()) continue;
                        if (key == null || !key.has(k)) {
                            runtimeErrors.add("drawn recipe: no key for '" + k + "'");
                            continue;
                        }
                        ItemRef ref = refs.computeIfAbsent(k, kk -> ItemRef.parse(key.get(kk)));
                        counts.merge(k, 1, Integer::sum);
                        drawnHover(ref, gx + col * cell, gy + row * cell, cell, cell);
                    }
                }
            }
            if (r.has("ingredients")) {
                JsonArray in = r.getAsJsonArray("ingredients");
                for (int i = 0; i < in.size(); i++) {
                    ItemRef ref = ItemRef.parse(in.get(i));
                    refs.put("#" + i, ref);
                    counts.merge("#" + i, Math.max(1, ref.count()), Integer::sum);
                    if (in.get(i).isJsonObject() && in.get(i).getAsJsonObject().has("box")) drawnHover(ref, ox, in.get(i).getAsJsonObject().getAsJsonArray("box"));
                }
            }
            ItemRef result = r.has("result") ? ItemRef.parse(r.get("result")) : null;
            if (result != null && r.get("result").isJsonObject() && r.getAsJsonObject("result").has("box"))
                drawnHover(result, ox, r.getAsJsonObject("result").getAsJsonArray("box"));
            if (r.has("hover")) for (JsonElement he : r.getAsJsonArray("hover")) {
                JsonObject h = he.getAsJsonObject();
                drawnHover(ItemRef.parse(h.get("item")), ox, h.getAsJsonArray("box"));
            }
            JsonArray tb = r.getAsJsonArray("text");
            if (tb == null) continue;
            float tx = ox + tb.get(0).getAsFloat(), ty = PT + tb.get(1).getAsFloat(), tw = tb.size() > 2 ? tb.get(2).getAsFloat() : CW - tb.get(0).getAsFloat();
            Component title = r.has("title") ? Texts.of(r.get("title").getAsString()) : result != null ? result.name() : null;
            if (title != null && result != null && result.count() > 1) title = Component.translatable("simplebooks.makes", title, result.count());
            if (title != null) ty += para(title, tx, ty, tw, 1, color("$ink"), 18, "left");
            List<Component> parts = new ArrayList<>();
            for (var e : counts.entrySet()) parts.add(Component.translatable("simplebooks.count", e.getValue(), refs.get(e.getKey()).name()));
            if (parts.isEmpty()) continue;
            MutableComponent list = Component.empty();
            for (int i = 0; i < parts.size(); i++) list.append(i == 0 ? Component.empty() : Component.literal(", ")).append(parts.get(i));
            para(list, tx, ty, tw, 1, color("$soft"), 18, "left");
        }
    }

    private void drawnHover(ItemRef ref, float ox, JsonArray b) {
        drawnHover(ref, ox + b.get(0).getAsFloat(), PT + b.get(1).getAsFloat(), b.get(2).getAsFloat(), b.get(3).getAsFloat());
    }

    /** A hover area over part of a picture; validation also treats it as taken so text can't be laid over it. */
    private void drawnHover(ItemRef ref, float x, float y, float w, float h) {
        ItemStack st = ref.stack();
        if (g == null) {
            if (st.isEmpty()) runtimeErrors.add("nothing to show for " + String.join(" or ", ref.ids()));
            boxes.add(new Box(x, y, x + w, y + h, ref.name().getString(), true));
        }
        hits.add(new Hit(x, y, x + w, y + h, st.isEmpty() ? ref.name() : st));
    }

    // ---------- ingredient and tool lists ----------

    private float needList(JsonObject slot, float x, float y, float w, float h) {
        JsonObject json = page.json();
        String header = str(slot, "header", "simplebooks.need_header");
        text(Texts.of(header), x, y, 1, color("$ink"));
        float yy = y + 28;
        JsonArray groups = slot.has("groups") ? slot.getAsJsonArray("groups") : defaultGroups();
        int cols = (int) num(slot, "columns", 5);
        float colw = w / cols;
        for (JsonElement ge : groups) {
            JsonObject gr = ge.getAsJsonObject();
            JsonElement list = bound(json, str(gr, "bind", "ingredients"));
            if (list == null || !list.isJsonArray() || list.getAsJsonArray().isEmpty()) continue;
            text(Texts.of(str(gr, "header", "")), x, yy, 1, color("$head"));
            rule(x, x + w, yy + 18);
            JsonArray a = list.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) tile(ItemRef.parse(a.get(i)), x + (i % cols) * colw, yy + 26 + (i / cols) * 42, colw - 44);
            yy += 26 + ((a.size() + cols - 1) / cols) * 42 + 8;
        }
        JsonElement note = slot.has("note") ? bound(json, slot.get("note").getAsString()) : null;
        if (note != null) {
            yy -= 2;
            text(Texts.of(note.getAsString()), x, yy, 1, color("$soft"));
            yy += 24;
        }
        rule(x, x + w, yy);
        if (yy > y + h + 4) runtimeErrors.add("need list is " + Math.round(yy - y - h) + " taller than its box");
        return yy;
    }

    private static JsonArray defaultGroups() {
        JsonArray a = new JsonArray();
        for (String[] g : new String[][]{{"ingredients", "simplebooks.ingredients"}, {"tools", "simplebooks.tools"}}) {
            JsonObject o = new JsonObject();
            o.addProperty("bind", g[0]);
            o.addProperty("header", g[1]);
            a.add(o);
        }
        return a;
    }

    private void tile(ItemRef ref, float x, float y, float nameW) {
        slotItem(ref, x, y, 36);
        float nw = Math.max(nameW, 40);
        float[] scHold = {1};
        List<FormattedCharSequence> ls = fitWrap(ref.name(), nw, scHold);
        float sc = scHold[0];
        int max = sc < 1 ? 3 : 2, n = Math.min(max, ls.size());
        cut(ref.name(), ls.size(), max);
        float lh = 17 * sc, ty = y + 18 - n * lh / 2 + (n == 1 ? 1 : 0);
        for (int j = 0; j < n; j++) text(ls.get(j), x + 42, ty + j * lh, sc, color("$ink"));
    }

    // ---------- steps ----------

    /** Lays steps out from the cursor; spare is room above the box that a step could have used. Returns true when any were placed. */
    private float stepsEnd;

    /** Bottom of the lowest drawn slot named in "below", one name or a list. */
    private @Nullable Float below(JsonObject slot) {
        if (!slot.has("below")) return null;
        JsonElement b = slot.get("below");
        Float out = null;
        for (JsonElement e : b.isJsonArray() ? b.getAsJsonArray() : List.of(b)) {
            Float v = bottoms.get(e.getAsString());
            if (v != null && (out == null || v > out)) out = v;
        }
        return out;
    }

    private boolean stepRows(JsonObject slot, float x, float y, float w, float h, float spare) {
        String bind = slot.get("bind").getAsString();
        JsonElement list = bound(page.json(), bind);
        if (list == null || !list.isJsonArray()) return false;
        JsonArray a = list.getAsJsonArray();
        int i = cursors.getOrDefault(bind, 0);
        float rowH = num(slot, "row_height", 92), yy = y, bottom = y + h;
        int stop = balanceStop(slot, a, i, x, y, w, h, rowH);
        float prevBadge = -1;
        JsonObject prev = null;
        boolean placed = false;
        while (i < a.size()) {
            JsonObject el = a.get(i).getAsJsonObject();
            if (!UnlockClient.shown(el)) {
                i++;
                continue;
            }
            if (UnlockClient.greyed(el)) {
                Component hint = UnlockClient.hintOf(el);
                List<FormattedCharSequence> ls = wrap(hint, w - 24, 1);
                float eh = Math.max(24, ls.size() * 20);
                if (placed && yy + eh > bottom + 8) break;
                int gc = gatedColor();
                if (draw) {
                    lockIcon(x, yy + 2, 14, gc);
                    for (int j = 0; j < ls.size(); j++) text(ls.get(j), x + 22, yy + j * 20, 1, gc);
                }
                yy += eh + 8;
                i++;
                placed = true;
                prevBadge = -1;
                prev = null;
                continue;
            }
            String kind = str(el, "kind", "text");
            if (kind.equals("page_break")) {
                i++;
                if (placed) break;
                continue;
            }
            if (placed && i >= stop) break;
            boolean numbered = isStep(kind) && flag(el, "number");
            draw = false;
            int saveNo = stepNo;
            int hitCount = hits.size();
            float eh = element(el, kind, x, yy, w, rowH);
            stepNo = saveNo;
            while (hits.size() > hitCount) hits.remove(hits.size() - 1);
            draw = true;
            boolean apart = placed && el.has("join") && !el.get("join").getAsBoolean();
            boolean joined = el.has("join") ? el.get("join").getAsBoolean() : follows(prev, el);
            float gap = apart ? 16 : 0;
            if (placed && yy + gap + eh > bottom + 8) {
                if (g == null && spare > 0 && spare + bottom + 8 - yy - gap >= eh)
                    roomNotes.add("step " + (stepNo + 1) + " goes over to the next page while there is room for it under the list above");
                break;
            }
            if (apart) {
                rule(x + 40, x + w - 40, yy + 4);
                yy += gap;
                prevBadge = -1;
            }
            if (g == null && numbered && prevBadge >= 0) arrows.add((joined ? "kept " : "none ") + stepTitle(prev).getString() + " / " + stepTitle(el).getString());
            if (numbered && prevBadge >= 0 && joined) arrow(x + 13, prevBadge + 32, yy - prevBadge - 36, true, 2, color("$arrow"));
            element(el, kind, x, yy, w, rowH);
            prevBadge = numbered ? yy : -1;
            prev = numbered ? el : null;
            yy += eh;
            placed = true;
            i++;
        }
        if (i >= a.size()) roomLeft = Math.max(0, bottom - yy);
        stepsEnd = yy;
        cursors.put(bind, i);
        return placed;
    }

    /**
     * Steps template with "balance": when every step fits on the left page, split them evenly by height
     * over both pages instead of leaving the right page blank. Returns the index to stop at, or MAX_VALUE.
     */
    private int balanceStop(JsonObject slot, JsonArray a, int start, float x, float y, float w, float h, float rowH) {
        if (half != null || start != 0 || !slot.has("balance") || !slot.get("balance").getAsBoolean()) return Integer.MAX_VALUE;
        JsonObject right = null;
        String bind = slot.get("bind").getAsString();
        for (var o : page.template().slots().entrySet()) {
            JsonObject os = o.getValue();
            if (o.getKey().startsWith("right.") && str(os, "type", "").equals("step_rows") && os.has("bind") && os.get("bind").getAsString().equals(bind)) right = os;
        }
        if (right == null) return Integer.MAX_VALUE;
        List<Integer> idx = new ArrayList<>();
        List<Float> hs = new ArrayList<>();
        List<Float> gaps = new ArrayList<>();
        boolean d = draw;
        int saveNo = stepNo, hc = hits.size();
        draw = false;
        for (int k = 0; k < a.size(); k++) {
            if (!a.get(k).isJsonObject()) { draw = d; return Integer.MAX_VALUE; }
            JsonObject el = a.get(k).getAsJsonObject();
            if (!UnlockClient.shown(el)) continue;
            if (str(el, "kind", "text").equals("page_break")) { draw = d; stepNo = saveNo; return Integer.MAX_VALUE; }
            float eh;
            if (UnlockClient.greyed(el)) eh = Math.max(24, wrap(UnlockClient.hintOf(el), w - 24, 1).size() * 20) + 8;
            else eh = element(el, str(el, "kind", "text"), x, y, w, rowH);
            boolean apart = !idx.isEmpty() && el.has("join") && !el.get("join").getAsBoolean();
            gaps.add(apart ? 16f : 0f);
            idx.add(k);
            hs.add(eh);
            stepNo = saveNo;
        }
        draw = d;
        stepNo = saveNo;
        while (hits.size() > hc) hits.remove(hits.size() - 1);
        int n = idx.size();
        if (n < 2) return Integer.MAX_VALUE;
        float total = 0;
        for (int k = 0; k < n; k++) total += gaps.get(k) + hs.get(k);
        if (total > h + 8) return Integer.MAX_VALUE;
        float rh = right.getAsJsonArray("box").get(3).getAsFloat();
        float ry = PT + right.getAsJsonArray("box").get(1).getAsFloat();
        for (var o : page.template().slots().entrySet()) {
            JsonObject os = o.getValue();
            if (!o.getKey().startsWith("right.") || !str(os, "type", "").equals("link_list")) continue;
            JsonElement lv = os.has("bind") ? bound(page.json(), os.get("bind").getAsString()) : null;
            if (lv != null && lv.isJsonArray() && !lv.getAsJsonArray().isEmpty()) rh = Math.min(rh, PT + os.getAsJsonArray("box").get(1).getAsFloat() - 10 - ry);
        }
        int best = -1;
        float bestDiff = Float.MAX_VALUE;
        for (int k = 1; k < n; k++) {
            float lh = 0;
            for (int j = 0; j < k; j++) lh += gaps.get(j) + hs.get(j);
            float rr = 0;
            for (int j = k; j < n; j++) rr += (j == k ? 0 : gaps.get(j)) + hs.get(j);
            if (lh > h + 8 || rr > rh + 8) continue;
            float diff = Math.abs(lh - rr);
            if (diff < bestDiff) { bestDiff = diff; best = k; }
        }
        return best < 0 ? Integer.MAX_VALUE : idx.get(best);
    }

    /** A step only gets an arrow from the one above when it uses what that step made. */
    private static boolean follows(@Nullable JsonObject prev, JsonObject el) {
        if (prev == null) return false;
        java.util.Set<net.minecraft.world.item.Item> made = new java.util.HashSet<>();
        if (prev.has("output")) made.addAll(refItems(prev.get("output")));
        else if (prev.has("cells") && !prev.getAsJsonArray("cells").isEmpty()) {
            JsonArray c = prev.getAsJsonArray("cells");
            made.addAll(refItems(c.get(c.size() - 1)));
        }
        if (made.isEmpty()) return false;
        java.util.Set<net.minecraft.world.item.Item> used = new java.util.HashSet<>();
        for (String k : new String[] {"inputs", "cells"})
            if (el.has(k) && el.get(k).isJsonArray()) used.addAll(refItems(el.get(k)));
        if (el.has("on")) used.addAll(refItems(el.get("on")));
        if (el.has("key") && el.get("key").isJsonObject())
            for (var e : el.getAsJsonObject("key").entrySet()) used.addAll(refItems(e.getValue()));
        used.retainAll(made);
        return !used.isEmpty();
    }

    private static java.util.Set<net.minecraft.world.item.Item> refItems(JsonElement e) {
        java.util.Set<net.minecraft.world.item.Item> out = new java.util.HashSet<>();
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> out.addAll(refItems(x)));
        else if (e.isJsonPrimitive() || e.isJsonObject()) out.addAll(ItemRef.parse(e).items());
        return out;
    }

    private static boolean isStep(String kind) {
        return switch (kind) {
            case "craft_shapeless", "craft_shaped", "process", "assembly", "sequence" -> true;
            default -> false;
        };
    }

    private float element(JsonObject el, String kind, float x, float y, float w, float rowH) {
        return switch (kind) {
            case "craft_shapeless", "craft_shaped", "process" -> rowStep(el, kind, x, y, w, rowH);
            case "assembly", "sequence" -> wideStep(el, kind, x, y, w);
            case "links" -> {
                float hh = 0;
                if (el.has("header")) {
                    text(Texts.of(el.get("header").getAsString()), x, y, 1, color("$head"));
                    hh = 24;
                }
                yield hh + linkGrid(el.getAsJsonArray("links"), x, y + hh, w, (int) num(el, "columns", 4)) + 8;
            }
            case "image" -> {
                float iw = el.has("size") ? el.getAsJsonArray("size").get(0).getAsFloat() : w;
                float ih = el.has("size") ? el.getAsJsonArray("size").get(1).getAsFloat() : w * 0.625f;
                image(str(el, "image", null), x + (w - iw) / 2, y + 4, iw, ih, str(el, "placeholder", null), flag(el, "frame"));
                yield ih + 16;
            }
            case "arrow" -> {
                arrow(x + w / 2, y, 26, true, 3, color("$arrow"));
                yield 34;
            }
            default -> {
                JsonObject st = style(str(el, "style", "note"));
                float sc = num(st, "scale", 1);
                float th = 0;
                if (el.has("title")) {
                    List<FormattedCharSequence> tl = wrap(stepTitle(el), w, 1);
                    for (int j = 0; j < tl.size(); j++) text(tl.get(j), x, y + j * 18, 1, color("$head"));
                    th = tl.size() * 18 + 4;
                }
                String body = str(el, "text", "");
                float bh = body.isEmpty() && th > 0 ? 0 : para(Texts.of(body), x, y + th, w, sc, color(str(st, "color", "$soft")), 17, str(st, "align", "left"));
                yield th + bh + 12;
            }
        };
    }

    private Component stepTitle(JsonObject el) {
        if (el.has("title")) return Texts.of(el.get("title").getAsString());
        if (el.has("output")) return ItemRef.parse(el.get("output")).name();
        return Component.empty();
    }

    private void stepImage(JsonObject el, float x, float y, float w, float h) {
        if (el.has("image")) image(el.get("image").getAsString(), x, y, w, h, str(el, "placeholder", null), flag(el, "frame"));
        else if (el.has("placeholder")) placeholder(x, y, w, h, Texts.of(el.get("placeholder").getAsString()));
    }

    private float rowStep(JsonObject el, String kind, float x, float y, float w, float rowH) {
        List<Object> cells = new ArrayList<>();
        if (kind.equals("craft_shaped")) {
            cells.add(el.has("pattern") ? el : null);
        } else {
            JsonArray in = el.has("inputs") ? el.getAsJsonArray("inputs") : new JsonArray();
            for (int i = 0; i < in.size(); i++) {
                if (i > 0) cells.add("+");
                cells.add(ItemRef.parse(in.get(i)));
            }
            if (el.has("appliance")) {
                if (!cells.isEmpty()) cells.add(Component.translatable("simplebooks.in"));
                cells.add(ItemRef.parse(el.get("appliance")));
            }
            if (el.has("on")) {
                cells.add(Component.translatable("simplebooks.on"));
                cells.add(ItemRef.parse(el.get("on")));
            }
        }
        if (el.has("output")) {
            cells.add(">");
            cells.add(ItemRef.parse(el.get("output")));
        }
        boolean pic = el.has("image") || el.has("placeholder");
        float[] sz = size(el, 104, 76);
        float iw = pic ? sz[0] + 8 : 0;
        float label = num(el, "label_width", 209);
        // a flowing book narrows the label column before it lets the result drop onto a second row
        if (book.flows() && !el.has("label_width")) label = fitLabel(cells, x, y + 2, x + w - iw);
        boolean numbered = flag(el, "number");
        if (numbered) badge(x, y, ++stepNo);
        float tx = numbered ? x + 34 : x;
        List<FormattedCharSequence> title = wrap(stepTitle(el), label - 6 - (tx - x), 1);
        for (int j = 0; j < title.size(); j++) text(title.get(j), tx, y + 5 + j * 18, 1, color("$head"));
        String noteKey = switch (kind) {
            case "craft_shapeless" -> "simplebooks.shapeless";
            case "craft_shaped" -> "simplebooks.shaped";
            default -> null;
        };
        String note = str(el, "note", noteKey);
        float bottom = Math.max(y + 26, y + 8 + title.size() * 18), noteY = y + 12 + title.size() * 18;
        if (note != null) bottom = Math.max(bottom, noteY + para(Texts.of(note), tx, noteY, label - (tx - x), 1, color("$soft"), 17, "left"));
        if (pic) {
            stepImage(el, x + w - sz[0], y + 2, sz[0], sz[1]);
            bottom = Math.max(bottom, y + 2 + sz[1]);
        }
        bottom = Math.max(bottom, chain(x + label, y + 2, cells, x + w - iw));
        return Math.max(rowH, bottom - y + 10);
    }

    private int chainRows;

    /** The widest label column, down to 130, that keeps a step's icons on one row. */
    private float fitLabel(List<Object> cells, float x, float y, float maxX) {
        boolean d = draw;
        int hc = hits.size();
        draw = false;
        float out = 209;
        for (float lb : new float[]{209, 190, 170, 150, 130}) {
            chainRows = 0;
            chain(x + lb, y, cells, maxX);
            if (chainRows == 0) {
                out = lb;
                break;
            }
        }
        draw = d;
        while (hits.size() > hc) hits.remove(hits.size() - 1);
        return out;
    }

    private static float[] size(JsonObject el, float w, float h) {
        if (!el.has("image_size")) return new float[]{w, h};
        JsonArray a = el.getAsJsonArray("image_size");
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat()};
    }

    /** Icons joined by symbols, wrapping onto another row when the page is too narrow; returns the bottom edge. */
    private float chain(float x, float y, List<Object> cells, float maxX) {
        final float size = 36, gap = 8;
        List<Object> cs = new ArrayList<>();
        for (Object c : cells) if (c != null) cs.add(c);
        List<List<FormattedCharSequence>> labels = new ArrayList<>();
        float[] widths = new float[cs.size()];
        float word = 0;
        for (Object c : cs) if (c instanceof ItemRef ref) for (String wd : ref.name().getString().split(" ")) word = Math.max(word, textW(Component.literal(wd), 1));
        for (float lw0 : new float[]{100, 84, 68, 56, 84}) {
            float lw = Math.max(lw0, word);
            labels.clear();
            float total = -gap;
            for (int i = 0; i < cs.size(); i++) {
                Object c = cs.get(i);
                List<FormattedCharSequence> ls = c instanceof ItemRef ref ? wrap(ref.name(), lw, 1) : List.of();
                labels.add(ls);
                float cw = size;
                for (FormattedCharSequence ln : ls) cw = Math.max(cw, textW(ln, 1) - 2);
                if (c instanceof String s) cw = s.equals(">") ? 30 : Math.max(16, textW(Component.literal(s), 1));
                else if (c instanceof Component comp) cw = textW(comp, 1);
                else if (c instanceof JsonObject) cw = 3 * size;
                widths[i] = cw;
                total += cw + gap;
            }
            if (x + total <= maxX) break;
        }
        float cx = x, rowY = y, bottom = y + size;
        boolean wide = false;
        for (int i = 0; i < cs.size(); i++) {
            Object c = cs.get(i);
            float need = widths[i];
            if (!(c instanceof ItemRef) && !(c instanceof JsonObject) && i + 1 < cs.size()) need += gap + widths[i + 1];
            if (cx > x && cx + need > maxX) {
                chainRows++;
                cx = x;
                rowY = bottom + 10;
                bottom = rowY + size;
            }
            float cw = widths[i];
            if (c instanceof String s && s.equals(">")) {
                arrow(cx, rowY + size / 2, 30, false, 2, color("$arrow"));
            } else if (c instanceof String s) {
                ctext(Component.literal(s), cx + cw / 2, rowY + size / 2 - 8, 1, color("$soft"));
            } else if (c instanceof Component comp) {
                text(comp, cx, rowY + size / 2 - 8, 1, color("$soft"));
            } else if (c instanceof JsonObject shaped) {
                bottom = Math.max(bottom, grid(shaped, cx, rowY));
            } else if (c instanceof ItemRef ref) {
                slotItem(ref, cx + (cw - size) / 2, rowY, size);
                List<FormattedCharSequence> ls = labels.get(i);
                for (int j = 0; j < ls.size(); j++) text(ls.get(j), cx + cw / 2 - (textW(ls.get(j), 1) - 2) / 2, rowY + size + 4 + j * 17, 1, color("$ink"));
                bottom = Math.max(bottom, rowY + size + 4 + ls.size() * 17);
            }
            cx += cw + gap;
            wide |= cx - gap > maxX + 8;
        }
        if (draw && wide) runtimeErrors.add("step " + stepNo + ": row is wider than the page");
        return bottom;
    }

    private float grid(JsonObject shaped, float x, float y) {
        JsonArray pattern = shaped.getAsJsonArray("pattern");
        JsonObject key = shaped.has("key") ? shaped.getAsJsonObject("key") : new JsonObject();
        for (int r = 0; r < 3; r++) {
            String row = r < pattern.size() ? pattern.get(r).getAsString() : "";
            for (int c = 0; c < 3; c++) {
                slot(x + c * 36, y + r * 36, 36);
                String k = c < row.length() ? String.valueOf(row.charAt(c)) : " ";
                if (key.has(k)) {
                    ItemRef ref = ItemRef.parse(key.get(k));
                    item(ref, x + c * 36 + 2, y + r * 36 + 2, 32);
                }
            }
        }
        return y + 108;
    }

    private float wideStep(JsonObject el, String kind, float x, float y, float w) {
        boolean numbered = flag(el, "number");
        if (numbered) badge(x, y, ++stepNo);
        float tx = numbered ? x + 34 : x;
        text(stepTitle(el), tx, y + 5, 1, color("$head"));
        boolean textFirst = el.has("text_first") ? el.get("text_first").getAsBoolean() : kind.equals("assembly");
        float[] sz = size(el, kind.equals("assembly") ? 168 : 230, kind.equals("assembly") ? 94 : 112);
        boolean img = el.has("image") || el.has("placeholder");
        if (img) stepImage(el, x + w - sz[0], y + (textFirst ? 2 : 8), sz[0], sz[1]);
        Component body = el.has("text") ? Texts.of(el.get("text").getAsString()) : null;
        List<ItemRef> cells = new ArrayList<>();
        String cellKey = el.has("cells") ? "cells" : "inputs";
        if (el.has(cellKey)) el.getAsJsonArray(cellKey).forEach(c -> cells.add(ItemRef.parse(c)));
        if (!el.has("cells") && el.has("output")) cells.add(ItemRef.parse(el.get("output")));
        float yy;
        if (textFirst) {
            float ph = body == null ? 0 : para(body, tx, y + 32, w - (img ? sz[0] + 50 : (tx - x)), 1, color("$ink"), 18, "left");
            yy = y + Math.max(32 + ph, img ? sz[1] + 2 : 26) + 20;
            yy = bigCells(cells, tx, yy, w - (tx - x)) + 15;
        } else {
            float avail = w - (tx - x) - (img ? sz[0] + 16 : 0);
            yy = bigCells(cells, tx, y + 38, avail);
            if (img) yy = Math.max(yy, y + 8 + sz[1]);
            yy += 14;
            if (body != null) yy += para(body, tx, yy, w - (tx - x), 1, color("$ink"), 17, "left") + 14;
        }
        return yy - y;
    }

    private float bigCells(List<ItemRef> in, float x, float y, float avail) {
        if (in.isEmpty()) return y;
        final float size = 52;
        boolean mix = "result".equals(in.get(in.size() - 1).note());
        List<ItemRef> cells = new ArrayList<>();
        for (ItemRef r : in) {
            ItemRef p = cells.isEmpty() ? null : cells.get(cells.size() - 1);
            // the same ingredient twice in a mix shows once with a count
            if (mix && p != null && p.note() == null && r.note() == null && p.ids().equals(r.ids()) && Objects.equals(p.label(), r.label()))
                cells.set(cells.size() - 1, new ItemRef(p.ids(), p.label(), Math.max(1, p.count()) + Math.max(1, r.count()), null));
            else cells.add(r);
        }
        float step = cells.size() > 1 ? Math.min(avail - size, 148 * (cells.size() - 1)) / (cells.size() - 1) : 0;
        float bottom = y + size, lw0 = cells.size() > 1 ? Math.max(52, Math.min(130, step - 16)) : 130, sc = 1;
        float lastRight = -1e9f;
        for (int i = 0; i < cells.size(); i++) {
            float lw = widest(wrap(cells.get(i).name(), lw0, 1), 1), cx = x + i * step, left = cx < SPINE ? L : R;
            float lx = Math.max(left, Math.min(left + CW - lw, cx + size / 2 - lw / 2));
            if (lw > step - 8 || lx < lastRight + 6 || wordTooWide(cells.get(i).name(), lw0, 1)) sc = 0.8f;
            lastRight = lx + lw;
        }
        for (int i = 0; i < cells.size(); i++) {
            ItemRef ref = cells.get(i);
            float cx = x + i * step;
            slotItem(ref, cx, y, size);
            List<FormattedCharSequence> ls = wrap(ref.name(), lw0, sc);
            float ty = y + size + 4;
            float left = cx < SPINE ? L : R;
            for (FormattedCharSequence ln : ls) {
                float lw = textW(ln, sc);
                text(ln, Math.max(left, Math.min(left + CW - lw, cx + size / 2 - lw / 2)), ty, sc, color("$ink"));
                ty += 17 * sc;
            }
            if (ref.note() != null) {
                Component nt = Texts.of(ref.note());
                float nw = textW(nt, sc);
                text(nt, Math.max(left, Math.min(left + CW - nw, cx + size / 2 - nw / 2)), ty, sc, color("$soft"));
                ty += 17 * sc;
            }
            bottom = Math.max(bottom, ty);
            if (i < cells.size() - 1) {
                float g0 = cx + size, g1 = cx + step, len = Math.min(42, g1 - g0 - 12);
                if (mix && i < cells.size() - 2) ctext(Component.literal("+"), (g0 + g1) / 2, y + size / 2 - 8, 1, color("$soft"));
                else arrow((g0 + g1) / 2 - len / 2, y + size / 2, len, false, 3, color("$arrow"));
            }
        }
        return bottom;
    }

    private float linkGrid(JsonArray all, float x, float y, float w, int cols) {
        JsonArray links = new JsonArray();
        for (JsonElement e : all) {
            if (!UnlockClient.shown(e)) continue;
            JsonObject l = e.getAsJsonObject();
            Identifier to = l.has("page") ? BookRegistry.resolveLink(book, l.get("page").getAsString()) : null;
            if (to != null && (book.hidden().contains(to) || UnlockClient.pageHidden(book, to))) continue;
            links.add(e);
        }
        float tc = w / cols;
        int rows = 0;
        for (int i = 0; i < links.size(); i++) {
            JsonObject l = links.get(i).getAsJsonObject();
            int c = i % cols, r = i / cols;
            rows = r + 1;
            float lx = x + c * tc, ly = y + r * 42;
            boolean hasIcon = l.has("item") || l.has("items");
            ItemRef ref = hasIcon ? ItemRef.parse(l) : null;
            if (ref != null) slotItem(ref, lx, ly, 36);
            Component label = l.has("label") ? Texts.of(l.get("label").getAsString()) : ref != null ? ref.name() : Component.literal("?");
            float tx = ref != null ? lx + 42 : lx;
            float lw = tc - (tx - lx) - 4;
            float[] scHold = {1};
            List<FormattedCharSequence> ls = fitWrap(label, lw, scHold);
            float sc = scHold[0];
            int max = sc < 1 ? 3 : 2, n = Math.min(max, ls.size());
            cut(label, ls.size(), max);
            float lh = 17 * sc, yy = ly + 18 - n * lh / 2 + 1;
            Identifier target = l.has("page") ? BookRegistry.resolveLink(book, l.get("page").getAsString()) : null;
            int col = UnlockClient.greyed(l) || (target != null && UnlockClient.pageGreyed(book, target)) ? gatedColor() : color("$link");
            for (int j = 0; j < n; j++) {
                float tw = textW(ls.get(j), sc), ty = yy + j * lh;
                text(ls.get(j), tx, ty, sc, col);
                fill(tx, ty + 16 * sc, tx + tw - 2, ty + 16 * sc + 2 * sc, col);
                if (target != null) hits.add(new Hit(tx, ty - 2, tx + tw, ty + 16 * sc + 2, target));
            }
            if (target != null && ref != null) hits.add(new Hit(lx, ly, lx + 36, ly + 36, target));
        }
        return rows * 42;
    }

    // ---------- contents ----------

    /** Quest chapter pages set locked to true; gated pages use show or hide. */
    private static boolean questLocked(JsonObject o) {
        if (o == null || !o.has("locked")) return false;
        JsonElement e = o.get("locked");
        return e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() && e.getAsBoolean();
    }

    private static String contentTitle(Book.Page p) {
        if (p.json().has("contents_title")) return p.json().get("contents_title").getAsString();
        return p.json().has("title") ? p.json().get("title").getAsString() : p.id().getPath();
    }

    /** "done/total" for a quest chapter's list page, or null. */
    private static @Nullable String progress(Book.Page p) {
        if (!p.json().has("chapter") || questLocked(p.json())) return null;
        int[] dt = QuestBook.progress(p.json().get("chapter").getAsString());
        return dt == null ? null : dt[0] + "/" + dt[1];
    }

    private Component contentNum(Book.Page p) {
        String pr = progress(p);
        String n = String.valueOf(book.pageNumber(p.id()));
        if (questLocked(p.json())) return Component.translatable("simplebooks.quest.chapter_locked").append("   " + n);
        return Component.literal(pr == null ? n : pr + "   " + n);
    }

    private int contentLines(Book.Page p, float colW) {
        String t = contentTitle(p);
        Component num = contentNum(p);
        return Math.min(2, wrap(Texts.of(t), colW - 24 - textW(num, 1) - 12, 1).size());
    }

    private void contents(float x, float y, float w, float h, int cols) {
        List<Object> rows = new ArrayList<>();
        String last = null;
        List<Book.Page> order = new ArrayList<>(book.pages());
        if (book.flow() != null) order.sort(java.util.Comparator.comparingInt(p -> book.pageNumber(p.id())));
        for (Book.Page p : order) {
            String sec = p.json().has("section") ? p.json().get("section").getAsString() : "";
            if (sec.equals("contents")) continue;
            if (p.json().has("contents") && !p.json().get("contents").getAsBoolean()) continue;
            if (!sec.equals(last)) {
                rows.add(sec);
                last = sec;
            }
            rows.add(p);
        }
        int i = cursors.getOrDefault("$contents", 0);
        float colW = w / cols;
        for (int c = 0; c < cols && i < rows.size(); c++) {
            float cx = x + c * colW, yy = y;
            while (i < rows.size()) {
                Object r = rows.get(i);
                float rh = r instanceof String ? (yy == y ? 26 : 34) : 20 * contentLines((Book.Page) r, colW);
                if (yy + rh > y + h) break;
                if (r instanceof String sec) {
                    if (yy > y) yy += 8;
                    Component label = sectionLabel(book, sec);
                    text(label, cx, yy, 1, color("$head"));
                    rule(cx, cx + colW - 16, yy + 19);
                    yy += 26;
                } else {
                    Book.Page p = (Book.Page) r;
                    boolean gated = UnlockClient.pageGreyed(book, p);
                    Component label = Texts.of(contentTitle(p));
                    Component num = contentNum(p);
                    float nw = textW(num, 1), indent = gated ? 26 : 8, maxw = colW - 16 - indent - nw;
                    List<FormattedCharSequence> ls = wrap(label, maxw - 12, 1);
                    cut(label, ls.size(), 2);
                    int col = p.broken() ? color("$error") : (gated || questLocked(p.json()) ? gatedColor() : color("$link"));
                    if (gated) lockIcon(cx + 8, yy + 2, 14, col);
                    int n = Math.min(2, ls.size());
                    for (int j = 0; j < n; j++) {
                        float tw = Math.min(textW(ls.get(j), 1), maxw);
                        float lx = cx + indent + (j > 0 ? 12 : 0);
                        text(ls.get(j), lx, yy + j * 20, 1, col);
                        fill(lx, yy + j * 20 + 16, lx + tw - 2, yy + j * 20 + 18, col);
                    }
                    String pr = progress(p);
                    if (pr != null) {
                        String[] d = pr.split("/");
                        Component pc = Component.literal(pr + "   ");
                        text(pc, cx + colW - 16 - nw, yy + (n - 1) * 20, 1, color(d[0].equals(d[1]) ? "$done" : "$soft"));
                        Component pn = Component.literal(String.valueOf(book.pageNumber(p.id())));
                        text(pn, cx + colW - 16 - textW(pn, 1), yy + (n - 1) * 20, 1, color("$soft"));
                    } else text(num, cx + colW - 16 - nw, yy + (n - 1) * 20, 1, color("$soft"));
                    hits.add(new Hit(cx, yy - 2, cx + colW - 16, yy + n * 20 - 2, p.id()));
                    yy += 20 * n;
                }
                i++;
            }
        }
        cursors.put("$contents", i);
        contentsLeft = i < rows.size();
    }

    private void lockedPage() {
        float x = half != null && onRight ? R : L;
        int col = gatedColor();
        Component title = page.json().has("title") ? Texts.of(page.json().get("title").getAsString()) : Component.empty();
        if (!title.getString().isEmpty()) text(title, x, PT + 20, 1.4f, col);
        float cx = x + CW / 2f, cy = PT + 280;
        lockIcon(cx - 28, cy, 56, col);
        Component hint = UnlockClient.hint(book, page);
        List<FormattedCharSequence> ls = wrap(hint, CW - 40, 1);
        float yy = cy + 72;
        for (FormattedCharSequence ln : ls) {
            float tw = textW(ln, 1);
            text(ln, x + (CW - tw) / 2, yy, 1, col);
            yy += 20;
        }
        if (half == null) {
            body[0] = true;
            body[1] = true;
        } else {
            body[onRight ? 1 : 0] = true;
        }
    }

    private void lockIcon(float x, float y, float s, int col) {
        float sh = Math.max(2, s * 0.12f);
        fill(x + s * 0.22f, y, x + s * 0.22f + sh, y + s * 0.45f, col);
        fill(x + s * 0.78f - sh, y, x + s * 0.78f, y + s * 0.45f, col);
        fill(x + s * 0.22f, y, x + s * 0.78f, y + sh, col);
        fill(x, y + s * 0.38f, x + s, y + s, col);
        int hole = color("$page");
        fill(x + s * 0.42f, y + s * 0.55f, x + s * 0.58f, y + s * 0.82f, hole);
    }

    // ---------- errors ----------

    public void errorPage(String file, List<String> errors) {
        int red = color("$error");
        float[] xs = {L, R};
        int idx = 0;
        for (int p = 0; p < 2; p++) {
            float x = xs[p], y = PT + 20, x1 = x + CW, y1 = PBOT - 60;
            fill(x - 8, y - 8, x1 + 8, y - 4, red);
            fill(x - 8, y1 + 4, x1 + 8, y1 + 8, red);
            fill(x - 8, y - 8, x - 4, y1 + 8, red);
            fill(x1 + 4, y - 8, x1 + 8, y1 + 8, red);
            float yy = y + 8;
            if (p == 0) {
                text(Component.translatable("simplebooks.error.title"), x + 8, yy, 1.5f, red);
                yy += 34;
                yy += para(Component.literal(file), x + 8, yy, CW - 16, 1, color("$soft"), 17, "left") + 12;
            }
            while (idx < errors.size()) {
                List<FormattedCharSequence> ls = wrap(Component.literal("- " + errors.get(idx)), CW - 16, 1);
                if (yy + ls.size() * 17 > y1 - 8) break;
                for (FormattedCharSequence ln : ls) {
                    text(ln, x + 8, yy, 1, color("$ink"));
                    yy += 17;
                }
                yy += 6;
                idx++;
            }
        }
    }
}
