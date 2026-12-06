package sculk.of.ixra.client.entity;

import com.google.gson.*;
import java.util.*;

/** Compiled GeckoLib 4.7 animation channels; evaluation does not allocate or parse JSON. */
public final class LegacyGeoAnimation {
    private LegacyGeoAnimation() { }
    public interface Value { double at(double seconds); }

    public static Value expression(JsonElement element) {
        if (element == null || element.isJsonNull()) return time -> 0D;
        if (element.getAsJsonPrimitive().isNumber()) { final double value = element.getAsDouble(); return time -> value; }
        return new Parser(element.getAsString()).parse();
    }

    public static final class Channel {
        private final Frame[] frames;
        private final double fallback;
        public final double length;
        public final boolean present;
        public Channel(JsonElement data, double fallback) {
            this.fallback = fallback; present = data != null && !data.isJsonNull();
            List<Frame> result = new ArrayList<>();
            if (present) {
                if (!data.isJsonObject() || data.getAsJsonObject().has("vector") || data.getAsJsonObject().has("pre") || data.getAsJsonObject().has("post"))
                    result.add(new Frame(0D, data));
                else for (Map.Entry<String, JsonElement> frame : data.getAsJsonObject().entrySet())
                    try { result.add(new Frame(Double.parseDouble(frame.getKey()), frame.getValue())); }
                    catch (NumberFormatException ignored) { }
            }
            result.sort(Comparator.comparingDouble(frame -> frame.time));
            frames = result.toArray(new Frame[0]); length = frames.length == 0 ? 0D : frames[frames.length - 1].time;
        }
        public void sample(double time, double[] output) {
            if (frames.length == 0) { Arrays.fill(output, fallback); return; }
            if (time <= frames[0].time) { frames[0].sample(time, output); return; }
            for (int i = 1; i < frames.length; i++) {
                Frame right = frames[i];
                if (time > right.time) continue;
                Frame left = frames[i - 1]; double t = (time - left.time) / (right.time - left.time);
                for (int axis = 0; axis < 3; axis++) {
                    double a = left.values[axis].at(time), b = right.values[axis].at(time);
                    if ("catmullrom".equals(right.easing)) {
                        double before = frames[Math.max(0, i - 2)].values[axis].at(time), after = frames[Math.min(frames.length - 1, i + 1)].values[axis].at(time);
                        output[axis] = .5D * (2*a + (-before+b)*t + (2*before-5*a+4*b-after)*t*t + (-before+3*a-3*b+after)*t*t*t);
                    } else output[axis] = a + (b - a) * t;
                }
                return;
            }
            frames[frames.length - 1].sample(time, output);
        }
    }
    private static final class Frame {
        final double time;
        final Value[] values = new Value[3];
        final String easing;
        Frame(double time, JsonElement data) {
            this.time = time;
            // GeckoLib 4.7's Bedrock adapter extracts pre first, otherwise post;
            // lerp_mode on that wrapper is not an easing on the resulting frame.
            boolean bedrock = data.isJsonObject() && !data.getAsJsonObject().has("vector")
                    && (data.getAsJsonObject().has("pre") || data.getAsJsonObject().has("post"));
            easing = !bedrock && data.isJsonObject() && data.getAsJsonObject().has("easing")
                    ? data.getAsJsonObject().get("easing").getAsString().toLowerCase(Locale.ROOT) : "linear";
            JsonElement vector = unwrap(data);
            for (int axis = 0; axis < 3; axis++) values[axis] = expression(vector.isJsonArray() ? vector.getAsJsonArray().get(axis) : vector);
        }
        void sample(double time, double[] output) { for (int axis = 0; axis < 3; axis++) output[axis] = values[axis].at(time); }
    }
    private static JsonElement unwrap(JsonElement data) {
        while (data.isJsonObject()) {
            JsonObject object = data.getAsJsonObject();
            if (object.has("vector")) data = object.get("vector");
            else if (object.has("pre")) data = object.get("pre");
            else if (object.has("post")) data = object.get("post");
            else throw new IllegalArgumentException("Invalid animation vector " + data);
        }
        return data;
    }
    /** The source assets use arithmetic, anim_time and degree-based sine/cosine. */
    private static final class Parser {
        final String source; int at;
        Parser(String source) { this.source = source.toLowerCase(Locale.ROOT).replaceAll("\\s+", ""); }
        Value parse() { Value value = sum(); if (at != source.length()) throw new IllegalArgumentException("Unexpected Molang suffix: " + source.substring(at)); return value; }
        Value sum() {
            Value value = product();
            while (at < source.length() && (source.charAt(at) == '+' || source.charAt(at) == '-')) {
                char op = source.charAt(at++); Value left = value, right = product();
                value = op == '+' ? time -> left.at(time) + right.at(time) : time -> left.at(time) - right.at(time);
            }
            return value;
        }
        Value product() {
            Value value = atom();
            while (at < source.length() && (source.charAt(at) == '*' || source.charAt(at) == '/')) {
                char op = source.charAt(at++); Value left = value, right = atom();
                value = op == '*' ? time -> left.at(time) * right.at(time) : time -> left.at(time) / right.at(time);
            }
            return value;
        }
        Value atom() {
            if (at >= source.length()) throw new IllegalArgumentException("Incomplete Molang: " + source);
            char c = source.charAt(at);
            if (c == '+' || c == '-') { at++; Value value = atom(); return c == '-' ? time -> -value.at(time) : value; }
            if (source.startsWith("query.anim_time", at)) { at += 15; return time -> time; }
            if (source.startsWith("q.anim_time", at)) { at += 11; return time -> time; }
            if (source.startsWith("math.sin(", at) || source.startsWith("math.cos(", at)) {
                boolean sin = source.charAt(at + 5) == 's'; at += 9; Value value = sum(); close();
                return sin ? time -> Math.sin(Math.toRadians(value.at(time))) : time -> Math.cos(Math.toRadians(value.at(time)));
            }
            if (c == '(') { at++; Value value = sum(); close(); return value; }
            int start = at;
            while (at < source.length() && (Character.isDigit(source.charAt(at)) || source.charAt(at) == '.' || source.charAt(at) == 'e'
                    || (source.charAt(at) == '-' || source.charAt(at) == '+') && at > start && source.charAt(at - 1) == 'e')) at++;
            if (at == start) throw new IllegalArgumentException("Unsupported Molang expression: " + source);
            final double value = Double.parseDouble(source.substring(start, at)); return time -> value;
        }
        void close() { if (at >= source.length() || source.charAt(at++) != ')') throw new IllegalArgumentException("Unclosed Molang expression: " + source); }
    }
}
