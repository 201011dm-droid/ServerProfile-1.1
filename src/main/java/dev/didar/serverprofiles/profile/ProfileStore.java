package dev.didar.serverprofiles.profile;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Authoritative server-side storage keyed by player UUID. Used only from the server thread. */
public final class ProfileStore {
    private static final int FORMAT = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path file;
    private final Consumer<String> log;
    private final Map<UUID, Profile> profiles = new LinkedHashMap<>();
    private boolean dirty;
    private boolean writable = true;

    public ProfileStore(Path file, Consumer<String> log) {
        this.file = file;
        this.log = log;
    }

    public void load() {
        profiles.clear();
        dirty = false;
        writable = true;
        if (!Files.exists(file)) return;
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // Never overwrite a file we could not read.
            writable = false;
            log.accept("Cannot read " + file + ", profiles are read-only: " + e);
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            if (root.get("version").getAsInt() > FORMAT) {
                writable = false;
                log.accept(file + " was written by a newer version, profiles are read-only");
                return;
            }
            for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("profiles").entrySet()) {
                try {
                    Profile profile = ProfileRules.validate(fromJson(entry.getValue().getAsJsonObject()));
                    if (profile == null) throw new IllegalArgumentException("bad pixel data");
                    profiles.put(UUID.fromString(entry.getKey()), profile);
                } catch (RuntimeException e) {
                    log.accept("Skipping damaged profile " + entry.getKey() + ": " + e);
                    backup();
                }
            }
        } catch (RuntimeException e) {
            log.accept("Damaged profile file " + file + ": " + e);
            backup();
        }
    }

    private void backup() {
        Path copy = file.resolveSibling(file.getFileName() + ".corrupt");
        try {
            // Keep the first backup: it is the closest to the original data.
            if (!Files.exists(copy)) Files.copy(file, copy);
        } catch (IOException e) {
            writable = false;
            log.accept("Cannot back up " + file + ", profiles are read-only: " + e);
        }
    }

    public Profile get(UUID id) {
        return profiles.get(id);
    }

    public boolean isWritable() {
        return writable;
    }

    public void put(UUID id, Profile profile) {
        if (!profile.equals(profiles.put(id, profile))) dirty = true;
    }

    public void saveIfDirty() {
        if (!dirty || !writable) return;
        JsonObject all = new JsonObject();
        profiles.forEach((id, profile) -> all.add(id.toString(), toJson(profile)));
        JsonObject root = new JsonObject();
        root.addProperty("version", FORMAT);
        root.add("profiles", all);
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (IOException e) {
            log.accept("Cannot save " + file + ", will retry: " + e);
        }
    }

    private static JsonObject toJson(Profile p) {
        JsonObject json = new JsonObject();
        json.addProperty("description", p.description());
        json.addProperty("nameColor", ProfileRules.hex(p.nameColor()));
        json.addProperty("descriptionColor", ProfileRules.hex(p.descriptionColor()));
        json.addProperty("accentColor", ProfileRules.hex(p.accentColor()));
        StringBuilder pixels = new StringBuilder();
        for (int i = 0; i < p.pixelCount(); i++) pixels.append(Character.forDigit(p.pixel(i), 16));
        json.addProperty("pixels", pixels.toString());
        return json;
    }

    private static Profile fromJson(JsonObject json) {
        String text = json.get("pixels").getAsString();
        byte[] pixels = new byte[text.length()];
        for (int i = 0; i < pixels.length; i++) pixels[i] = (byte) Character.digit(text.charAt(i), 16);
        return new Profile(json.get("description").getAsString(),
                ProfileRules.parseColor(json.get("nameColor").getAsString()).orElseThrow(),
                ProfileRules.parseColor(json.get("descriptionColor").getAsString()).orElseThrow(),
                ProfileRules.parseColor(json.get("accentColor").getAsString()).orElseThrow(),
                pixels);
    }
}
