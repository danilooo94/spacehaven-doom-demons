package mod.doomhell;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runtime configuration reader for DOOM: Hell Invasion v1.1.0 (modid=926000).
 */
public final class DoomHellConfig {

    private static boolean loaded = false;

    private static int convertAlienDerelictChance = 38;
    private static int emptyDerelictHellChance = 32;
    private static int npcShipInfestationChance = 4;
    private static int maxDemonsPerGoreNest = 7;

    private static float crossShipPortalIntervalSec = 150.0f;
    private static float portalToGoreNestSec = 50.0f;
    private static int occupiedNpcPortalChance = 8;
    private static boolean allowPortalsToPlayerShip = true;
    private static int playerShipPortalWeight = 5;

    private static float hellRiftIntervalSec = 420.0f;
    private static boolean enableDemonFireballs = true;
    private static boolean enableArgentLootDrops = true;

    private DoomHellConfig() {
    }

    public static synchronized void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            File[] candidates = new File[] {
                new File("mods/DoomHellInvasion/info.xml"),
                new File("mods/spacehaven-doom-demons/info.xml")
            };
            for (int i = 0; i < candidates.length; i++) {
                File f = candidates[i];
                if (f.isFile()) {
                    parseInfoXml(f);
                    break;
                }
            }
        } catch (Throwable ignored) {
            // Keep safe defaults
        }
    }

    private static void parseInfoXml(File file) throws Exception {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } finally {
            br.close();
        }
        String xml = sb.toString();

        convertAlienDerelictChance = clampInt(
                Math.round(readFloatVar(xml, "{ConvertAlienDerelictChance}", 38.0f)), 0, 100);
        emptyDerelictHellChance = clampInt(
                Math.round(readFloatVar(xml, "{EmptyDerelictHellChance}", 32.0f)), 0, 100);
        npcShipInfestationChance = clampInt(
                Math.round(readFloatVar(xml, "{NpcShipInfestationChance}", 4.0f)), 0, 100);
        maxDemonsPerGoreNest = clampInt(
                Math.round(readFloatVar(xml, "{MaxDemonsPerGoreNest}", 7.0f)), 1, 24);

        float crossSec = readFloatVar(xml, "{CrossShipPortalIntervalSec}", 150.0f);
        crossShipPortalIntervalSec = (crossSec <= 0.0f) ? 0.0f : Math.max(25.0f, Math.min(900.0f, crossSec));

        float matSec = readFloatVar(xml, "{PortalToGoreNestSec}", 50.0f);
        portalToGoreNestSec = Math.max(15.0f, Math.min(300.0f, matSec));

        occupiedNpcPortalChance = clampInt(
                Math.round(readFloatVar(xml, "{OccupiedNpcPortalChance}", 8.0f)), 0, 100);
        allowPortalsToPlayerShip =
                Math.round(readFloatVar(xml, "{AllowPortalsToPlayerShip}", 1.0f)) != 0;
        playerShipPortalWeight = clampInt(
                Math.round(readFloatVar(xml, "{PlayerShipPortalWeight}", 5.0f)), 0, 100);

        float riftSec = readFloatVar(xml, "{HellRiftIntervalSec}", 420.0f);
        hellRiftIntervalSec = (riftSec <= 0.0f) ? 0.0f : Math.max(45.0f, Math.min(1800.0f, riftSec));

        enableDemonFireballs =
                Math.round(readFloatVar(xml, "{EnableDemonFireballs}", 1.0f)) != 0;
        enableArgentLootDrops =
                Math.round(readFloatVar(xml, "{EnableArgentLootDrops}", 1.0f)) != 0;
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float readFloatVar(String xml, String varName, float fallback) {
        Pattern p1 = Pattern.compile(
                "<var[^>]*name=\"" + Pattern.quote(varName) + "\"[^>]*value=\"([^\"]+)\"",
                Pattern.CASE_INSENSITIVE);
        Matcher m1 = p1.matcher(xml);
        if (m1.find()) {
            try {
                return Float.parseFloat(m1.group(1).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        Pattern p2 = Pattern.compile(
                "<var[^>]*value=\"([^\"]+)\"[^>]*name=\"" + Pattern.quote(varName) + "\"",
                Pattern.CASE_INSENSITIVE);
        Matcher m2 = p2.matcher(xml);
        if (m2.find()) {
            try {
                return Float.parseFloat(m2.group(1).trim());
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }

    public static int getConvertAlienDerelictChance() {
        ensureLoaded();
        return convertAlienDerelictChance;
    }

    public static int getEmptyDerelictHellChance() {
        ensureLoaded();
        return emptyDerelictHellChance;
    }

    public static int getNpcShipInfestationChance() {
        ensureLoaded();
        return npcShipInfestationChance;
    }

    public static int getMaxDemonsPerGoreNest() {
        ensureLoaded();
        return maxDemonsPerGoreNest;
    }

    public static float getCrossShipPortalIntervalSec() {
        ensureLoaded();
        return crossShipPortalIntervalSec;
    }

    public static float getPortalToGoreNestSec() {
        ensureLoaded();
        return portalToGoreNestSec;
    }

    public static int getOccupiedNpcPortalChance() {
        ensureLoaded();
        return occupiedNpcPortalChance;
    }

    public static boolean isAllowPortalsToPlayerShip() {
        ensureLoaded();
        return allowPortalsToPlayerShip;
    }

    public static int getPlayerShipPortalWeight() {
        ensureLoaded();
        return playerShipPortalWeight;
    }

    public static float getHellRiftIntervalSec() {
        ensureLoaded();
        return hellRiftIntervalSec;
    }

    public static boolean isEnableDemonFireballs() {
        ensureLoaded();
        return enableDemonFireballs;
    }

    public static boolean isEnableArgentLootDrops() {
        ensureLoaded();
        return enableArgentLootDrops;
    }
}
