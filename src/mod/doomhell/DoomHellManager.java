package mod.doomhell;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import fi.bugbyte.framework.Game;
import fi.bugbyte.framework.animation.Animation;
import fi.bugbyte.spacehaven.GridUtils;
import fi.bugbyte.spacehaven.SpaceHaven;
import fi.bugbyte.spacehaven.ai.BaseAI;
import fi.bugbyte.spacehaven.ai.BaseDerelictEnemyAI;
import fi.bugbyte.spacehaven.ai.GameTargets;
import fi.bugbyte.spacehaven.ai.MonsterAI;
import fi.bugbyte.spacehaven.ai.Targetable;
import fi.bugbyte.spacehaven.gui.GUI;
import fi.bugbyte.spacehaven.stuff.Character;
import fi.bugbyte.spacehaven.stuff.Entity;
import fi.bugbyte.spacehaven.stuff.Enums;
import fi.bugbyte.spacehaven.stuff.ExplosionHelper;
import fi.bugbyte.spacehaven.stuff.FactionUtils;
import fi.bugbyte.spacehaven.stuff.Monster;
import fi.bugbyte.spacehaven.stuff.Projectile;
import fi.bugbyte.spacehaven.stuff.Robot;
import fi.bugbyte.spacehaven.stuff.SpaceProjectile;
import fi.bugbyte.spacehaven.world.Environment;
import fi.bugbyte.spacehaven.world.HabitatBuilder;
import fi.bugbyte.spacehaven.world.Ship;
import fi.bugbyte.spacehaven.world.ShipHelper;
import fi.bugbyte.spacehaven.world.World;
import fi.bugbyte.spacehaven.world.elements.Effect;
import fi.bugbyte.spacehaven.world.elements.ElementLink;
import fi.bugbyte.spacehaven.world.elements.MultiElement;
import fi.bugbyte.spacehaven.world.elements.WorldElement;
import fi.bugbyte.spacehaven.world.elements.WorldObject;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Core manager for DOOM: Hell Invasion v1.1.0:
 * - Living Shipboard Hell Infestations on both Derelicts AND active NPC Ships
 * - Cross-Ship Hell Portal Projection: Infested Ships with a Gore Nest launch Argent Rift Orbs across space
 *   to open Hell Rift Portals (cid=926016) inside other ships!
 * - Portal Maturation & Ship Overrun: Unchecked Portals evolve into full Gore Nests (cid=926015),
 *   and conquered NPC ships transform into new Hell-Infested Ships!
 * - Ranged Fireball / Hell-Plasma attacks + Argent Energy loot drops.
 */
public final class DoomHellManager {

    public static final int DOOM_IMP_ID = 926011;
    public static final int DOOM_PINKY_ID = 926012;
    public static final int DOOM_CACODEMON_ID = 926013;
    public static final int DOOM_BARON_ID = 926014;
    public static final int DOOM_GORE_NEST_ID = 926015;
    public static final int DOOM_HELL_PORTAL_ID = 926016;

    public static final int EXP_CROSS_SHIP_PORTAL_ID = 926030;
    public static final int EXP_IMP_FIREBALL_ID = 926031;
    public static final int EXP_CACO_PLASMA_ID = 926032;
    public static final int EXP_BARON_PLASMA_ID = 926033;

    public static final int ME_HELL_PENTAGRAM_ID = 926040;
    public static final int ME_HELL_TOTEM_ID = 926041;
    public static final int ME_HELL_FLOOR_MAGMA_ID = 926042;
    public static final int ME_HELL_FLOOR_FLESH_ID = 926043;
    public static final int ME_HELL_FLOOR_RUNES_ID = 926044;
    public static final int ME_HELL_BRAZIER_ID = 926045;

    private static final int[] DOOM_FLOOR_DECAL_IDS = new int[] {
        ME_HELL_FLOOR_MAGMA_ID,
        ME_HELL_FLOOR_FLESH_ID,
        ME_HELL_FLOOR_RUNES_ID,
        ME_HELL_PENTAGRAM_ID
    };

    // Vanilla Alien MultiElement IDs (purged on DOOM ships so no Alien Hive visuals appear)
    private static final int VANILLA_ME_WALL_COCOON = 1432;
    private static final int VANILLA_ME_DECO_EGG = 1434;
    private static final int VANILLA_ME_PREHIVE = 3689;

    // Vanilla Alien IDs
    private static final int VANILLA_CRAWLER_ID = 989;
    private static final int VANILLA_EGG1_ID = 994;
    private static final int VANILLA_HIVE_ID = 1426;
    private static final int VANILLA_HAULER_ID = 1427;
    private static final int VANILLA_EGG2_ID = 1429;

    // Vanilla Product Resource IDs for Argent Loot Drops
    private static final int PROD_BIO_MATTER = 71;
    private static final int PROD_ENERGIUM = 158;
    private static final int PROD_HYPERIUM = 172;
    private static final int PROD_ENERGY_ROD = 174;
    private static final int PROD_HYPERFUEL = 178;
    private static final int PROD_ENERGY_BLOCK = 1919;
    private static final int PROD_ENERGY_CELL = 1926;

    // Visual Effects
    private static final int FX_HELLFIRE_PORTAL = 2194;
    private static final int FX_GORE_BURST = 2036;

    private static final Color COLOR_HELL_ALERT = new Color(1.0f, 0.22f, 0.16f, 1.0f);
    private static final Color COLOR_PORTAL_WARN = new Color(0.95f, 0.36f, 1.0f, 1.0f);
    private static final Color COLOR_ARGENT_LOOT = new Color(1.0f, 0.72f, 0.22f, 1.0f);
    private static final Color COLOR_HELL_GORE_BLOOD = new Color(0.68f, 0.05f, 0.08f, 1.0f);

    private static final Set<Ship> EVALUATED_SHIPS =
            Collections.newSetFromMap(new WeakHashMap<Ship, Boolean>());

    private static final Set<Monster> LOOT_DROPPED_DEMONS =
            Collections.newSetFromMap(new WeakHashMap<Monster, Boolean>());

    private static final Map<Monster, Float> RANGED_COOLDOWNS =
            new WeakHashMap<Monster, Float>();

    private static final Map<Monster, GoreNestState> GORE_NEST_STATES =
            new WeakHashMap<Monster, GoreNestState>();

    private static final Map<Monster, HellPortalState> HELL_PORTAL_STATES =
            new WeakHashMap<Monster, HellPortalState>();

    private static final Map<Ship, Float> OVERRUN_CHECK_TIMERS =
            new WeakHashMap<Ship, Float>();

    private static final Map<World, SectorRiftState> WORLD_RIFT_STATES =
            new WeakHashMap<World, SectorRiftState>();

    private static Field monsterShaderField;
    private static Field aiTargetField;
    private static Field hiveAreaMakerField;
    private static Method areaMakerCanMakeMethod;
    private static Method areaMakerUpdateMethod;
    private static Method areaMakerIsDoneMethod;

    static {
        try {
            monsterShaderField = Monster.class.getDeclaredField("shader");
            monsterShaderField.setAccessible(true);

            aiTargetField = BaseDerelictEnemyAI.class.getDeclaredField("target");
            aiTargetField.setAccessible(true);

            hiveAreaMakerField = MonsterAI.HiveAI.class.getDeclaredField("areaMaker");
            hiveAreaMakerField.setAccessible(true);

            Class<?> areaMakerCls = Class.forName(
                    "fi.bugbyte.spacehaven.ai.MonsterAI$AlienClaimedAreaMaker",
                    false,
                    DoomHellManager.class.getClassLoader());
            areaMakerCanMakeMethod = areaMakerCls.getDeclaredMethod(
                    "canMake", new Class<?>[] { int.class, int.class, Ship.class });
            areaMakerCanMakeMethod.setAccessible(true);
            areaMakerUpdateMethod = areaMakerCls.getDeclaredMethod("update", new Class<?>[] { float.class });
            areaMakerUpdateMethod.setAccessible(true);
            areaMakerIsDoneMethod = areaMakerCls.getDeclaredMethod("isDone", new Class<?>[0]);
            areaMakerIsDoneMethod.setAccessible(true);
        } catch (Throwable t) {
            System.err.println("[DoomHellInvasion] Reflection init warning: " + t);
        }
    }

    private static final class GoreNestState {
        float corruptTimer = 0.0f;
        float summonCooldown = 14.0f + Game.random.nextFloat() * 8.0f;
        float crossShipPortalCooldown;
        float propSpreadCooldown = 9.0f + Game.random.nextFloat() * 6.0f;
        int extraPropsPlaced = 0;
        boolean alienSlimePurged = false;
        boolean initialGuardCheckDone = false;
        boolean initialPropsPlaced = false;

        GoreNestState() {
            float base = DoomHellConfig.getCrossShipPortalIntervalSec();
            this.crossShipPortalCooldown = (base > 0.0f)
                    ? (base * (0.55f + Game.random.nextFloat() * 0.65f))
                    : 999999.0f;
        }
    }

    private static final class HellPortalState {
        float ageSec = 0.0f;
        float reinforceCooldown = 16.0f + Game.random.nextFloat() * 5.0f;
        boolean halfWayWarned = false;
        boolean initialSigilPlaced = false;
    }

    private static final class SectorRiftState {
        Object lastSectorMarker = null;
        float riftCountdown = 180.0f;
    }

    private DoomHellManager() {
    }

    public static boolean isDoomEntityId(int cid) {
        return cid >= DOOM_IMP_ID && cid <= DOOM_HELL_PORTAL_ID;
    }

    public static boolean isDoomMobileDemonId(int cid) {
        return cid >= DOOM_IMP_ID && cid <= DOOM_BARON_ID;
    }

    /**
     * Ensures Monster.shader is initialized via makeRandomColor() before any hit-flash draw
     * (fixes NullPointerException at Monster$CarryMonster.draw / Monster.draw line 129,
     * including for monsters loaded from pre-existing savegames).
     */
    public static void ensureMonsterShaderReady(Monster monster) {
        if (monster == null || monsterShaderField == null) {
            return;
        }
        try {
            if (monsterShaderField.get(monster) == null) {
                monster.makeRandomColor();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called after Ship.update(float) on every ship in the active sector.
     */
    public static void onAfterShipUpdate(Ship ship, float dt) {
        if (ship == null || dt <= 0.0f) {
            return;
        }
        float stepDt = Math.min(dt, 0.25f);

        // 1. Evaluate newly encountered Derelicts AND NPC Ships for initial Hell Infestations
        if (!ship.isPlayerShip() && !ship.isClaimable()) {
            maybeEvaluateShipForInitialInfestation(ship);
            checkNpcShipOverrunByHell(ship, stepDt);
            HellVisionTracker.refreshVision(ship, stepDt);
        }

        // 2. Drive ranged Fireball / Hell-Plasma attacks for active Imps, Cacodemons & Barons
        if (DoomHellConfig.isEnableDemonFireballs()) {
            updateDemonRangedAttacksOnShip(ship, stepDt);
        }

        // 3. Drive spontaneous fallback Hell Rifts when no Infested Ship is present in the sector
        if (ship.isPlayerShip()) {
            World world = ship.getWorld();
            if (world != null) {
                updateSectorFallbackHellRifts(world, stepDt);
            }
        }
    }

    /**
     * Custom update loop for Hell Gore Nest (cid=926015):
     * 1) Spreads fleshy gore floor/wall corruption and maintains hostile unclaimed territory.
     * 2) Summons waves of Doom Demons on its own ship.
     * 3) Projects Cross-Ship Hell Portals (SpaceProjectile) onto OTHER ships in the sector!
     */
    public static void updateDoomGoreNest(MonsterAI.HiveAI hiveAi, Monster goreNest, Ship ship, float dt) {
        if (hiveAi == null || goreNest == null || ship == null || !goreNest.isAlive() || dt <= 0.0f) {
            return;
        }
        int nx = goreNest.getGridX();
        int ny = goreNest.getGridY();
        if (ship.isWall(nx, ny)) {
            goreNest.died();
            return;
        }

        GoreNestState state;
        synchronized (GORE_NEST_STATES) {
            state = GORE_NEST_STATES.get(goreNest);
            if (state == null) {
                state = new GoreNestState();
                GORE_NEST_STATES.put(goreNest, state);
            }
        }

        if (!state.alienSlimePurged) {
            state.alienSlimePurged = true;
            purgeAlienTracesOnDoomShip(ship);
        }

        float stepDt = Math.min(dt, 0.25f);
        state.corruptTimer += stepDt;
        if (state.corruptTimer >= 0.45f) {
            float elapsed = state.corruptTimer;
            state.corruptTimer = 0.0f;
            runGoreSpreadAndClaimedArea(hiveAi, ship, nx, ny, elapsed, !ship.isPlayerShip());
        }

        if (!state.initialPropsPlaced) {
            state.initialPropsPlaced = true;
            if (!ship.isPlayerShip()) {
                // Seed immediate DOOM Hellscape around the Gore Nest (pentagram, magma cracks, flesh ribs, runes, totem & brazier!)
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_PENTAGRAM_ID, 1, 2);
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_FLOOR_MAGMA_ID, 1, 3);
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_FLOOR_FLESH_ID, 1, 3);
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_FLOOR_RUNES_ID, 2, 4);
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_TOTEM_ID, 2, 4);
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_BRAZIER_ID, 2, 5);
            } else {
                spawnHellInfestationPropNear(ship, nx, ny, ME_HELL_TOTEM_ID, 1, 3);
            }
        }

        if (!ship.isPlayerShip() && state.extraPropsPlaced < 14) {
            state.propSpreadCooldown -= stepDt;
            if (state.propSpreadCooldown <= 0.0f) {
                state.propSpreadCooldown = 11.0f + Game.random.nextFloat() * 8.0f;
                int propId;
                if (state.extraPropsPlaced % 5 == 4) {
                    propId = Game.random.nextBoolean() ? ME_HELL_TOTEM_ID : ME_HELL_BRAZIER_ID;
                } else {
                    propId = DOOM_FLOOR_DECAL_IDS[Game.random.nextInt(DOOM_FLOOR_DECAL_IDS.length)];
                }
                int maxRad = Math.min(9, 3 + (state.extraPropsPlaced / 2));
                if (spawnHellInfestationPropNear(ship, nx, ny, propId, 1, maxRad)) {
                    state.extraPropsPlaced++;
                }
            }
        }

        if (!state.initialGuardCheckDone) {
            state.initialGuardCheckDone = true;
            if (countLivingDoomDemonsOnShip(ship) == 0) {
                boolean dormant = ship.isDerelict() && ship.isUnclaimedArea(nx, ny) && !hasBoardedPlayerUnits(ship);
                spawnDemonNearTile(ship, nx, ny, DOOM_IMP_ID, dormant, false);
                spawnDemonNearTile(ship, nx, ny, DOOM_PINKY_ID, dormant, false);
            }
        }

        // Local demon wave summoning on this infested ship
        state.summonCooldown -= stepDt;
        if (state.summonCooldown <= 0.0f) {
            boolean combatActive = hasLiveHostilesToDemonsOnShip(ship);
            state.summonCooldown = combatActive
                    ? (14.0f + Game.random.nextFloat() * 7.0f)
                    : (25.0f + Game.random.nextFloat() * 11.0f);

            int currentDemons = countLivingDoomDemonsOnShip(ship);
            int maxDemons = DoomHellConfig.getMaxDemonsPerGoreNest();
            if (currentDemons < maxDemons) {
                int chosenId = rollGoreNestDemonType(ship);
                boolean dormant = !combatActive && ship.isDerelict() && ship.isUnclaimedArea(nx, ny);
                spawnDemonNearTile(ship, nx, ny, chosenId, dormant, combatActive);
            }
        }

        // Cross-Ship Portal Contagion: launch a blazing Hell Rift Orb across space to another ship!
        float crossInterval = DoomHellConfig.getCrossShipPortalIntervalSec();
        if (crossInterval > 0.0f && !ship.isJumping()) {
            state.crossShipPortalCooldown -= stepDt;
            if (state.crossShipPortalCooldown <= 0.0f) {
                state.crossShipPortalCooldown = crossInterval * (0.85f + Game.random.nextFloat() * 0.45f);
                tryLaunchCrossShipHellPortalBolt(ship, nx, ny);
            }
        }
    }

    /**
     * Custom update loop for a newly opened Hell Rift Portal (cid=926016) inside a target ship:
     * - Reinforces with demons while open.
     * - If not destroyed within {PortalToGoreNestSec}, evolves into a full Hell Gore Nest (cid=926015),
     *   permanently infesting the target ship so it can also project portals to other ships!
     */
    public static void updateDoomHellPortal(MonsterAI.HiveAI hiveAi, Monster portal, Ship ship, float dt) {
        if (hiveAi == null || portal == null || ship == null || !portal.isAlive() || dt <= 0.0f) {
            return;
        }
        int px = portal.getGridX();
        int py = portal.getGridY();
        if (ship.isWall(px, py)) {
            portal.died();
            return;
        }

        HellPortalState state;
        synchronized (HELL_PORTAL_STATES) {
            state = HELL_PORTAL_STATES.get(portal);
            if (state == null) {
                state = new HellPortalState();
                HELL_PORTAL_STATES.put(portal, state);
            }
        }

        if (!state.initialSigilPlaced) {
            state.initialSigilPlaced = true;
            if (!ship.isPlayerShip()) {
                spawnHellInfestationPropNear(ship, px, py, ME_HELL_PENTAGRAM_ID, 1, 2);
                spawnHellInfestationPropNear(ship, px, py, ME_HELL_FLOOR_MAGMA_ID, 1, 3);
                spawnHellInfestationPropNear(ship, px, py, ME_HELL_FLOOR_RUNES_ID, 1, 3);
            } else {
                spawnHellInfestationPropNear(ship, px, py, ME_HELL_TOTEM_ID, 1, 3);
            }
            paintHellBloodCluster(ship, px, py, 3);
        }

        float stepDt = Math.min(dt, 0.25f);
        state.ageSec += stepDt;
        state.reinforceCooldown -= stepDt;

        if (state.reinforceCooldown <= 0.0f) {
            state.reinforceCooldown = 16.0f + Game.random.nextFloat() * 6.0f;
            if (countLivingDoomDemonsOnShip(ship) < DoomHellConfig.getMaxDemonsPerGoreNest()) {
                int summonId = (Game.random.nextFloat() < 0.60f)
                        ? DOOM_IMP_ID
                        : (Game.random.nextBoolean() ? DOOM_PINKY_ID : DOOM_CACODEMON_ID);
                spawnDemonNearTile(ship, px, py, summonId, false, true);
            }
        }

        float matureTime = DoomHellConfig.getPortalToGoreNestSec();
        if (!state.halfWayWarned && state.ageSec >= matureTime * 0.55f) {
            state.halfWayWarned = true;
            int remSec = Math.max(5, Math.round(matureTime - state.ageSec));
            String warn = ship.isPlayerShip()
                    ? ("PORTAL ENRAIZANDO! Vire Gore Nest em " + remSec + "s!")
                    : "PORTAL INFERNAL PRESTES A VIRAR GORE NEST!";
            showFloatingAtShipTile(ship, px, py, warn, COLOR_PORTAL_WARN);
        }

        // Evolve faster on NPC ships if all crew are already dead!
        boolean npcCrewWiped = !ship.isPlayerShip() && !ship.isDerelict() && !hasAnyLivingHumansOnShip(ship);
        if (state.ageSec >= matureTime || (npcCrewWiped && state.ageSec >= 8.0f)) {
            evolvePortalIntoGoreNest(ship, portal, px, py);
        }
    }

    private static void evolvePortalIntoGoreNest(Ship ship, Monster portal, int px, int py) {
        // Prevent loot drop from firing when portal transforms into a Gore Nest
        synchronized (LOOT_DROPPED_DEMONS) {
            LOOT_DROPPED_DEMONS.add(portal);
        }
        removeMonsterSilently(ship, portal);

        Monster newNest = spawnMonsterExact(ship, px, py, DOOM_GORE_NEST_ID, false, true);
        if (newNest != null) {
            if (countLivingDoomDemonsOnShip(ship) < DoomHellConfig.getMaxDemonsPerGoreNest()) {
                spawnDemonNearTile(ship, px, py, DOOM_CACODEMON_ID, false, true);
            }
            HellVisionTracker.markPortalActivityVision(ship, 25.0f);
            String msg = ship.isPlayerShip()
                    ? "ALERTA MAXIMO: O PORTAL VIROU UM GORE NEST A BORDO!"
                    : "NOVA INFESTACAO INFERNAL! [Portal evoluiu em Gore Nest!]";
            showFloatingAtShipTile(ship, px, py, msg, COLOR_HELL_ALERT);
        }
    }

    /**
     * Launches a real SpaceProjectile across deep space from an Infested Ship's Gore Nest
     * straight into an interior compartment of another ship in the sector!
     */
    private static void tryLaunchCrossShipHellPortalBolt(Ship sourceShip, int srcGx, int srcGy) {
        World world = sourceShip.getWorld();
        if (world == null || world.getTopSpace() == null || SpaceHaven.library == null || Game.library == null) {
            return;
        }
        Ship targetShip = selectCrossShipPortalTarget(sourceShip);
        if (targetShip == null) {
            return;
        }
        Environment.GasMap dstGas = targetShip.getCurrentGasMap();
        byte[][] dstHull = (dstGas != null) ? dstGas.getHullMap() : null;
        if (dstHull == null) {
            return;
        }
        int[] dstTile = findInteriorWalkableTile(targetShip, dstHull, false);
        if (dstTile == null) {
            return;
        }

        Animation orbAnim = Game.library.getAnimation("hellRiftSpaceOrb");
        Animation tacAnim = Game.library.getAnimation("hellRiftTacticalIcon");
        ExplosionHelper.AbsExplosion absExp = SpaceHaven.library.getExplosionById(EXP_CROSS_SHIP_PORTAL_ID);
        if (orbAnim == null || tacAnim == null || !(absExp instanceof ExplosionHelper.RoofExplosion)) {
            // Fallback direct portal opening if animation/explosion lookup unavailable
            deliverCrossShipHellPortal(targetShip, dstTile[0], dstTile[1]);
            return;
        }

        float startWorldX = (float) (sourceShip.getShipGridX() + srcGx);
        float startWorldY = (float) (sourceShip.getShipGridY() + srcGy);
        float dstWorldX = (float) (targetShip.getShipGridX() + dstTile[0]);
        float dstWorldY = (float) (targetShip.getShipGridY() + dstTile[1]);

        SpaceProjectile sp = new SpaceProjectile();
        sp.setTopSpace(world.getTopSpace());
        sp.setAnim(orbAnim, tacAnim);
        sp.setStart(startWorldX, startWorldY);
        // SpaceProjectile.update subtracts 2 from gridX/gridY on addExplosion
        sp.setTarget(dstWorldX + 2.0f, dstWorldY + 2.0f);
        sp.setSpeed(22.0f, 0.0f);
        sp.setExplosion((ExplosionHelper.RoofExplosion) absExp);

        Vector2 dstIso = GridUtils.toIsometric(dstWorldX, dstWorldY);
        if (dstIso != null) {
            sp.setTargetIcon(dstIso.x, dstIso.y);
        }

        world.addProjectile(sp);
        HellVisionTracker.markPortalActivityVision(sourceShip, 12.0f);

        // Visual portal flash at source Gore Nest
        Effect launchFx = SpaceHaven.library.getEffectById(FX_HELLFIRE_PORTAL);
        if (launchFx != null) {
            launchFx.add(sourceShip, srcGx, srcGy);
        }

        String launchBanner = targetShip.isPlayerShip()
                ? "ALERTA: NAVE INFESTADA DISPAROU PORTAL CONTRA SUA NAVE!"
                : "NAVE INFESTADA ABRINDO PORTAL EM OUTRA NAVE!";
        showFloatingAtShipTile(sourceShip, srcGx, srcGy, launchBanner, COLOR_HELL_ALERT);
    }

    /**
     * Called by DoomHellAspect when the Cross-Ship Hell Rift Orb (id=926030) reaches targetShip.
     * Zero structural/hull damage occurs; opens a Hell Rift Portal (cid=926016) + Demon Vanguard inside!
     */
    public static void deliverCrossShipHellPortal(Ship targetShip, int impactSx, int impactSy) {
        if (targetShip == null || targetShip.isClaimable()) {
            return;
        }
        // Do not stack multiple Gore Nests/Portals on an already-infested ship
        if (hasGoreNestOrPortalOnShip(targetShip)) {
            if (countLivingDoomDemonsOnShip(targetShip) < DoomHellConfig.getMaxDemonsPerGoreNest()) {
                spawnDemonNearTile(targetShip, impactSx, impactSy, DOOM_IMP_ID, false, true);
            }
            return;
        }

        Environment.GasMap gasMap = targetShip.getCurrentGasMap();
        byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
        if (hullMap == null) {
            return;
        }

        int[] portalTile = findNearestWalkableTile(targetShip, hullMap, impactSx, impactSy, 10);
        if (portalTile == null) {
            portalTile = findInteriorWalkableTile(targetShip, hullMap, false);
        }
        if (portalTile == null) {
            return;
        }

        int px = portalTile[0];
        int py = portalTile[1];

        Monster portal = spawnMonsterExact(targetShip, px, py, DOOM_HELL_PORTAL_ID, false, true);
        if (portal == null) {
            return;
        }

        // Immediate Demon Vanguard pouring through the dimensional tear!
        spawnDemonNearTile(targetShip, px, py, DOOM_IMP_ID, false, true);
        spawnDemonNearTile(targetShip, px, py, DOOM_IMP_ID, false, true);
        if (Game.random.nextBoolean()) {
            spawnDemonNearTile(targetShip, px, py, DOOM_PINKY_ID, false, true);
        } else {
            spawnDemonNearTile(targetShip, px, py, DOOM_CACODEMON_ID, false, true);
        }

        HellVisionTracker.markPortalActivityVision(targetShip, 35.0f);

        String arrivalMsg = targetShip.isPlayerShip()
                ? "PORTAL DO INFERNO ABERTO A BORDO! [Destrua antes que vire Gore Nest!]"
                : "PORTAL DO INFERNO ABERTO! [Infestacao invadindo nova nave!]";
        showFloatingAtShipTile(targetShip, px, py, arrivalMsg, COLOR_HELL_ALERT);
    }

    private static Ship selectCrossShipPortalTarget(Ship sourceShip) {
        World world = sourceShip.getWorld();
        if (world == null) {
            return null;
        }
        Array<Ship> ships = world.getShips();
        if (ships == null || ships.size <= 1) {
            return null;
        }

        List<Ship> emptyDerelicts = new ArrayList<Ship>();
        List<Ship> occupiedNpcShips = new ArrayList<Ship>();
        Ship candidatePlayerShip = null;

        for (int i = 0; i < ships.size; i++) {
            Ship s = ships.get(i);
            if (s == null || s == sourceShip || s.isJumping() || s.isClaimable() || s.isStation()) {
                continue;
            }
            if (hasGoreNestOrPortalOnShip(s)) {
                continue;
            }
            if (s.isPlayerShip()) {
                if (DoomHellConfig.isAllowPortalsToPlayerShip()) {
                    candidatePlayerShip = s;
                }
            } else if (hasAnyLivingHumansOnShip(s)) {
                occupiedNpcShips.add(s);
            } else {
                emptyDerelicts.add(s);
            }
        }

        // 1. Rare roll for invading the Player's occupied ship (default 5% - NEVER forced to 100%!)
        if (candidatePlayerShip != null) {
            int playerChance = DoomHellConfig.getPlayerShipPortalWeight();
            if (playerChance > 0 && Game.random.nextInt(100) < playerChance) {
                return candidatePlayerShip;
            }
        }

        // 2. Strongly prefer uninfested empty derelicts first
        if (!emptyDerelicts.isEmpty()) {
            return emptyDerelicts.get(Game.random.nextInt(emptyDerelicts.size()));
        }

        // 3. Low-probability roll for invading an already-occupied NPC ship (default 8%!)
        if (!occupiedNpcShips.isEmpty()) {
            int npcChance = DoomHellConfig.getOccupiedNpcPortalChance();
            if (npcChance > 0 && Game.random.nextInt(100) < npcChance) {
                return occupiedNpcShips.get(Game.random.nextInt(occupiedNpcShips.size()));
            }
        }
        return null;
    }

    /**
     * Evaluates newly encountered Derelicts AND active NPC Ships once room detection finishes.
     */
    private static void maybeEvaluateShipForInitialInfestation(Ship ship) {
        synchronized (EVALUATED_SHIPS) {
            if (EVALUATED_SHIPS.contains(ship)) {
                return;
            }
        }

        ShipHelper.RoomDetectData roomDetect = ship.getRoomDetectData();
        if (roomDetect == null || !roomDetect.roomDetectDone()) {
            return;
        }
        Environment.GasMap gasMap = ship.getCurrentGasMap();
        byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
        if (hullMap == null) {
            return;
        }

        synchronized (EVALUATED_SHIPS) {
            if (!EVALUATED_SHIPS.add(ship)) {
                return;
            }
        }

        if (hasAnyDoomEntities(ship)) {
            return;
        }

        // Case A: Active NPC Ship arriving in / inhabiting the sector
        if (!ship.isDerelict()) {
            if (ship.isStation()) {
                return;
            }
            Array<Character> crew = ship.getCharacters();
            if (crew == null || crew.size < 2) {
                return;
            }
            int npcChance = DoomHellConfig.getNpcShipInfestationChance();
            if (npcChance > 0 && Game.random.nextInt(100) < npcChance) {
                seedHellOutbreakOnActiveNpcShip(ship, hullMap);
            }
            return;
        }

        // Case B: Unexplored Derelict (never re-infest derelicts already explored by player!)
        if (!ship.isUnexplored()) {
            return;
        }

        Array<Monster> monsters = ship.getMonsters();
        boolean hasVanillaAliens = false;
        if (monsters != null) {
            for (int i = 0; i < monsters.size; i++) {
                Monster m = monsters.get(i);
                if (m != null && m.isAlive() && isVanillaAlienId(m.getLibraryEntityId())) {
                    hasVanillaAliens = true;
                    break;
                }
            }
        }

        if (hasVanillaAliens) {
            int convertChance = DoomHellConfig.getConvertAlienDerelictChance();
            if (convertChance > 0 && Game.random.nextInt(100) < convertChance) {
                convertVanillaAliensToDoomLegions(ship);
            }
            return;
        }

        Array<Character> chars = ship.getCharacters();
        if (chars != null && chars.size > 0) {
            return;
        }
        Array<Robot> robots = ship.getRobots();
        if (robots != null && robots.size > 0) {
            return;
        }

        int emptyChance = DoomHellConfig.getEmptyDerelictHellChance();
        if (emptyChance > 0 && Game.random.nextInt(100) < emptyChance) {
            seedFreshDoomInfestationOnDerelict(ship, hullMap);
        }
    }

    private static void seedHellOutbreakOnActiveNpcShip(Ship npcShip, byte[][] hullMap) {
        int[] tile = findInteriorWalkableTile(npcShip, hullMap, true);
        if (tile == null) {
            return;
        }
        int tx = tile[0];
        int ty = tile[1];
        // Spawn an active Hell Rift Portal + Demons inside the NPC ship so an epic internal battle begins!
        Monster portal = spawnMonsterExact(npcShip, tx, ty, DOOM_HELL_PORTAL_ID, false, true);
        if (portal != null) {
            spawnDemonNearTile(npcShip, tx, ty, DOOM_IMP_ID, false, true);
            spawnDemonNearTile(npcShip, tx, ty, DOOM_PINKY_ID, false, true);
            if (Game.random.nextBoolean()) {
                spawnDemonNearTile(npcShip, tx, ty, DOOM_CACODEMON_ID, false, true);
            }
            HellVisionTracker.markPortalActivityVision(npcShip, 30.0f);
            showFloatingAtShipTile(
                    npcShip, tx, ty, "SURTO INFERNAL DETECTADO EM NAVE NPC!", COLOR_HELL_ALERT);
        }
    }

    /**
     * Checks if an active NPC ship's crew has been completely wiped out by Doom Demons.
     * When that happens, the ship falls to Hell: cancels jump, becomes an Infested Derelict,
     * and anchors a full Gore Nest so it begins projecting portals to other ships!
     */
    private static void checkNpcShipOverrunByHell(Ship ship, float dt) {
        if (ship.isDerelict() || ship.isPlayerShip()) {
            return;
        }
        Float timerObj = OVERRUN_CHECK_TIMERS.get(ship);
        float t = (timerObj != null) ? (timerObj.floatValue() - dt) : 1.5f;
        if (t > 0.0f) {
            OVERRUN_CHECK_TIMERS.put(ship, Float.valueOf(t));
            return;
        }
        OVERRUN_CHECK_TIMERS.put(ship, Float.valueOf(2.0f));

        if (!hasAnyDoomEntities(ship)) {
            return;
        }
        if (hasAnyLivingHumansOnShip(ship)) {
            return;
        }

        // All living crew on this NPC ship were slaughtered by Demons!
        FactionUtils.FactionSide owner = ship.getCurrentOwnerSide();
        if (owner == null || owner == FactionUtils.FactionSide.Player) {
            return;
        }

        ship.setCannotBeMadeToDerelictTime(0.0f);
        boolean abandoned = ship.abandon(owner, false, false);
        if (abandoned) {
            try {
                if (GUI.instance != null) {
                    GUI.instance.refreshSectorContent();
                }
            } catch (Throwable ignored) {
            }

            // Ensure the conquered ship now hosts a full Gore Nest!
            if (!hasLivingDemonOfType(ship, DOOM_GORE_NEST_ID)) {
                Environment.GasMap gasMap = ship.getCurrentGasMap();
                byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
                if (hullMap != null) {
                    int[] nestPos = findInteriorWalkableTile(ship, hullMap, true);
                    if (nestPos != null) {
                        spawnMonsterExact(ship, nestPos[0], nestPos[1], DOOM_GORE_NEST_ID, false, true);
                        showFloatingAtShipTile(
                                ship,
                                nestPos[0],
                                nestPos[1],
                                "NAVE CONQUISTADA PELO INFERNO! [Gore Nest Ativo!]",
                                COLOR_HELL_ALERT);
                    }
                }
            }
            HellVisionTracker.markPortalActivityVision(ship, 25.0f);
        }
    }

    private static void runGoreSpreadAndClaimedArea(
            MonsterAI.HiveAI hiveAi,
            Ship ship,
            int nx,
            int ny,
            float elapsed,
            boolean allowClaimedZone) {
        try {
            // Spread DOOM crimson blood/gore veins instead of AlienWallSpreader slime!
            paintHellBloodCluster(ship, nx, ny, 8);

            if (allowClaimedZone
                    && ship.isDerelict()
                    && hiveAreaMakerField != null
                    && areaMakerCanMakeMethod != null
                    && areaMakerUpdateMethod != null
                    && areaMakerIsDoneMethod != null) {
                Object maker = hiveAreaMakerField.get(hiveAi);
                if (maker == null) {
                    maker = areaMakerCanMakeMethod.invoke(
                            null, new Object[] { Integer.valueOf(nx), Integer.valueOf(ny), ship });
                    hiveAreaMakerField.set(hiveAi, maker);
                }
                if (maker != null) {
                    areaMakerUpdateMethod.invoke(maker, new Object[] { Float.valueOf(elapsed) });
                    Boolean isDone = (Boolean) areaMakerIsDoneMethod.invoke(maker, new Object[0]);
                    if (isDone != null && isDone.booleanValue()) {
                        hiveAreaMakerField.set(hiveAi, null);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void paintHellBloodCluster(Ship ship, int cx, int cy, int maxRadius) {
        try {
            Environment.EnvironmentMap envMap = ship.getEnvironmentMap();
            Environment.GasMap gasMap = ship.getCurrentGasMap();
            byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
            if (envMap == null || hullMap == null) {
                return;
            }
            for (int k = 0; k < 2; k++) {
                int dx = Game.random.nextInt(maxRadius * 2 + 1) - maxRadius;
                int dy = Game.random.nextInt(maxRadius * 2 + 1) - maxRadius;
                if (dx * dx + dy * dy > maxRadius * maxRadius) {
                    continue;
                }
                int tx = cx + dx;
                int ty = cy + dy;
                if (ty < 1 || ty >= hullMap.length - 1 || tx < 1 || tx >= hullMap[ty].length - 1) {
                    continue;
                }
                if (hullMap[ty][tx] == 3 || ship.isSpace(tx, ty)) {
                    continue;
                }
                if (ship.getFloorAt(tx, ty) != null || ship.getWallAt(tx, ty) != null) {
                    envMap.incrementBloodType(
                            tx, ty, Environment.EnvironmentMap.EnvType.Blood, COLOR_HELL_GORE_BLOOD);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Wipes all vanilla Alien Hive floor/wall slime (EnvType.Alien) and replaces empty Alien cocoons/eggs
     * with DOOM Skull Totems & Obsidian Hellfire Braziers so DOOM infestations look 100% distinct from Aliens!
     */
    private static void purgeAlienTracesOnDoomShip(Ship ship) {
        if (ship == null || hasLivingDemonOfType(ship, VANILLA_HIVE_ID)) {
            return;
        }
        try {
            Environment.EnvironmentMap envMap = ship.getEnvironmentMap();
            int sizeX = ship.getSizeX();
            int sizeY = ship.getSizeY();
            List<int[]> removedAlienSpots = new ArrayList<int[]>();

            for (int y = 0; y < sizeY; y++) {
                for (int x = 0; x < sizeX; x++) {
                    if (envMap != null
                            && envMap.getType(x, y, Environment.EnvironmentMap.EnvType.Alien) > 0) {
                        envMap.clearValue(x, y, Environment.EnvironmentMap.EnvType.Alien);
                        if (!ship.isSpace(x, y) && Game.random.nextFloat() < 0.45f) {
                            envMap.incrementBloodType(
                                    x, y, Environment.EnvironmentMap.EnvType.Blood, COLOR_HELL_GORE_BLOOD);
                        }
                    }

                    WorldObject wo = ship.getWorldObjectAt(x, y);
                    if (wo != null && !ship.characterAt(x, y)) {
                        int meId = wo.getMeId();
                        if (meId == VANILLA_ME_WALL_COCOON
                                || meId == VANILLA_ME_DECO_EGG
                                || meId == VANILLA_ME_PREHIVE) {
                            removeWorldObjectCleanly(ship, wo);
                            removedAlienSpots.add(new int[] { x, y });
                        }
                    }
                }
            }

            if (!removedAlienSpots.isEmpty() && SpaceHaven.library != null) {
                for (int i = 0; i < removedAlienSpots.size(); i++) {
                    int[] pos = removedAlienSpots.get(i);
                    int propId;
                    if (i % 3 == 0) {
                        propId = Game.random.nextBoolean() ? ME_HELL_TOTEM_ID : ME_HELL_BRAZIER_ID;
                    } else {
                        propId = DOOM_FLOOR_DECAL_IDS[Game.random.nextInt(DOOM_FLOOR_DECAL_IDS.length)];
                    }
                    MultiElement me = SpaceHaven.library.getMultiElementById(propId);
                    if (me != null && ship.getWorldObjectAt(pos[0], pos[1]) == null) {
                        HabitatBuilder.addMultiElement(me, pos[0], pos[1], Enums.Rotation.R0, ship, true);
                    }
                }
                ship.initWorldElements(true);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void removeWorldObjectCleanly(Ship ship, WorldObject wo) {
        try {
            ElementLink link = wo.getElementLink();
            if (link != null && link.getElements() != null) {
                Array<WorldElement> elems = link.getElements();
                List<WorldElement> copy = new ArrayList<WorldElement>(elems.size);
                for (int i = 0; i < elems.size; i++) {
                    WorldElement el = elems.get(i);
                    if (el != null) {
                        copy.add(el);
                    }
                }
                for (int i = 0; i < copy.size(); i++) {
                    WorldElement el = copy.get(i);
                    ship.removeElement(el, el.getGridX(), el.getGridY());
                }
            }
            ship.removeElement(wo, wo.getGridX(), wo.getGridY());
        } catch (Throwable ignored) {
        }
    }

    private static void convertVanillaAliensToDoomLegions(Ship ship) {
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null || monsters.size == 0) {
            return;
        }

        List<Monster> toReplace = new ArrayList<Monster>(monsters.size);
        for (int i = 0; i < monsters.size; i++) {
            Monster m = monsters.get(i);
            if (m != null && m.isAlive() && isVanillaAlienId(m.getLibraryEntityId())) {
                toReplace.add(m);
            }
        }
        if (toReplace.isEmpty()) {
            return;
        }

        boolean spawnedBaron = false;
        boolean spawnedNest = false;
        int convertedMobileCount = 0;
        for (int i = 0; i < toReplace.size(); i++) {
            Monster oldAlien = toReplace.get(i);
            int cid = oldAlien.getLibraryEntityId();
            int gx = oldAlien.getGridX();
            int gy = oldAlien.getGridY();
            boolean wasDormant = oldAlien.isDormant();

            removeMonsterSilently(ship, oldAlien);

            if (cid == VANILLA_HIVE_ID) {
                spawnMonsterExact(ship, gx, gy, DOOM_GORE_NEST_ID, false, false);
                spawnedNest = true;
            } else if (cid == VANILLA_HAULER_ID) {
                int newId;
                if (!spawnedBaron && Game.random.nextFloat() < 0.45f) {
                    newId = DOOM_BARON_ID;
                    spawnedBaron = true;
                } else {
                    newId = DOOM_PINKY_ID;
                }
                spawnMonsterExact(ship, gx, gy, newId, wasDormant, false);
                convertedMobileCount++;
            } else if (cid == VANILLA_CRAWLER_ID) {
                int newId = (Game.random.nextFloat() < 0.32f) ? DOOM_CACODEMON_ID : DOOM_IMP_ID;
                spawnMonsterExact(ship, gx, gy, newId, wasDormant, false);
                convertedMobileCount++;
            } else if (cid == VANILLA_EGG1_ID || cid == VANILLA_EGG2_ID) {
                if (!spawnedNest) {
                    spawnMonsterExact(ship, gx, gy, DOOM_GORE_NEST_ID, false, false);
                    spawnedNest = true;
                } else if (convertedMobileCount < DoomHellConfig.getMaxDemonsPerGoreNest()
                        && Game.random.nextFloat() < 0.45f) {
                    int newId = (Game.random.nextFloat() < 0.30f) ? DOOM_PINKY_ID : DOOM_IMP_ID;
                    spawnMonsterExact(ship, gx, gy, newId, true, false);
                    convertedMobileCount++;
                }
            }
        }
        purgeAlienTracesOnDoomShip(ship);
    }

    private static void seedFreshDoomInfestationOnDerelict(Ship ship, byte[][] hullMap) {
        int[] nestTile = findInteriorWalkableTile(ship, hullMap, true);
        if (nestTile == null) {
            return;
        }
        int nx = nestTile[0];
        int ny = nestTile[1];
        Monster nest = spawnMonsterExact(ship, nx, ny, DOOM_GORE_NEST_ID, false, false);
        if (nest == null) {
            return;
        }
        spawnDemonNearTile(ship, nx, ny, DOOM_IMP_ID, true, false);
        spawnDemonNearTile(ship, nx, ny, DOOM_IMP_ID, true, false);
        spawnDemonNearTile(ship, nx, ny, DOOM_PINKY_ID, true, false);
        if (Game.random.nextFloat() < 0.65f) {
            spawnDemonNearTile(ship, nx, ny, DOOM_CACODEMON_ID, true, false);
        }
        if (Game.random.nextFloat() < 0.35f) {
            spawnDemonNearTile(ship, nx, ny, DOOM_BARON_ID, true, false);
        }
    }

    /**
     * Drives real-time flying Fireball & Hell-Plasma projectiles for Imps, Cacodemons, and Barons of Hell.
     */
    private static void updateDemonRangedAttacksOnShip(Ship ship, float dt) {
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null || monsters.size == 0 || SpaceHaven.library == null || Game.library == null) {
            return;
        }

        for (int i = 0; i < monsters.size; i++) {
            Monster demon = monsters.get(i);
            if (demon == null || !demon.isAlive() || demon.isDormant() || demon.isFloatingInSpace()) {
                continue;
            }
            int cid = demon.getLibraryEntityId();
            if (cid != DOOM_IMP_ID && cid != DOOM_CACODEMON_ID && cid != DOOM_BARON_ID) {
                continue;
            }

            Float cdObj = RANGED_COOLDOWNS.get(demon);
            float cd = (cdObj != null) ? (cdObj.floatValue() - dt) : (0.8f + Game.random.nextFloat() * 1.4f);
            if (cd > 0.0f) {
                RANGED_COOLDOWNS.put(demon, Float.valueOf(cd));
                continue;
            }

            Targetable target = findRangedTargetForDemon(ship, demon, cid);
            if (target == null || !target.isAlive()) {
                RANGED_COOLDOWNS.put(demon, Float.valueOf(0.75f));
                continue;
            }

            int mx = demon.getGridX();
            int my = demon.getGridY();
            int tx = target.getGridX();
            int ty = target.getGridY();
            int dx = tx - mx;
            int dy = ty - my;
            int dist2 = dx * dx + dy * dy;

            int maxRange = (cid == DOOM_IMP_ID) ? 10 : ((cid == DOOM_CACODEMON_ID) ? 12 : 14);
            if (dist2 < 4 || dist2 > maxRange * maxRange) {
                RANGED_COOLDOWNS.put(demon, Float.valueOf(0.55f));
                continue;
            }

            GameTargets gt = ship.getGameTargets();
            if (gt == null) {
                continue;
            }
            GameTargets.RayCast rc = gt.isVisible(tx, ty, mx, my, maxRange);
            if (rc == null || !rc.hitTarget || rc.hitsWall) {
                RANGED_COOLDOWNS.put(demon, Float.valueOf(0.70f));
                continue;
            }

            if (launchDemonProjectile(ship, demon, target, cid)) {
                float nextCd;
                if (cid == DOOM_IMP_ID) {
                    nextCd = 2.8f + Game.random.nextFloat() * 1.1f;
                } else if (cid == DOOM_CACODEMON_ID) {
                    nextCd = 3.1f + Game.random.nextFloat() * 1.2f;
                } else {
                    nextCd = 2.9f + Game.random.nextFloat() * 1.1f;
                }
                RANGED_COOLDOWNS.put(demon, Float.valueOf(nextCd));
            } else {
                RANGED_COOLDOWNS.put(demon, Float.valueOf(1.2f));
            }
        }
    }

    private static Targetable findRangedTargetForDemon(Ship ship, Monster demon, int cid) {
        BaseAI ai = demon.getAi();
        if (ai instanceof BaseDerelictEnemyAI && aiTargetField != null) {
            try {
                Object t = aiTargetField.get(ai);
                if (t instanceof Targetable && ((Targetable) t).isAlive()) {
                    return (Targetable) t;
                }
            } catch (Throwable ignored) {
            }
        }

        int mx = demon.getGridX();
        int my = demon.getGridY();
        int maxR = (cid == DOOM_IMP_ID) ? 10 : ((cid == DOOM_CACODEMON_ID) ? 12 : 14);
        int maxR2 = maxR * maxR;
        FactionUtils.FactionSide demonSide = demon.getTargetableSide();

        Targetable best = null;
        int bestD2 = Integer.MAX_VALUE;

        Array<Character> chars = ship.getCharacters();
        if (chars != null) {
            for (int i = 0; i < chars.size; i++) {
                Character c = chars.get(i);
                if (c == null || !c.isAlive() || c.isInStasis() || c.isFloatingInSpace()) {
                    continue;
                }
                if (c.getCurrentTask() != null
                        && c.getCurrentTask().task != null
                        && c.getCurrentTask().task.isCocooned()) {
                    continue;
                }
                if (demonSide != null && !demonSide.isEnemy(c.getTargetableSide())) {
                    continue;
                }
                int dx = c.getGridX() - mx;
                int dy = c.getGridY() - my;
                int d2 = dx * dx + dy * dy;
                if (d2 >= 4 && d2 <= maxR2 && d2 < bestD2) {
                    bestD2 = d2;
                    best = c;
                }
            }
        }

        Array<Robot> robots = ship.getRobots();
        if (robots != null) {
            for (int i = 0; i < robots.size; i++) {
                Robot r = robots.get(i);
                if (r == null || !r.isAlive() || r.outOfEnergy() || r.isDormant() || r.isFloatingInSpace()) {
                    continue;
                }
                if (demonSide != null && !demonSide.isEnemy(r.getTargetableSide())) {
                    continue;
                }
                int dx = r.getGridX() - mx;
                int dy = r.getGridY() - my;
                int d2 = dx * dx + dy * dy;
                if (d2 >= 4 && d2 <= maxR2 && d2 < bestD2) {
                    bestD2 = d2;
                    best = r;
                }
            }
        }
        return best;
    }

    private static boolean launchDemonProjectile(
            Ship ship, Monster demon, Targetable target, int cid) {
        try {
            String projAid;
            int expId;
            float speed;
            int accuracy;
            if (cid == DOOM_IMP_ID) {
                projAid = "impFireballProj";
                expId = EXP_IMP_FIREBALL_ID;
                speed = 11.5f;
                accuracy = 82;
            } else if (cid == DOOM_CACODEMON_ID) {
                projAid = "cacoPlasmaProj";
                expId = EXP_CACO_PLASMA_ID;
                speed = 10.8f;
                accuracy = 86;
            } else {
                projAid = "baronPlasmaProj";
                expId = EXP_BARON_PLASMA_ID;
                speed = 13.0f;
                accuracy = 90;
            }

            Animation anim = Game.library.getAnimation(projAid);
            ExplosionHelper.AbsExplosion exp = SpaceHaven.library.getExplosionById(expId);
            if (anim == null || exp == null) {
                return false;
            }

            float sx = demon.getGridFloatXpos();
            float sy = demon.getGridFloatYpos();
            float tx = target.getGridFloatXpos();
            float ty = target.getGridFloatYpos();

            Projectile proj = new Projectile(speed, 1);
            proj.reset();
            proj.setShip(ship);
            proj.setHost(null, sx, sy, ship, false);
            proj.setStart(demon.getGridX(), demon.getGridY());
            proj.setSide(FactionUtils.FactionSide.Monster);
            proj.setAnim(anim);
            proj.setFullLight();
            proj.setOffset(0.0f, (cid == DOOM_CACODEMON_ID) ? 24.0f : 18.0f, 22.0f);
            proj.setTarget(tx, ty, accuracy);
            proj.setZSpeed(0.0f);
            proj.setMaxAliveTime(3.2f);
            proj.setExplosion(exp);

            Effect hitFx = SpaceHaven.library.getEffectById(FX_HELLFIRE_PORTAL);
            if (hitFx != null) {
                proj.setEffectOnHit(hitFx);
            }

            ship.addProjectile(proj);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Fallback spontaneous Hell Rift event when a sector has NO active Gore Nest yet
     * (can ignite a brand-new sector outbreak!).
     */
    private static void updateSectorFallbackHellRifts(World world, float dt) {
        float interval = DoomHellConfig.getHellRiftIntervalSec();
        if (interval <= 0.0f) {
            return;
        }
        Array<Ship> ships = world.getShips();
        if (ships == null || ships.size == 0) {
            return;
        }

        // If any ship in the sector ALREADY has a Gore Nest, let that Gore Nest drive Cross-Ship Portals!
        for (int i = 0; i < ships.size; i++) {
            Ship s = ships.get(i);
            if (s != null && s.isPlayerShip() && s.isJumping()) {
                return;
            }
            if (s != null && hasLivingDemonOfType(s, DOOM_GORE_NEST_ID)) {
                return;
            }
        }

        SectorRiftState state;
        synchronized (WORLD_RIFT_STATES) {
            state = WORLD_RIFT_STATES.get(world);
            if (state == null) {
                state = new SectorRiftState();
                state.riftCountdown = interval * (0.75f + Game.random.nextFloat() * 0.5f);
                WORLD_RIFT_STATES.put(world, state);
            }
        }

        Object curSector = null;
        try {
            if (world.getStarMap() != null) {
                curSector = world.getStarMap().getPlayerAt();
            }
        } catch (Throwable ignored) {
        }
        if (curSector != null && curSector != state.lastSectorMarker) {
            state.lastSectorMarker = curSector;
            state.riftCountdown = interval * (0.65f + Game.random.nextFloat() * 0.6f);
            return;
        }

        state.riftCountdown -= dt;
        if (state.riftCountdown > 0.0f) {
            return;
        }
        state.riftCountdown = interval * (0.80f + Game.random.nextFloat() * 0.50f);

        List<Ship> emptyDerelicts = new ArrayList<Ship>();
        List<Ship> occupiedNpcShips = new ArrayList<Ship>();
        Ship playerShip = null;
        for (int i = 0; i < ships.size; i++) {
            Ship s = ships.get(i);
            if (s == null || s.isJumping() || s.isClaimable() || s.isStation() || hasGoreNestOrPortalOnShip(s)) {
                continue;
            }
            if (s.isPlayerShip()) {
                playerShip = s;
            } else if (hasAnyLivingHumansOnShip(s)) {
                occupiedNpcShips.add(s);
            } else {
                emptyDerelicts.add(s);
            }
        }

        Ship chosen = null;
        if (!emptyDerelicts.isEmpty()) {
            chosen = emptyDerelicts.get(Game.random.nextInt(emptyDerelicts.size()));
        } else if (!occupiedNpcShips.isEmpty()
                && Game.random.nextInt(100) < DoomHellConfig.getOccupiedNpcPortalChance()) {
            chosen = occupiedNpcShips.get(Game.random.nextInt(occupiedNpcShips.size()));
        } else if (playerShip != null
                && DoomHellConfig.isAllowPortalsToPlayerShip()
                && Game.random.nextInt(100) < DoomHellConfig.getPlayerShipPortalWeight()) {
            chosen = playerShip;
        }

        if (chosen != null) {
            deliverCrossShipHellPortal(chosen, chosen.getSizeX() / 2, chosen.getSizeY() / 2);
        }
    }

    /**
     * Spawns Argent Energy / Hyperium / Energy Cell / Bio Matter spoils when a Doom Demon, Portal, or Gore Nest dies.
     */
    public static void onBeforeMonsterDied(Monster monster) {
        if (monster == null || !monster.isAlive() || !DoomHellConfig.isEnableArgentLootDrops()) {
            return;
        }
        int cid = monster.getLibraryEntityId();
        if (!isDoomEntityId(cid)) {
            return;
        }
        synchronized (LOOT_DROPPED_DEMONS) {
            if (!LOOT_DROPPED_DEMONS.add(monster)) {
                return;
            }
        }

        Entity.EntityWorldElement wa = monster.getWa();
        Ship ship = (wa != null) ? wa.getShip() : null;
        if (ship == null) {
            return;
        }
        int gx = monster.getGridX();
        int gy = monster.getGridY();
        if (ship.isSpace(gx, gy) || ship.isWall(gx, gy)) {
            return;
        }

        try {
            String lootLabel = null;
            if (cid == DOOM_IMP_ID) {
                if (Game.random.nextInt(100) < 55) {
                    int prod = Game.random.nextBoolean() ? PROD_ENERGIUM : PROD_BIO_MATTER;
                    ship.createElementaryItem(prod, gx, gy, 1, true);
                    lootLabel = "+ Essencia Infernal";
                }
            } else if (cid == DOOM_PINKY_ID) {
                if (Game.random.nextInt(100) < 70) {
                    int prod = (Game.random.nextFloat() < 0.45f) ? PROD_ENERGY_CELL : PROD_BIO_MATTER;
                    ship.createElementaryItem(prod, gx, gy, 1, true);
                    lootLabel = "+ Energia Argent";
                }
            } else if (cid == DOOM_CACODEMON_ID) {
                if (Game.random.nextInt(100) < 80) {
                    int prod = Game.random.nextBoolean() ? PROD_ENERGY_CELL : PROD_HYPERIUM;
                    ship.createElementaryItem(prod, gx, gy, 1, true);
                    lootLabel = "+ Cristal Argent";
                }
            } else if (cid == DOOM_BARON_ID) {
                ship.createElementaryItem(PROD_HYPERIUM, gx, gy, 1, true);
                int bonus = Game.random.nextBoolean() ? PROD_ENERGY_BLOCK : PROD_ENERGY_ROD;
                ship.createElementaryItem(bonus, gx, gy, 1, true);
                lootLabel = "+ RELIQUIA ARGENT (Baron of Hell)!";
            } else if (cid == DOOM_HELL_PORTAL_ID) {
                ship.createElementaryItem(PROD_ENERGY_CELL, gx, gy, 1, true);
                ship.createElementaryItem(PROD_HYPERIUM, gx, gy, 1, true);
                lootLabel = "PORTAL DO INFERNO SELADO! [+ Energia Argent]";
            } else if (cid == DOOM_GORE_NEST_ID) {
                ship.createElementaryItem(PROD_HYPERFUEL, gx, gy, 1, true);
                ship.createElementaryItem(PROD_ENERGY_BLOCK, gx, gy, 1, true);
                ship.createElementaryItem(PROD_HYPERIUM, gx, gy, 1, true);
                lootLabel = "GORE NEST DESTRUIDO! [+ Nucleo Argent Puro]";
            }

            if (lootLabel != null) {
                showFloatingAtShipTile(ship, gx, gy, lootLabel, COLOR_ARGENT_LOOT);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void showFloatingAtShipTile(Ship ship, int gx, int gy, String text, Color color) {
        if (ship == null || text == null || ship.getWorld() == null) {
            return;
        }
        int wgx = ship.getShipGridX() + gx;
        int wgy = ship.getShipGridY() + gy;
        Vector2 iso = GridUtils.toIsometric((float) wgx, (float) wgy);
        if (iso != null) {
            ship.getWorld().addFloatingText(iso.x, iso.y + 40.0f, text, color);
        }
    }

    private static int rollGoreNestDemonType(Ship ship) {
        float r = Game.random.nextFloat();
        if (r < 0.45f) {
            return DOOM_IMP_ID;
        }
        if (r < 0.72f) {
            return DOOM_PINKY_ID;
        }
        if (r < 0.91f) {
            return DOOM_CACODEMON_ID;
        }
        if (!hasLivingDemonOfType(ship, DOOM_BARON_ID)) {
            return DOOM_BARON_ID;
        }
        return DOOM_CACODEMON_ID;
    }

    private static Monster spawnDemonNearTile(
            Ship ship, int cx, int cy, int monsterId, boolean dormant, boolean playPortalFx) {
        Environment.GasMap gasMap = ship.getCurrentGasMap();
        byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
        if (hullMap == null) {
            return null;
        }
        List<int[]> candidates = new ArrayList<int[]>();
        for (int dy = -3; dy <= 3; dy++) {
            int ty = cy + dy;
            if (ty < 0 || ty >= hullMap.length) {
                continue;
            }
            for (int dx = -3; dx <= 3; dx++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                int tx = cx + dx;
                if (tx < 0 || tx >= hullMap[ty].length) {
                    continue;
                }
                if (isWalkableForDemonSpawn(ship, hullMap, tx, ty)) {
                    candidates.add(new int[] { tx, ty });
                }
            }
        }
        int sx = cx;
        int sy = cy;
        if (!candidates.isEmpty()) {
            int[] pick = candidates.get(Game.random.nextInt(candidates.size()));
            sx = pick[0];
            sy = pick[1];
        }
        return spawnMonsterExact(ship, sx, sy, monsterId, dormant, playPortalFx);
    }

    private static boolean spawnHellInfestationPropNear(
            Ship ship, int cx, int cy, int multiElementId, int minRadius, int maxRadius) {
        if (ship == null || SpaceHaven.library == null) {
            return false;
        }
        try {
            MultiElement me = SpaceHaven.library.getMultiElementById(multiElementId);
            if (me == null) {
                return false;
            }
            Environment.GasMap gasMap = ship.getCurrentGasMap();
            byte[][] hullMap = (gasMap != null) ? gasMap.getHullMap() : null;
            if (hullMap == null) {
                return false;
            }
            int minR2 = minRadius * minRadius;
            int maxR2 = maxRadius * maxRadius;
            List<int[]> candidates = new ArrayList<int[]>();
            for (int dy = -maxRadius; dy <= maxRadius; dy++) {
                int ty = cy + dy;
                if (ty < 1 || ty >= hullMap.length - 1) {
                    continue;
                }
                for (int dx = -maxRadius; dx <= maxRadius; dx++) {
                    int d2 = dx * dx + dy * dy;
                    if (d2 < minR2 || d2 > maxR2) {
                        continue;
                    }
                    int tx = cx + dx;
                    if (tx < 1 || tx >= hullMap[ty].length - 1) {
                        continue;
                    }
                    if (!isWalkableIndoorFloor(ship, hullMap, tx, ty)) {
                        continue;
                    }
                    if (ship.getBluePrintAt(tx, ty) != null) {
                        continue;
                    }
                    // Never block adjacent doors with a Skull Totem
                    if (ship.getDoorAt(tx + 1, ty) != null
                            || ship.getDoorAt(tx - 1, ty) != null
                            || ship.getDoorAt(tx, ty + 1) != null
                            || ship.getDoorAt(tx, ty - 1) != null) {
                        continue;
                    }
                    candidates.add(new int[] { tx, ty });
                }
            }
            if (candidates.isEmpty()) {
                return false;
            }
            int[] pick = candidates.get(Game.random.nextInt(candidates.size()));
            HabitatBuilder.addMultiElement(me, pick[0], pick[1], Enums.Rotation.R0, ship, true);
            ship.initWorldElements(true);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static Monster spawnMonsterExact(
            Ship ship, int gx, int gy, int monsterId, boolean dormant, boolean playPortalFx) {
        if (ship == null || SpaceHaven.library == null) {
            return null;
        }
        try {
            Monster m = SpaceHaven.library.getMonster(monsterId);
            if (m == null) {
                return null;
            }
            m.setPos(gx, gy);
            m.setAi(ship);
            m.makeRandomColor();
            m.init();
            m.setSide(FactionUtils.FactionSide.Monster, null);
            ship.addMonster(m);
            ship.initEntity(m);
            if (dormant) {
                m.setDormant(true);
            }
            if (playPortalFx) {
                Effect portalFx = SpaceHaven.library.getEffectById(FX_HELLFIRE_PORTAL);
                if (portalFx != null) {
                    portalFx.add(ship, gx, gy);
                }
                Effect goreFx = SpaceHaven.library.getEffectById(FX_GORE_BURST);
                if (goreFx != null) {
                    goreFx.add(ship, gx, gy);
                }
            }
            return m;
        } catch (Throwable t) {
            System.err.println("[DoomHellInvasion] Failed to spawn demon " + monsterId + ": " + t);
            return null;
        }
    }

    private static void removeMonsterSilently(Ship ship, Monster m) {
        try {
            Entity.EntityWorldElement wa = m.getWa();
            if (wa != null) {
                ship.removeMovable(wa, wa.getGridX(), wa.getGridY());
            }
            Array<Monster> list = ship.getMonsters();
            if (list != null) {
                list.removeValue(m, true);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int[] findNearestWalkableTile(
            Ship ship, byte[][] hullMap, int cx, int cy, int maxRadius) {
        int bestX = -1;
        int bestY = -1;
        int bestD2 = Integer.MAX_VALUE;
        for (int dy = -maxRadius; dy <= maxRadius; dy++) {
            int ty = cy + dy;
            if (ty < 1 || ty >= hullMap.length - 1) {
                continue;
            }
            for (int dx = -maxRadius; dx <= maxRadius; dx++) {
                int tx = cx + dx;
                if (tx < 1 || tx >= hullMap[ty].length - 1) {
                    continue;
                }
                if (!isWalkableIndoorFloor(ship, hullMap, tx, ty)) {
                    continue;
                }
                int d2 = dx * dx + dy * dy;
                if (d2 < bestD2) {
                    bestD2 = d2;
                    bestX = tx;
                    bestY = ty;
                }
            }
        }
        return (bestX >= 0) ? new int[] { bestX, bestY } : null;
    }

    private static int[] findInteriorWalkableTile(Ship ship, byte[][] hullMap, boolean preferDeepRoom) {
        List<int[]> valid = new ArrayList<int[]>();
        for (int y = 2; y < hullMap.length - 2; y++) {
            byte[] row = hullMap[y];
            if (row == null) {
                continue;
            }
            for (int x = 2; x < row.length - 2; x++) {
                if (!isWalkableIndoorFloor(ship, hullMap, x, y)) {
                    continue;
                }
                if (ship.getDoorAt(x + 1, y) != null
                        || ship.getDoorAt(x - 1, y) != null
                        || ship.getDoorAt(x, y + 1) != null
                        || ship.getDoorAt(x, y - 1) != null) {
                    continue;
                }
                valid.add(new int[] { x, y });
            }
        }
        if (valid.isEmpty()) {
            return null;
        }
        if (!preferDeepRoom) {
            return valid.get(Game.random.nextInt(valid.size()));
        }
        int cx = ship.getSizeX() / 2;
        int cy = ship.getSizeY() / 2;
        int[] best = valid.get(0);
        int bestScore = Integer.MAX_VALUE;
        int samples = Math.min(valid.size(), 16);
        for (int i = 0; i < samples; i++) {
            int[] cand = valid.get(Game.random.nextInt(valid.size()));
            int dx = cand[0] - cx;
            int dy = cand[1] - cy;
            int d2 = dx * dx + dy * dy;
            if (d2 < bestScore) {
                bestScore = d2;
                best = cand;
            }
        }
        return best;
    }

    private static boolean isWalkableForDemonSpawn(Ship ship, byte[][] hullMap, int x, int y) {
        if (y < 0 || y >= hullMap.length || x < 0 || x >= hullMap[y].length) {
            return false;
        }
        if (hullMap[y][x] == 3 || ship.isWall(x, y) || ship.isSpace(x, y) || ship.getDoorAt(x, y) != null) {
            return false;
        }
        if (ship.getFloorAt(x, y) == null && ship.getGroundAt(x, y) == null) {
            return false;
        }
        WorldObject wo = ship.getWorldObjectAt(x, y);
        return wo == null || wo.getWalkGridCost() == 0;
    }

    private static boolean isWalkableIndoorFloor(Ship ship, byte[][] hullMap, int x, int y) {
        if (y < 0 || y >= hullMap.length || x < 0 || x >= hullMap[y].length) {
            return false;
        }
        if (hullMap[y][x] == 3 || ship.isWall(x, y) || ship.isSpace(x, y)) {
            return false;
        }
        if (ship.getFloorAt(x, y) == null && ship.getGroundAt(x, y) == null) {
            return false;
        }
        return ship.getWorldObjectAt(x, y) == null && ship.getDoorAt(x, y) == null;
    }

    private static boolean isVanillaAlienId(int cid) {
        return cid == VANILLA_CRAWLER_ID
                || cid == VANILLA_EGG1_ID
                || cid == VANILLA_HIVE_ID
                || cid == VANILLA_HAULER_ID
                || cid == VANILLA_EGG2_ID;
    }

    private static boolean hasAnyDoomEntities(Ship ship) {
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null) {
            return false;
        }
        for (int i = 0; i < monsters.size; i++) {
            Monster m = monsters.get(i);
            if (m != null && m.isAlive() && isDoomEntityId(m.getLibraryEntityId())) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasGoreNestOrPortalOnShip(Ship ship) {
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null) {
            return false;
        }
        for (int i = 0; i < monsters.size; i++) {
            Monster m = monsters.get(i);
            if (m != null && m.isAlive()) {
                int cid = m.getLibraryEntityId();
                if (cid == DOOM_GORE_NEST_ID || cid == DOOM_HELL_PORTAL_ID) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int countLivingDoomDemonsOnShip(Ship ship) {
        int count = 0;
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null) {
            return 0;
        }
        for (int i = 0; i < monsters.size; i++) {
            Monster m = monsters.get(i);
            if (m != null && m.isAlive() && isDoomMobileDemonId(m.getLibraryEntityId())) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasLivingDemonOfType(Ship ship, int targetCid) {
        Array<Monster> monsters = ship.getMonsters();
        if (monsters == null) {
            return false;
        }
        for (int i = 0; i < monsters.size; i++) {
            Monster m = monsters.get(i);
            if (m != null && m.isAlive() && m.getLibraryEntityId() == targetCid) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasAnyLivingHumansOnShip(Ship ship) {
        Array<Character> chars = ship.getCharacters();
        if (chars == null) {
            return false;
        }
        for (int i = 0; i < chars.size; i++) {
            Character c = chars.get(i);
            if (c != null && c.isAlive() && !c.isInStasis()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBoardedPlayerUnits(Ship ship) {
        Array<Character> chars = ship.getCharacters();
        if (chars != null) {
            for (int i = 0; i < chars.size; i++) {
                Character c = chars.get(i);
                if (c != null && c.isAlive() && c.getControlSide() == FactionUtils.FactionSide.Player) {
                    return true;
                }
            }
        }
        Array<Robot> robots = ship.getRobots();
        if (robots != null) {
            for (int i = 0; i < robots.size; i++) {
                Robot r = robots.get(i);
                if (r != null && r.isAlive() && !r.outOfEnergy()
                        && r.getControlSide() == FactionUtils.FactionSide.Player) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasLiveHostilesToDemonsOnShip(Ship ship) {
        Array<Character> chars = ship.getCharacters();
        if (chars != null) {
            for (int i = 0; i < chars.size; i++) {
                Character c = chars.get(i);
                if (c != null && c.isAlive() && !c.isInStasis()) {
                    return true;
                }
            }
        }
        Array<Robot> robots = ship.getRobots();
        if (robots != null) {
            for (int i = 0; i < robots.size; i++) {
                Robot r = robots.get(i);
                if (r != null && r.isAlive() && !r.outOfEnergy() && !r.isDormant()) {
                    return true;
                }
            }
        }
        return false;
    }
}
