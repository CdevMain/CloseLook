package br.com.closelook.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Map;
import java.util.UUID;

/**
 * Conversão entre NBT e JSON legível para exportação/importação. UUIDs viram texto ("#uuid:..."), outras
 * listas numéricas viram objetos marcados; textos que começam com "#" ganham um "#" extra. Números inteiros
 * voltam como int/long e decimais como double (os leitores do mod aceitam qualquer tipo numérico).
 */
public final class NbtJson {
    private static final String UUID_PREFIX = "#uuid:";

    private NbtJson() {
    }

    public static JsonElement toJson(Tag tag) {
        if (tag instanceof CompoundTag c) {
            JsonObject o = new JsonObject();
            for (String k : c.getAllKeys()) o.add(k, toJson(c.get(k)));
            return o;
        }
        if (tag instanceof ListTag l) {
            JsonArray a = new JsonArray();
            for (Tag t : l) a.add(toJson(t));
            return a;
        }
        if (tag instanceof IntArrayTag ia) {
            if (ia.size() == 4) return new JsonPrimitive(UUID_PREFIX + NbtUtils.loadUUID(ia));
            return marked("#ints", ia.getAsIntArray());
        }
        if (tag instanceof ByteArrayTag ba) {
            JsonArray a = new JsonArray();
            for (byte b : ba.getAsByteArray()) a.add(b);
            JsonObject o = new JsonObject();
            o.add("#bytes", a);
            return o;
        }
        if (tag instanceof LongArrayTag la) {
            JsonArray a = new JsonArray();
            for (long v : la.getAsLongArray()) a.add(v);
            JsonObject o = new JsonObject();
            o.add("#longs", a);
            return o;
        }
        if (tag instanceof StringTag s) {
            String v = s.getAsString();
            return new JsonPrimitive(v.startsWith("#") ? "#" + v : v);
        }
        if (tag instanceof NumericTag n) {
            if (tag.getId() == Tag.TAG_FLOAT || tag.getId() == Tag.TAG_DOUBLE) return new JsonPrimitive(n.getAsDouble());
            return new JsonPrimitive(n.getAsLong());
        }
        return new JsonPrimitive(tag.getAsString());
    }

    private static JsonObject marked(String key, int[] values) {
        JsonArray a = new JsonArray();
        for (int v : values) a.add(v);
        JsonObject o = new JsonObject();
        o.add(key, a);
        return o;
    }

    public static Tag fromJson(JsonElement e) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.size() == 1 && o.has("#ints")) {
                JsonArray a = o.getAsJsonArray("#ints");
                int[] v = new int[a.size()];
                for (int i = 0; i < v.length; i++) v[i] = a.get(i).getAsInt();
                return new IntArrayTag(v);
            }
            if (o.size() == 1 && o.has("#bytes")) {
                JsonArray a = o.getAsJsonArray("#bytes");
                byte[] v = new byte[a.size()];
                for (int i = 0; i < v.length; i++) v[i] = a.get(i).getAsByte();
                return new ByteArrayTag(v);
            }
            if (o.size() == 1 && o.has("#longs")) {
                JsonArray a = o.getAsJsonArray("#longs");
                long[] v = new long[a.size()];
                for (int i = 0; i < v.length; i++) v[i] = a.get(i).getAsLong();
                return new LongArrayTag(v);
            }
            CompoundTag c = new CompoundTag();
            for (Map.Entry<String, JsonElement> en : o.entrySet()) c.put(en.getKey(), fromJson(en.getValue()));
            return c;
        }
        if (e.isJsonArray()) {
            ListTag l = new ListTag();
            for (JsonElement x : e.getAsJsonArray()) l.add(fromJson(x));
            return l;
        }
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isString()) {
                String s = p.getAsString();
                if (s.startsWith(UUID_PREFIX)) return NbtUtils.createUUID(UUID.fromString(s.substring(UUID_PREFIX.length())));
                return StringTag.valueOf(s.startsWith("##") ? s.substring(1) : s);
            }
            if (p.isBoolean()) return IntTag.valueOf(p.getAsBoolean() ? 1 : 0);
            String raw = p.getAsString();
            if (raw.contains(".") || raw.contains("e") || raw.contains("E")) return DoubleTag.valueOf(p.getAsDouble());
            long v = p.getAsLong();
            return v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE ? IntTag.valueOf((int) v) : LongTag.valueOf(v);
        }
        return new CompoundTag();
    }
}
