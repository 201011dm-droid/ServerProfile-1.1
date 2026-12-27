package dev.didar.serverprofiles;

import dev.didar.serverprofiles.client.ClientProfileCache;
import dev.didar.serverprofiles.profile.Profile;
import dev.didar.serverprofiles.profile.ProfileRules;
import dev.didar.serverprofiles.profile.ProfileStore;
import dev.didar.serverprofiles.profile.RateLimiter;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.Assert.*;

public class ProfileCoreTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private final List<String> log = new ArrayList<>();

    private static Profile sample() {
        byte[] pixels = new byte[ProfileRules.PIXEL_COUNT];
        pixels[0] = 1;
        pixels[143] = 15;
        return new Profile("Строитель / Builder <3", 0x70C6B3, 0x9BAABD, 0xE59A93, pixels);
    }

    @Test public void descriptionIsLimitedByCodePoints() {
        String result = ProfileRules.sanitizeDescription("ы".repeat(150));
        assertEquals(100, result.length());
        String emoji = ProfileRules.sanitizeDescription("😀".repeat(150));
        assertEquals(100, emoji.codePointCount(0, emoji.length()));
        assertTrue(emoji.length() <= ProfileRules.MAX_DESCRIPTION_UTF16);
    }

    @Test public void descriptionDropsFormattingAndControls() {
        assertEquals("cred a b", ProfileRules.sanitizeDescription("  §cred\u202E a\n\t b\u0000  "));
        assertEquals("", ProfileRules.sanitizeDescription(null));
        assertEquals("", ProfileRules.sanitizeDescription("\uD800 \n"));
    }

    @Test public void colorsStayReadable() {
        for (int r = 0; r < 256; r += 15) for (int g = 0; g < 256; g += 15) for (int b = 0; b < 256; b += 15) {
            int c = ProfileRules.readableTextColor(r << 16 | g << 8 | b);
            int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
            assertTrue(0.2126 * cr + 0.7152 * cg + 0.0722 * cb >= 119);
            assertTrue(Math.max(cr, Math.max(cg, cb)) <= 235);
        }
    }

    @Test public void presetColorsAreNotAltered() {
        for (int color : ProfileRules.TEXT_COLORS) {
            assertEquals(ProfileRules.hex(color), color, ProfileRules.readableTextColor(color));
            assertEquals(color, ProfileRules.readableAccentColor(color));
        }
    }

    @Test public void parsesHexAndRgb() {
        assertEquals(0x70C6B3, ProfileRules.parseColor("#70c6b3").getAsInt());
        assertEquals(0x70C6B3, ProfileRules.parseColor("112, 198, 179").getAsInt());
        assertTrue(ProfileRules.parseColor("#12345").isEmpty());
        assertTrue(ProfileRules.parseColor("1,2,999").isEmpty());
        assertTrue(ProfileRules.parseColor("1,2,").isEmpty());
    }

    @Test public void rejectsBadPixels() {
        assertNull(ProfileRules.validate(new Profile("", 0, 0, 0, new byte[10])));
        byte[] pixels = new byte[ProfileRules.PIXEL_COUNT];
        pixels[5] = 16;
        assertNull(ProfileRules.validate(new Profile("", 0, 0, 0, pixels)));
        pixels[5] = -1;
        assertNull(ProfileRules.validate(new Profile("", 0, 0, 0, pixels)));
    }

    @Test public void survivesRestart() throws Exception {
        Path file = folder.getRoot().toPath().resolve("serverprofiles/profiles.json");
        UUID id = UUID.randomUUID();
        ProfileStore first = new ProfileStore(file, log::add);
        first.load();
        first.put(id, ProfileRules.validate(sample()));
        first.saveIfDirty();
        ProfileStore second = new ProfileStore(file, log::add);
        second.load();
        assertEquals(ProfileRules.validate(sample()), second.get(id));
        assertTrue(log.toString(), log.isEmpty());
    }

    @Test public void damagedFileIsBackedUp() throws Exception {
        Path file = folder.newFile("profiles.json").toPath();
        Files.writeString(file, "{ not json");
        ProfileStore store = new ProfileStore(file, log::add);
        store.load();
        assertEquals("{ not json", Files.readString(file.resolveSibling("profiles.json.corrupt")));
        store.put(UUID.randomUUID(), sample());
        store.saveIfDirty();
        assertTrue(Files.readString(file).contains("\"version\""));
    }

    @Test public void newerFormatIsNeverOverwritten() throws Exception {
        Path file = folder.newFile("profiles.json").toPath();
        String newer = "{\"version\":99,\"profiles\":{}}";
        Files.writeString(file, newer);
        ProfileStore store = new ProfileStore(file, log::add);
        store.load();
        assertFalse(store.isWritable());
        store.put(UUID.randomUUID(), sample());
        store.saveIfDirty();
        assertEquals(newer, Files.readString(file));
    }

    @Test public void limitsSaveFrequencyPerPlayer() {
        RateLimiter limiter = new RateLimiter(1000);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(a, 0));
        assertFalse(limiter.tryAcquire(a, 999));
        assertTrue(limiter.tryAcquire(b, 999));
        assertTrue(limiter.tryAcquire(a, 1000));
    }

    @Test public void clientCacheTracksChanges() {
        ClientProfileCache.clear();
        UUID id = UUID.randomUUID();
        int before = ClientProfileCache.revision();
        ClientProfileCache.put(id, sample());
        assertEquals(sample(), ClientProfileCache.get(id));
        ClientProfileCache.remove(id);
        assertNull(ClientProfileCache.get(id));
        assertEquals(before + 2, ClientProfileCache.revision());
    }

    @Test public void pixelsCannotBeMutatedFromOutside() {
        Profile profile = sample();
        profile.pixels()[0] = 9;
        assertEquals(1, profile.pixel(0));
    }
}
