package dev.didar.serverprofiles.client;

import dev.didar.serverprofiles.profile.Profile;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Profiles received from the current server. Plain Java with no Minecraft imports,
 * so it is harmless if the class is loaded on a dedicated server.
 */
public final class ClientProfileCache {
    private static final Map<UUID, Profile> PROFILES = new HashMap<>();
    private static int revision;
    private static int saveStatus = -1;
    private static int saveSequence;

    private ClientProfileCache() {}

    public static Profile get(UUID id) {
        return PROFILES.get(id);
    }

    public static void put(UUID id, Profile profile) {
        PROFILES.put(id, profile);
        revision++;
    }

    public static void remove(UUID id) {
        if (PROFILES.remove(id) != null) revision++;
    }

    public static void clear() {
        PROFILES.clear();
        revision++;
    }

    /** Changes whenever any profile changes, so screens rebuild their rows only when needed. */
    public static int revision() {
        return revision;
    }

    public static void saveResult(int status) {
        saveStatus = status;
        saveSequence++;
    }

    public static int saveStatus() {
        return saveStatus;
    }

    public static int saveSequence() {
        return saveSequence;
    }
}
