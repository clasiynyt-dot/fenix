package dev.spring.rpm;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Finds what an item really looks like in a pack. A flat item is its texture; a 3D one is drawn
 * here from the model, because its texture alone is just a sheet of unfolded faces.
 */
final class PackModel {
    interface Files {
        /** Contents of a file of the pack, or null. */
        byte[] get(String path);
    }

    private static final int SIZE = 64;

    static byte[] picture(Files pack, String item) {
        try {
            String model = null;
            byte[] definition = pack.get("assets/minecraft/items/" + item + ".json");
            if (definition != null) model = firstModel(JsonParser.parseString(text(definition)));
            if (model == null) model = "item/" + item;

            // walk up the parents inside the pack, the child's values win
            Map<String, String> textures = new HashMap<>();
            JsonArray elements = null;
            JsonArray view = null;
            for (int depth = 0; depth < 8 && model != null; depth++) {
                byte[] bytes = pack.get(path("models", model, ".json"));
                if (bytes == null) break;
                JsonObject json = JsonParser.parseString(text(bytes)).getAsJsonObject();
                if (json.has("textures")) {
                    for (var t : json.getAsJsonObject("textures").entrySet()) {
                        if (t.getValue().isJsonPrimitive()) textures.putIfAbsent(t.getKey(), t.getValue().getAsString());
                    }
                }
                if (elements == null && json.has("elements")) elements = json.getAsJsonArray("elements");
                if (view == null && json.has("display")) {
                    JsonObject gui = json.getAsJsonObject("display").getAsJsonObject("gui");
                    if (gui != null && gui.has("rotation")) view = gui.getAsJsonArray("rotation");
                }
                model = json.has("parent") ? json.get("parent").getAsString() : null;
            }
            if (elements != null) {
                byte[] drawn = draw(pack, elements, textures, view);
                if (drawn != null) return drawn;
            }
            String layer = resolve(textures, "#layer0");
            if (layer != null) {
                byte[] flat = pack.get(path("textures", layer, ".png"));
                if (flat != null) return flat;
            }
            return pack.get("assets/minecraft/textures/item/" + item + ".png");
        } catch (RuntimeException | IOException e) {
            return pack.get("assets/minecraft/textures/item/" + item + ".png");
        }
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8).replace("\uFEFF", "");
    }

    private static String path(String folder, String id, String end) {
        int colon = id.indexOf(':');
        String space = colon < 0 ? "minecraft" : id.substring(0, colon);
        return "assets/" + space + "/" + folder + "/" + id.substring(colon + 1) + end;
    }

    private static String firstModel(JsonElement element) {
        if (element.isJsonObject()) {
            JsonElement model = element.getAsJsonObject().get("model");
            if (model != null && model.isJsonPrimitive()) return model.getAsString();
            for (var entry : element.getAsJsonObject().entrySet()) {
                String found = firstModel(entry.getValue());
                if (found != null) return found;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement part : element.getAsJsonArray()) {
                String found = firstModel(part);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String resolve(Map<String, String> textures, String name) {
        for (int i = 0; i < 8 && name != null && name.startsWith("#"); i++) name = textures.get(name.substring(1));
        return name != null && name.startsWith("#") ? null : name;
    }

    // corners of each face as seen from outside: top left, top right, bottom right, bottom left (0 = from, 1 = to)
    private static final Map<String, int[][]> FACES = Map.of(
            "north", new int[][] {{1, 1, 0}, {0, 1, 0}, {0, 0, 0}, {1, 0, 0}},
            "south", new int[][] {{0, 1, 1}, {1, 1, 1}, {1, 0, 1}, {0, 0, 1}},
            "west", new int[][] {{0, 1, 0}, {0, 1, 1}, {0, 0, 1}, {0, 0, 0}},
            "east", new int[][] {{1, 1, 1}, {1, 1, 0}, {1, 0, 0}, {1, 0, 1}},
            "up", new int[][] {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
            "down", new int[][] {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}});

    private record Face(double[][] corners, double[][] uv, BufferedImage texture, float shade) {}

    private static double[] rotate(double[] p, int axis, double degrees) {
        double a = Math.toRadians(degrees), sin = Math.sin(a), cos = Math.cos(a);
        int i = (axis + 1) % 3, j = (axis + 2) % 3;
        double[] r = p.clone();
        r[i] = p[i] * cos - p[j] * sin;
        r[j] = p[i] * sin + p[j] * cos;
        return r;
    }

    private static double[] numbers(JsonElement element) {
        JsonArray array = element.getAsJsonArray();
        double[] result = new double[array.size()];
        for (int i = 0; i < result.length; i++) result[i] = array.get(i).getAsDouble();
        return result;
    }

    private static byte[] draw(Files pack, JsonArray elements, Map<String, String> textures, JsonArray view)
            throws IOException {
        double[] turn = view == null ? new double[] {0, 0, 0} : numbers(view);
        Map<String, BufferedImage> loaded = new HashMap<>();
        java.util.List<Face> faces = new java.util.ArrayList<>();
        double minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
        for (JsonElement raw : elements) {
            JsonObject element = raw.getAsJsonObject();
            double[] from = numbers(element.get("from")), to = numbers(element.get("to"));
            JsonObject spin = element.has("rotation") ? element.getAsJsonObject("rotation") : null;
            for (var entry : element.getAsJsonObject("faces").entrySet()) {
                int[][] shape = FACES.get(entry.getKey());
                JsonObject face = entry.getValue().getAsJsonObject();
                String name = face.has("texture") ? face.get("texture").getAsString() : null;
                if (name != null && !name.startsWith("#")) name = "#" + name;
                String id = resolve(textures, name);
                if (shape == null || id == null) continue;
                if (!loaded.containsKey(id)) {
                    byte[] bytes = pack.get(path("textures", id, ".png"));
                    loaded.put(id, bytes == null ? null : ImageIO.read(new ByteArrayInputStream(bytes)));
                }
                BufferedImage texture = loaded.get(id);
                if (texture == null) continue;
                double[][] corners = new double[4][];
                for (int c = 0; c < 4; c++) {
                    double[] p = new double[3];
                    for (int k = 0; k < 3; k++) p[k] = shape[c][k] == 0 ? from[k] : to[k];
                    if (spin != null && spin.has("axis") && spin.has("angle")) {
                        double[] origin = spin.has("origin") ? numbers(spin.get("origin")) : new double[] {8, 8, 8};
                        for (int k = 0; k < 3; k++) p[k] -= origin[k];
                        p = rotate(p, spin.get("axis").getAsString().charAt(0) - 'x', spin.get("angle").getAsDouble());
                        for (int k = 0; k < 3; k++) p[k] += origin[k];
                    }
                    for (int k = 0; k < 3; k++) p[k] -= 8;
                    p = rotate(rotate(rotate(p, 2, turn[2]), 1, turn[1]), 0, turn[0]);
                    corners[c] = p;
                    minX = Math.min(minX, p[0]);
                    maxX = Math.max(maxX, p[0]);
                    minY = Math.min(minY, p[1]);
                    maxY = Math.max(maxY, p[1]);
                }
                double[] r = face.has("uv") ? numbers(face.get("uv")) : new double[] {0, 0, 16, 16};
                double[][] uv = {{r[0], r[1]}, {r[2], r[1]}, {r[2], r[3]}, {r[0], r[3]}};
                int quarter = face.has("rotation") ? face.get("rotation").getAsInt() / 90 : 0;
                double[][] turned = new double[4][];
                for (int c = 0; c < 4; c++) turned[c] = uv[Math.floorMod(c - quarter, 4)];
                float shade = switch (entry.getKey()) {
                    case "up" -> 1f;
                    case "north", "south" -> 0.9f;
                    case "down" -> 0.65f;
                    default -> 0.78f;
                };
                faces.add(new Face(corners, turned, texture, shade));
            }
        }
        if (faces.isEmpty()) return null;

        double scale = (SIZE - 2) / Math.max(1e-6, Math.max(maxX - minX, maxY - minY));
        double cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        double[] depth = new double[SIZE * SIZE];
        Arrays.fill(depth, -1e18);
        for (Face face : faces) {
            double[][] s = new double[4][];
            for (int c = 0; c < 4; c++) {
                double[] p = face.corners()[c];
                s[c] = new double[] {SIZE / 2.0 + (p[0] - cx) * scale, SIZE / 2.0 - (p[1] - cy) * scale, p[2]};
            }
            triangle(image, depth, face, s, 0, 1, 2);
            triangle(image, depth, face, s, 0, 2, 3);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static void triangle(BufferedImage image, double[] depth, Face face, double[][] s, int a, int b, int c) {
        double area = (s[b][0] - s[a][0]) * (s[c][1] - s[a][1]) - (s[c][0] - s[a][0]) * (s[b][1] - s[a][1]);
        if (Math.abs(area) < 1e-6) return;
        BufferedImage texture = face.texture();
        // animated textures are tall strips, the first square frame is used
        int side = Math.min(texture.getWidth(), texture.getHeight());
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double px = x + 0.5, py = y + 0.5;
                double wb = ((px - s[a][0]) * (s[c][1] - s[a][1]) - (s[c][0] - s[a][0]) * (py - s[a][1])) / area;
                double wc = ((s[b][0] - s[a][0]) * (py - s[a][1]) - (px - s[a][0]) * (s[b][1] - s[a][1])) / area;
                double wa = 1 - wb - wc;
                if (wa < -1e-6 || wb < -1e-6 || wc < -1e-6) continue;
                double z = wa * s[a][2] + wb * s[b][2] + wc * s[c][2];
                if (z <= depth[y * SIZE + x]) continue;
                double u = wa * face.uv()[a][0] + wb * face.uv()[b][0] + wc * face.uv()[c][0];
                double v = wa * face.uv()[a][1] + wb * face.uv()[b][1] + wc * face.uv()[c][1];
                int tx = Math.clamp((int) (u / 16 * side), 0, side - 1);
                int ty = Math.clamp((int) (v / 16 * side), 0, side - 1);
                int argb = texture.getRGB(tx, ty);
                if (argb >>> 24 < 16) continue;
                int red = (int) ((argb >> 16 & 0xFF) * face.shade());
                int green = (int) ((argb >> 8 & 0xFF) * face.shade());
                int blue = (int) ((argb & 0xFF) * face.shade());
                image.setRGB(x, y, argb & 0xFF000000 | red << 16 | green << 8 | blue);
                depth[y * SIZE + x] = z;
            }
        }
    }
}
