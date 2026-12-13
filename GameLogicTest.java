import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * GameLogicTest class
 * JUnit 5 tests for the pure rules engine behind "Pirate Plunder Chest
 * Hunter". The movement and state logic was lifted out of GamePanel into
 * GameLogic (sailing, facing, firing, damage, level flow, spawn pacing,
 * enemy scaling, camera and collision math) and ReefGrid (reef wall layout,
 * hull/shot blocking and shortest-route steering), so every rule can be
 * exercised tick-by-tick without a window, timer or sprite on screen.
 *
 * @author Purdue CS
 * @version December 12, 2026
 */
public class GameLogicTest {

    // World used by most sailing tests: a 2000 x 2000 px map
    private static final int WW = 2000;
    private static final int WH = 2000;

    private GameLogic logic;

    @BeforeEach
    void setUp() {
        logic = new GameLogic(new Random(42));
    }

    // Small helper: a plain WASD/arrow snapshot (no arrow-only facing)
    private static GameLogic.ShipInput keys(boolean a, boolean d, boolean w, boolean s) {
        return new GameLogic.ShipInput(a, d, w, s, a, d);
    }

    // ---- Ship movement ------------------------------------------------------

    @Nested
    @DisplayName("Ship movement")
    class ShipMovement {

        @Test
        @DisplayName("WASD sails the ship one speed-step per axis")
        void sailFromAppliesEachAxis() {
            double[] pos = GameLogic.sailFrom(500, 500, GameLogic.SHIP_SPEED,
                    keys(true, false, true, false));
            assertEquals(500 - GameLogic.SHIP_SPEED, pos[0], 1e-9);
            assertEquals(500 - GameLogic.SHIP_SPEED, pos[1], 1e-9);

            pos = GameLogic.sailFrom(500, 500, GameLogic.SHIP_SPEED,
                    keys(false, true, false, true));
            assertEquals(500 + GameLogic.SHIP_SPEED, pos[0], 1e-9);
            assertEquals(500 + GameLogic.SHIP_SPEED, pos[1], 1e-9);

            pos = GameLogic.sailFrom(500, 500, GameLogic.SHIP_SPEED, GameLogic.ShipInput.none());
            assertArrayEquals(new double[]{500, 500}, pos, 1e-9);
        }

        @Test
        @DisplayName("moveShip advances the hull from the key snapshot")
        void moveShipStepsInWorld() {
            logic.setShipPos(1000, 1000);
            logic.moveShip(keys(false, true, false, false), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertEquals(1000 + GameLogic.SHIP_SPEED, logic.getShipX(), 1e-9);
            assertEquals(1000, logic.getShipY(), 1e-9);

            logic.moveShip(keys(false, false, false, true), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertEquals(1000 + GameLogic.SHIP_SPEED, logic.getShipX(), 1e-9);
            assertEquals(1000 + GameLogic.SHIP_SPEED, logic.getShipY(), 1e-9);
        }

        @Test
        @DisplayName("Seaweed tangle slows the hull to SLOW_FACTOR of its speed")
        void seaweedSlowdownCutsSpeed() {
            assertEquals(GameLogic.SHIP_SPEED, logic.currentSpeed(), 1e-9);
            logic.tangleSeaweed();
            assertEquals(GameLogic.SLOW_TICKS, logic.getSlowTicks());
            assertEquals(GameLogic.SHIP_SPEED * GameLogic.SLOW_FACTOR,
                    logic.currentSpeed(), 1e-9);

            logic.setShipPos(1000, 1000);
            logic.moveShip(keys(true, false, false, false), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertEquals(1000 - GameLogic.SHIP_SPEED * GameLogic.SLOW_FACTOR,
                    logic.getShipX(), 1e-9);
        }

        @Test
        @DisplayName("The slowdown countdown runs out and full speed returns")
        void slowdownCountsDown() {
            logic.tangleSeaweed();
            for (int i = 0; i < GameLogic.SLOW_TICKS; i++) {
                logic.tickCountdowns();
            }
            assertEquals(0, logic.getSlowTicks());
            assertEquals(GameLogic.SHIP_SPEED, logic.currentSpeed(), 1e-9);
        }

        @Test
        @DisplayName("The hull is clamped inside the map edges")
        void clampsToWorldEdges() {
            logic.setShipPos(10, 10);
            logic.moveShip(keys(true, false, true, false), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertEquals(64, logic.getShipX(), 1e-9); // halfW floor, not negative
            assertEquals(64, logic.getShipY(), 1e-9);

            logic.setShipPos(WW - 10, WH - 10);
            logic.moveShip(keys(false, true, false, true), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertEquals(WW - 64, logic.getShipX(), 1e-9);
            assertEquals(WH - 64, logic.getShipY(), 1e-9);
        }

        @Test
        @DisplayName("A reef ahead stops the crossing axis but slides the hull along it")
        void wallStopsAxisAndSlidesAlongIt() {
            // Vertical reef face: any box reaching x >= 523 overlaps stone
            GameLogic.Blocker wall = (cx, cy, w, h) -> (cx + w / 2) >= 523;
            logic.setShipPos(490, 300);
            // Sailing east into the face: no motion at all
            logic.moveShip(keys(false, true, false, false), 64, 64, 60, 50, WW, WH, wall);
            assertEquals(490, logic.getShipX(), 1e-9);
            assertEquals(300, logic.getShipY(), 1e-9);
            // Angling east+south: x is refused, y still slides along the stone
            logic.moveShip(keys(false, true, false, true), 64, 64, 60, 50, WW, WH, wall);
            assertEquals(490, logic.getShipX(), 1e-9);
            assertEquals(306, logic.getShipY(), 1e-9);
        }

        @Test
        @DisplayName("A null blocker is treated as open water")
        void nullBlockerSailsAnywhere() {
            logic.setShipPos(490, 300);
            logic.moveShip(keys(false, true, false, false), 64, 64, 60, 50, WW, WH, null);
            assertEquals(496, logic.getShipX(), 1e-9);
        }

        @Test
        @DisplayName("Walls can refuse the hull with a ReefGrid as the blocker")
        void reefGridWorksAsBlocker() {
            boolean[][] grid = new boolean[3][3];
            grid[1][2] = true; // stone in the middle-right cell
            ReefGrid reef = new ReefGrid(grid);
            // Hull box centered inside the stone cell is refused...
            assertTrue(reef.rectBlocked(ReefGrid.cellCenterX(2), ReefGrid.cellCenterY(1),
                    60, 50));
            // ...but the neighboring open cell sails freely
            assertFalse(reef.rectBlocked(ReefGrid.cellCenterX(1), ReefGrid.cellCenterY(1),
                    60, 50));
        }

        @Test
        @DisplayName("A/D and the arrows mirror the hull toward its course")
        void facingFollowsKeys() {
            logic.setFacingRight(false);
            logic.moveShip(keys(true, false, false, false), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertFalse(logic.isFacingRight());

            logic.moveShip(keys(false, true, false, false), 64, 64, 77, 57, WW, WH,
                    GameLogic.OPEN_WATER);
            assertTrue(logic.isFacingRight());
        }

        @Test
        @DisplayName("Arrows flip the facing even while holding no sail key")
        void arrowsFlipFacingWithoutSailing() {
            logic.setShipPos(500, 500);
            logic.moveShip(new GameLogic.ShipInput(false, false, false, false,
                    false, true), 64, 64, 77, 57, WW, WH, GameLogic.OPEN_WATER);
            assertTrue(logic.isFacingRight());
            assertEquals(500, logic.getShipX(), 1e-9); // no motion, just facing

            logic.moveShip(new GameLogic.ShipInput(false, false, false, false,
                    true, false), 64, 64, 77, 57, WW, WH, GameLogic.OPEN_WATER);
            assertFalse(logic.isFacingRight());
        }

        @Test
        @DisplayName("facingFrom keeps the facing with no aim key and prefers right on ties")
        void facingTieBreaksAndHolds() {
            assertTrue(GameLogic.facingFrom(false, true, false));
            assertFalse(GameLogic.facingFrom(true, false, true));
            assertTrue(GameLogic.facingFrom(true, true, false)); // D wins like before
            assertTrue(GameLogic.facingFrom(false, false, true)); // hold
            assertFalse(GameLogic.facingFrom(false, false, false)); // hold
        }

        @Test
        @DisplayName("centerShip puts the hull back at the world-center start")
        void centerShipReturnsHome() {
            logic.setShipPos(123, 456);
            logic.centerShip(WW, WH);
            assertEquals(WW / 2.0, logic.getShipX(), 1e-9);
            assertEquals(WH / 2.0, logic.getShipY(), 1e-9);
        }
    }

    // ---- Cannon firing ------------------------------------------------------

    @Nested
    @DisplayName("Cannon firing")
    class Cannon {

        @Test
        @DisplayName("The muzzle sits on the facing side of the hull")
        void muzzleFollowsFacing() {
            assertEquals(-1, GameLogic.cannonDir(false), 1e-9);
            assertEquals(1, GameLogic.cannonDir(true), 1e-9);

            double[] mLeft = GameLogic.muzzlePosition(500, 400, false, 128, 128);
            assertEquals(500 - 128 * GameLogic.MUZZLE_X_RATIO, mLeft[0], 1e-9);
            assertEquals(400 + 128 * GameLogic.MUZZLE_Y_RATIO, mLeft[1], 1e-9);

            double[] mRight = GameLogic.muzzlePosition(500, 400, true, 128, 128);
            assertEquals(500 + 128 * GameLogic.MUZZLE_X_RATIO, mRight[0], 1e-9);
        }

        @Test
        @DisplayName("A shot arms the firing animation and the reload cooldown")
        void firingStartsAnimAndCooldown() {
            assertTrue(logic.tryFire());
            assertEquals(GameLogic.SHOOT_ANIM_TICKS, logic.getShootTicks());
            assertEquals(GameLogic.FIRE_COOLDOWN_TICKS, logic.getFireCooldown());
        }

        @Test
        @DisplayName("Levels 1-2 hold unlimited powder")
        void unlimitedAmmoNeverDrains() {
            for (int i = 0; i < 25; i++) {
                assertTrue(logic.tryFire());
                for (int t = 0; t < GameLogic.FIRE_COOLDOWN_TICKS; t++) {
                    logic.tickCountdowns(); // ride out the reload
                }
            }
            assertEquals(GameLogic.UNLIMITED_SHOTS, logic.getShotsLeft());
        }

        @Test
        @DisplayName("Rapid SPACE presses are refused until the cooldown clears")
        void cooldownThrottlesShots() {
            assertTrue(logic.tryFire());
            assertFalse(logic.tryFire()); // still cooling
            for (int i = 0; i < GameLogic.FIRE_COOLDOWN_TICKS; i++) {
                logic.tickCountdowns();
            }
            assertEquals(0, logic.getFireCooldown());
            assertTrue(logic.tryFire()); // ready again
        }

        @Test
        @DisplayName("Level 3 caps the hold at L3_SHOTS cannonballs")
        void levelThreeRationsShots() {
            logic.setLevel(3);
            logic.setShotsLeft(GameLogic.L3_SHOTS);
            for (int i = 0; i < GameLogic.L3_SHOTS; i++) {
                assertTrue(logic.tryFire(), "shot " + (i + 1) + " should fire");
                logic.setFireCooldown(0); // simulate the reload completing
            }
            assertEquals(0, logic.getShotsLeft());
            int ticksBefore = logic.getShootTicks();
            assertFalse(logic.tryFire(), "a dry hold cannot fire");
            assertEquals(ticksBefore, logic.getShootTicks()); // no anim re-arm
        }

        @Test
        @DisplayName("No shot while the voyage is not playing")
        void cannotFireOffThePlayState() {
            logic.setState(GameLogic.GAME_OVER);
            assertFalse(logic.tryFire());
            logic.setState(GameLogic.VICTORY);
            assertFalse(logic.tryFire());
            logic.setState(GameLogic.LEVEL_CLEAR);
            assertFalse(logic.tryFire());
        }
    }

    // ---- Damage, scoring, power-ups -----------------------------------------

    @Nested
    @DisplayName("Damage, scoring and power-ups")
    class DamageAndPickups {

        @Test
        @DisplayName("A hit costs a life and opens the blinking grace window")
        void hitCostsLifeAndGrantsInvuln() {
            logic.takeHit();
            assertEquals(2, logic.getLives());
            assertEquals(GameLogic.INVULN_TICKS, logic.getInvulnTicks());
        }

        @Test
        @DisplayName("The last heart spent ends the voyage on game over")
        void lastHeartEndsVoyage() {
            for (int i = 0; i < 3; i++) {
                logic.setInvulnTicks(0); // panel guards repeats; logic does not
                logic.takeHit();
            }
            assertEquals(0, logic.getLives());
            assertEquals(GameLogic.GAME_OVER, logic.getState());
            assertEquals(logic.getElapsedTicks(), logic.getFinalTicks());
        }

        @Test
        @DisplayName("Damage is ignored once the voyage already ended")
        void hitsIgnoredAfterEnd() {
            logic.setState(GameLogic.GAME_OVER);
            logic.takeHit();
            assertEquals(GameLogic.START_LIVES, logic.getLives());
        }

        @Test
        @DisplayName("Sinking a raider is worth the 25-point bounty")
        void enemyKillScores() {
            logic.addEnemyKill();
            logic.addEnemyKill();
            assertEquals(2 * GameLogic.ENEMY_KILL_SCORE, logic.getScore());
        }

        @Test
        @DisplayName("Claiming the chest banks +100 and starts the lid cheer")
        void chestClaimAdvancesToLevelClear() {
            logic.collectChest();
            assertEquals(GameLogic.CHEST_SCORE, logic.getScore());
            assertEquals(GameLogic.LEVEL_CLEAR, logic.getState());
            assertEquals(GameLogic.CHEER_TICKS, logic.getCheerTicks());
        }

        @Test
        @DisplayName("A heart tops the lives up, never past the HUD's five")
        void heartCapsAtMaxLives() {
            logic.setLives(2);
            logic.collectHeart();
            assertEquals(3, logic.getLives());
            logic.setLives(GameLogic.MAX_LIVES);
            logic.collectHeart();
            assertEquals(GameLogic.MAX_LIVES, logic.getLives());
        }

        @Test
        @DisplayName("A compass reveals the treasure bearing for 3-5 seconds")
        void compassRevealIsThreeToFiveSeconds() {
            for (long seed = 0; seed < 40; seed++) {
                GameLogic g = new GameLogic(new Random(seed));
                g.collectCompass();
                assertTrue(g.getCompassTicks() >= GameLogic.COMPASS_MIN_TICKS
                                && g.getCompassTicks() <= GameLogic.COMPASS_MAX_TICKS,
                        "reveal " + g.getCompassTicks() + " ticks is outside 3-5s");
            }
        }

        @Test
        @DisplayName("Grazing seaweed tangles the rigging for ~4 seconds")
        void seaweedTangleSetsSlowClock() {
            logic.tangleSeaweed();
            assertEquals(GameLogic.SLOW_TICKS, logic.getSlowTicks());
            logic.tickCountdowns();
            assertEquals(GameLogic.SLOW_TICKS - 1, logic.getSlowTicks());
        }
    }

    // ---- Compass pointing -------------------------------------------------------

    @Nested
    @DisplayName("Compass pointing")
    class CompassPointing {

        /*
         * The HUD compass preloads all eight heading dials. We reach into its
         * private dial map (test-only reflection) so we can tell which heading
         * folder pickDial answered with for a given ship-to-chest bearing.
         */
        private CompassSprite compass;
        private Map<String, PixelSprite> dials;

        @BeforeEach
        void loadCompass() throws Exception {
            compass = new CompassSprite(2);
            Field map = CompassSprite.class.getDeclaredField("dials");
            map.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, PixelSprite> fetched = (Map<String, PixelSprite>) map.get(compass);
            dials = fetched;
        }

        // The heading folder name ("compassDueNorth", ...) that the needle
        // chose for a world offset (dx, dy) from the ship to the chest.
        private String headingFor(double dx, double dy) {
            PixelSprite picked = compass.pickDial(dx, dy);
            assertNotNull(picked, "pickDial returned no dial");
            for (Map.Entry<String, PixelSprite> dial : dials.entrySet()) {
                if (dial.getValue() == picked) {
                    return dial.getKey().substring(dial.getKey().lastIndexOf('/') + 1);
                }
            }
            return null;
        }

        @Test
        @DisplayName("The needle snaps to the nearest octant of the chest bearing")
        void needlePointsAtTheChest() {
            // Screen axes: y grows downward, so a chest north of the ship is
            // a negative dy. One test point straight down each heading.
            assertEquals("compassDueNorth", headingFor(0, -250));
            assertEquals("compassNorthEast", headingFor(180, -180));
            assertEquals("compassDueEast", headingFor(250, 0));
            assertEquals("compassSouthEast", headingFor(180, 180));
            assertEquals("compassDueSouth", headingFor(0, 250));
            assertEquals("compassSouthWest", headingFor(-180, 180));
            assertEquals("compassDueWest", headingFor(-250, 0));
            assertEquals("compassNorthWest", headingFor(-180, -180));
        }

        @Test
        @DisplayName("Shallow bearings hold their dominant compass point")
        void shallowBearingsHoldTheirPoint() {
            // Mostly east with a little north/south lean: still due east
            assertEquals("compassDueEast", headingFor(100, -20));
            assertEquals("compassDueEast", headingFor(100, 20));
            // Mostly north with a little west/east lean: still due north
            assertEquals("compassDueNorth", headingFor(-20, -100));
            assertEquals("compassDueNorth", headingFor(20, -100));
            // Mostly south with a little east lean: still due south
            assertEquals("compassDueSouth", headingFor(20, 100));
            assertEquals("compassDueSouth", headingFor(-20, 100));
        }

        @Test
        @DisplayName("The bearing is live: sailing past the chest swings the needle around")
        void needleTracksTheShipAroundTheChest() {
            double chestX = 1000;
            double chestY = 1000;
            // Ship due west of the chest -> needle points east...
            assertEquals("compassDueEast",
                    headingFor(chestX - 700, chestY - 1000));
            // ...the ship sails east past the chest -> the needle flips west
            assertEquals("compassDueWest",
                    headingFor(chestX - 1300, chestY - 1000));
            // The ship sits north of the chest -> the needle points south
            assertEquals("compassDueSouth",
                    headingFor(chestX - 1000, chestY - 700));
            // The ship sits north-west of the chest -> the needle points south-east
            assertEquals("compassSouthEast",
                    headingFor(chestX - 800, chestY - 800));
        }

        @Test
        @DisplayName("Every heading dial loads its animation frames")
        void everyDialIsLoaded() {
            assertEquals(8, dials.size(), "the compass should preload eight dials");
            for (Map.Entry<String, PixelSprite> dial : dials.entrySet()) {
                assertTrue(dial.getValue().getFrameCount() > 0,
                        dial.getKey() + " loaded no frames");
            }
        }
    }

    // ---- Level flow -----------------------------------------------------------

    @Nested
    @DisplayName("Level flow")
    class LevelFlow {

        @Test
        @DisplayName("The cheer counts down while the voyage clock keeps running")
        void cheerRunsDuringLevelClear() {
            logic.collectChest();
            long before = logic.getElapsedTicks();
            int ticks = 0;
            do {
                ticks++;
            } while (!logic.tickLevelClear());
            assertEquals(GameLogic.CHEER_TICKS, ticks);
            assertEquals(before + GameLogic.CHEER_TICKS, logic.getElapsedTicks());
            assertEquals(GameLogic.LEVEL_CLEAR, logic.getState()); // panel advances it
        }

        @Test
        @DisplayName("Advancing cleans the counters, recenters the ship and raises a banner")
        void advanceLevelStartsAFreshMap() {
            logic.setScore(100);
            logic.setSlowTicks(30);
            logic.setCompassTicks(20);
            logic.setInvulnTicks(15);
            logic.collectChest();
            while (!logic.tickLevelClear()) {
                // spin the cheer out
            }
            logic.advanceLevel(WW, WH);

            assertEquals(2, logic.getLevel());
            assertEquals(GameLogic.PLAYING, logic.getState());
            assertEquals(GameLogic.BANNER_TICKS, logic.getBannerTicks());
            assertEquals(WW / 2.0, logic.getShipX(), 1e-9);
            assertEquals(WH / 2.0, logic.getShipY(), 1e-9);
            assertEquals(0, logic.getSlowTicks());
            assertEquals(0, logic.getCompassTicks());
            assertEquals(0, logic.getInvulnTicks());
            assertEquals(GameLogic.UNLIMITED_SHOTS, logic.getShotsLeft());
            assertEquals(GameLogic.SEAWEED_SPAWN_TICKS, logic.getSpawnTimer());
            assertEquals(GameLogic.FIRST_ENEMY_DELAY, logic.getEnemyTimer());
            assertEquals(100 + GameLogic.CHEST_SCORE, logic.getScore()); // score carries across levels
        }

        @Test
        @DisplayName("Reaching level 3 locks the hold to L3_SHOTS cannonballs")
        void thirdLevelCapsAmmo() {
            logic.setLevel(2);
            logic.advanceLevel(WW, WH);
            assertEquals(3, logic.getLevel());
            assertEquals(GameLogic.L3_SHOTS, logic.getShotsLeft());
        }

        @Test
        @DisplayName("Claiming the chest on the final level wins on the spot")
        void finalChestIsVictory() {
            logic.setElapsedTicks(321);
            logic.setLevel(GameLogic.FINAL_LEVEL);
            logic.collectChest();
            assertEquals(GameLogic.VICTORY, logic.getState());
            assertEquals(321, logic.getFinalTicks()); // timer frozen at the win
            assertEquals(GameLogic.CHEST_SCORE, logic.getScore());
        }

        @Test
        @DisplayName("DEMO SKIP jumps mid-voyage straight to the next map")
        void skipMidVoyageAdvances() {
            assertTrue(logic.skipLevel(WW, WH)); // panel must re-seed
            assertEquals(2, logic.getLevel());
            assertEquals(GameLogic.PLAYING, logic.getState());
        }

        @Test
        @DisplayName("DEMO SKIP during the lid cheer resolves instantly")
        void skipDuringCheerIsInstant() {
            logic.collectChest();
            assertEquals(GameLogic.LEVEL_CLEAR, logic.getState());
            assertTrue(logic.skipLevel(WW, WH));
            assertEquals(2, logic.getLevel());
            assertEquals(GameLogic.PLAYING, logic.getState());
        }

        @Test
        @DisplayName("DEMO SKIP on the final level goes straight to victory")
        void skipFinalLevelWins() {
            logic.setLevel(GameLogic.FINAL_LEVEL);
            logic.setElapsedTicks(50);
            assertFalse(logic.skipLevel(WW, WH)); // no re-seed, just the card
            assertEquals(GameLogic.VICTORY, logic.getState());
            assertEquals(50, logic.getFinalTicks());
        }

        @Test
        @DisplayName("End cards ignore DEMO SKIP entirely")
        void skipIgnoredOnEndCards() {
            logic.setState(GameLogic.GAME_OVER);
            assertFalse(logic.skipLevel(WW, WH));
            assertEquals(GameLogic.GAME_OVER, logic.getState());
            logic.setState(GameLogic.VICTORY);
            assertFalse(logic.skipLevel(WW, WH));
            assertEquals(GameLogic.VICTORY, logic.getState());
        }

        @Test
        @DisplayName("resetGame wipes the voyage back to its starting state")
        void resetStartsAFreshVoyage() {
            logic.setScore(777);
            logic.setLives(5);
            logic.setLevel(3);
            logic.setElapsedTicks(999);
            logic.setShotsLeft(2);
            logic.setFacingRight(true);
            logic.setShipPos(10, 20);
            logic.setState(GameLogic.GAME_OVER);
            logic.setBannerTicks(40);
            logic.setCheerTicks(11);

            logic.resetGame(WW, WH);

            assertEquals(0, logic.getScore());
            assertEquals(GameLogic.START_LIVES, logic.getLives());
            assertEquals(1, logic.getLevel());
            assertEquals(0, logic.getElapsedTicks());
            assertEquals(0, logic.getFinalTicks());
            assertEquals(GameLogic.UNLIMITED_SHOTS, logic.getShotsLeft());
            assertFalse(logic.isFacingRight());
            assertEquals(WW / 2.0, logic.getShipX(), 1e-9);
            assertEquals(WH / 2.0, logic.getShipY(), 1e-9);
            assertEquals(GameLogic.PLAYING, logic.getState());
            assertEquals(GameLogic.SEAWEED_SPAWN_TICKS, logic.getSpawnTimer());
            assertEquals(GameLogic.FIRST_ENEMY_DELAY, logic.getEnemyTimer());
            assertEquals(0, logic.getBannerTicks());
            assertEquals(0, logic.getCheerTicks());
        }
    }

    // ---- Spawn pacing ---------------------------------------------------------

    @Nested
    @DisplayName("Spawn pacing")
    class Spawning {

        @Test
        @DisplayName("Seaweed sprouts on a ~4s interval and resets with jitter")
        void seaweedInterval() {
            int misses = 0;
            while (!logic.seaweedDue()) {
                misses++;
            }
            assertEquals(GameLogic.SEAWEED_SPAWN_TICKS - 1, misses);
            assertTrue(logic.getSpawnTimer() >= GameLogic.SEAWEED_SPAWN_TICKS);
            assertTrue(logic.getSpawnTimer() <= GameLogic.SEAWEED_SPAWN_TICKS + 30);
        }

        @Test
        @DisplayName("Raiders prowl in after the grace period, faster as levels climb")
        void enemyIntervalShrinksWithLevel() {
            int misses = 0;
            while (!logic.enemyDue()) {
                misses++;
            }
            assertEquals(GameLogic.FIRST_ENEMY_DELAY - 1, misses);
            int first = logic.getEnemyTimer();

            logic.setLevel(3);
            logic.setEnemyTimer(1);
            assertTrue(logic.enemyDue());
            int third = logic.getEnemyTimer();
            assertTrue(third < first, "level 3 raiders come in faster");
            assertTrue(third >= 45, "spawn interval keeps the 45-tick floor");
        }

        @Test
        @DisplayName("Rocks park on the shoals a little more often each level")
        void hazardOddsClimb() {
            GameLogic g2 = new GameLogic(new Random(1));
            g2.setLevel(1);
            double p1 = g2.hazardChance();
            g2.setLevel(2);
            assertTrue(g2.hazardChance() > p1);
            g2.setLevel(3);
            assertTrue(g2.hazardChance() > p1);
            assertTrue(g2.hazardChance() < 0.05); // still rare sprinkles
        }

        @Test
        @DisplayName("A new raider's opening volley lands inside the level's cadence")
        void volleyStaggerInRange() {
            for (long seed = 0; seed < 30; seed++) {
                GameLogic g = new GameLogic(new Random(seed));
                int delay = g.firstEnemyVolleyDelay();
                assertTrue(delay >= 30 && delay < g.enemyFireTicks());
                g.setLevel(2);
                int d2 = g.firstEnemyVolleyDelay();
                assertTrue(d2 >= 30 && d2 < g.enemyFireTicks());
            }
        }
    }

    // ---- Enemy difficulty scaling ----------------------------------------------

    @Nested
    @DisplayName("Enemy difficulty scaling")
    class EnemyScaling {

        @Test
        @DisplayName("Level 1 raiders sail, shoot and fire shot at base rates")
        void levelOneIsGentlest() {
            assertEquals(GameLogic.ENEMY_SPEED, logic.enemySpeed(), 1e-9);
            assertEquals(GameLogic.ENEMY_FIRE_TICKS, logic.enemyFireTicks());
            assertEquals(GameLogic.ENEMY_BALL_SPEED, logic.enemyBallSpeed(), 1e-9);
        }

        @Test
        @DisplayName("From level 2 on raiders outrun, outshoot and outpace the ship")
        void levelTwoEscalates() {
            logic.setLevel(2);
            assertEquals(GameLogic.ENEMY_SPEED_L2, logic.enemySpeed(), 1e-9);
            assertEquals(GameLogic.ENEMY_FIRE_TICKS_L2, logic.enemyFireTicks());
            assertEquals(GameLogic.ENEMY_BALL_SPEED_L2, logic.enemyBallSpeed(), 1e-9);
            assertTrue(GameLogic.ENEMY_SPEED_L2 > GameLogic.SHIP_SPEED,
                    "level 2 raiders are meant to catch a fleeing hull");

            logic.setLevel(3);
            assertEquals(GameLogic.ENEMY_SPEED_L2, logic.enemySpeed(), 1e-9);
        }
    }

    // ---- Camera --------------------------------------------------------------------

    @Nested
    @DisplayName("Camera")
    class Camera {

        @Test
        @DisplayName("The camera centers the ship deep inside the map")
        void cameraCentersShip() {
            double[] cam = GameLogic.cameraFor(1000, 1000, 400, 300, 1600, 1200);
            assertEquals(800, cam[0], 1e-9);
            assertEquals(850, cam[1], 1e-9);
        }

        @Test
        @DisplayName("The camera never pans past the map edges")
        void cameraClampsToEdges() {
            double[] cam = GameLogic.cameraFor(50, 50, 400, 300, 1600, 1200);
            assertEquals(0, cam[0], 1e-9);
            assertEquals(0, cam[1], 1e-9);

            cam = GameLogic.cameraFor(1580, 1180, 400, 300, 1600, 1200);
            assertEquals(1200, cam[0], 1e-9); // worldW - viewW
            assertEquals(900, cam[1], 1e-9);  // worldH - viewH
        }

        @Test
        @DisplayName("A map smaller than the view pins the camera at the origin")
        void tinyWorldPinsToZero() {
            double[] cam = GameLogic.cameraFor(100, 100, 400, 300, 200, 200);
            assertEquals(0, cam[0], 1e-9);
            assertEquals(0, cam[1], 1e-9);
        }

        @Test
        @DisplayName("The logic stores the camera the panel computed")
        void cameraRoundTrips() {
            logic.setCamera(12, 34);
            assertEquals(12, logic.getCamX(), 1e-9);
            assertEquals(34, logic.getCamY(), 1e-9);
        }
    }

    // ---- Collision math and formatting ----------------------------------------------

    @Nested
    @DisplayName("Collision math and HUD formatting")
    class GeometryAndTime {

        @Test
        @DisplayName("Overlapping boxes hit; edge-touching boxes do not")
        void rectOverlapMatchesRectangleSemantics() {
            assertTrue(GameLogic.rectsOverlap(100, 100, 20, 20, 110, 100, 20, 20));
            assertFalse(GameLogic.rectsOverlap(100, 100, 20, 20, 120, 100, 20, 20)); // flush edge
            assertFalse(GameLogic.rectsOverlap(100, 100, 20, 20, 500, 500, 20, 20));
            assertTrue(GameLogic.rectsOverlap(100, 100, 40, 40, 105, 105, 4, 4)); // swallowed
        }

        @Test
        @DisplayName("The ship hit-box is the narrower center of the hull art")
        void shipHitboxUsesRatio() {
            // 128px art -> ~70x57 vulnerable box; a ball just inside grazes,
            // a ball past the stubby bow misses
            assertTrue(GameLogic.hitsShip(500, 500, 128, 128, 530, 500, 20, 20));
            assertFalse(GameLogic.hitsShip(500, 500, 128, 128, 700, 500, 20, 20));
            assertTrue(GameLogic.hitsShip(500, 500, 128, 128, 500, 525, 20, 20));
        }

        @Test
        @DisplayName("clampTo keeps values inside [lo, hi]")
        void clampConfinesValues() {
            assertEquals(5, GameLogic.clampTo(5, 0, 10), 1e-9);
            assertEquals(0, GameLogic.clampTo(-3, 0, 10), 1e-9);
            assertEquals(10, GameLogic.clampTo(11, 0, 10), 1e-9);
        }

        @Test
        @DisplayName("The voyage timer prints as m:ss from 64ms ticks")
        void formatTimeIsMinutesAndSeconds() {
            assertEquals("0:00", GameLogic.formatTime(0));
            assertEquals("0:36", GameLogic.formatTime(563));  // 36.032s floor
            assertEquals("1:04", GameLogic.formatTime(1000)); // 64s
            assertEquals("6:40", GameLogic.formatTime(6250)); // 400s
        }

        @Test
        @DisplayName("The HUD countdown note rounds up to whole seconds")
        void hudSecondsRoundUp() {
            assertEquals(1, GameLogic.hudSeconds(1));
            assertEquals(4, GameLogic.hudSeconds(60)); // 3.84s -> shows 4s
        }
    }

    // ---- Reef walls: blocking, sight lines, routing -------------------------------------

    @Nested
    @DisplayName("Reef wall grid")
    class ReefWalls {

        private ReefGrid reef;

        @BeforeEach
        void makeReef() {
            boolean[][] grid = new boolean[4][4];
            grid[1][2] = true; // a single stone at row 1, col 2
            reef = new ReefGrid(grid);
        }

        @Test
        @DisplayName("World coordinates map to the 96px collision cells")
        void cellMath() {
            assertEquals(0, ReefGrid.cellCol(95.9));
            assertEquals(1, ReefGrid.cellCol(96));
            assertEquals(2, ReefGrid.cellRow(192));
            assertEquals(ReefGrid.WALL_CELL * 0.5, ReefGrid.cellCenterX(0), 1e-9);
            assertEquals(ReefGrid.WALL_CELL * 1.5, ReefGrid.cellCenterY(1), 1e-9);
            assertEquals(5, ReefGrid.colsFor(400));  // ceil(400/96)
            assertEquals(1, ReefGrid.colsFor(0));    // never zero-sized
        }

        @Test
        @DisplayName("A point on stone is blocked; open sea and off-map are not")
        void pointBlocking() {
            assertTrue(reef.blocked(ReefGrid.cellCenterX(2), ReefGrid.cellCenterY(1)));
            assertFalse(reef.blocked(ReefGrid.cellCenterX(1), ReefGrid.cellCenterY(1)));
            assertFalse(reef.blocked(-50, 10));    // past the left edge
            assertFalse(reef.blocked(5000, 5000)); // past the far corner
        }

        @Test
        @DisplayName("A box is blocked when any corner overlaps stone")
        void boxBlocking() {
            double sx = ReefGrid.cellCenterX(2);
            double sy = ReefGrid.cellCenterY(1);
            assertTrue(reef.rectBlocked(sx, sy, 20, 20));        // sits on the stone
            assertTrue(reef.rectBlocked(sx - 50, sy, 20, 20));   // east corners clip in
            assertFalse(reef.rectBlocked(sx - 200, sy, 20, 20)); // clear to the west
        }

        @Test
        @DisplayName("Sight lines break across stone but hold over open water")
        void lineOfSight() {
            double[] a = {ReefGrid.cellCenterX(0), ReefGrid.cellCenterY(1)};
            double[] b = {ReefGrid.cellCenterX(3), ReefGrid.cellCenterY(1)};
            assertFalse(reef.lineOpen(a[0], a[1], b[0], b[1])); // stone in the middle
            double[] c = {ReefGrid.cellCenterX(1), ReefGrid.cellCenterY(3)};
            assertTrue(reef.lineOpen(a[0], a[1], c[0], c[1]));  // diagonal stays in sea
            assertTrue(reef.lineOpen(a[0], a[1], a[0] + 0.5, a[1])); // sub-pixel hops
        }

        @Test
        @DisplayName("Shortest routes refuse stone, off-map and unreachable goals")
        void pathGuards() {
            assertNull(reef.nextStepToward(0, 0, 0, 0));      // already there
            assertNull(reef.nextStepToward(0, 0, 2, 1));      // goal is stone
            assertNull(reef.nextStepToward(2, 1, 0, 0));      // start is stone
            assertNull(reef.nextStepToward(9, 9, 0, 0));      // start off-map
            assertNull(reef.nextStepToward(0, 0, -1, 0));     // goal off-map
        }

        @Test
        @DisplayName("BFS returns the true next hop on an open sea")
        void pathOnOpenWater() {
            ReefGrid open = new ReefGrid(new boolean[2][3]);
            int[] step = open.nextStepToward(0, 0, 2, 1);
            assertNotNull(step);
            assertArrayEquals(new int[]{1, 0}, step); // first hop east, then north
        }

        @Test
        @DisplayName("Diagonals never pinch between two corners of stone")
        void diagonalPinchRefused() {
            boolean[][] grid = new boolean[2][2];
            grid[0][1] = true; // north-east corner stone
            grid[1][0] = true; // south-west corner stone
            ReefGrid pinch = new ReefGrid(grid);
            // (0,0) -> (1,1) needs the only crossing diagonal: it is refused
            assertNull(pinch.nextStepToward(0, 0, 1, 1));
        }

        @Test
        @DisplayName("A sealed ring of stone strands everything inside it")
        void connectivityRejectsSealedSea() {
            boolean[][] grid = new boolean[3][3];
            grid[0][1] = true;
            grid[1][0] = true;
            grid[1][1] = true;
            // pocket at (0,0) is orthogonally sealed from the start at (2,2)
            assertFalse(ReefGrid.openWaterConnected(grid, 2, 2));
            // without the ring, the same start reaches every sea cell
            assertTrue(ReefGrid.openWaterConnected(new boolean[3][3], 2, 2));
            // a start entombed in stone fails outright
            grid[2][2] = true;
            assertFalse(ReefGrid.openWaterConnected(grid, 2, 2));
        }

        @Test
        @DisplayName("The start pocket stays clear of the growing runs")
        void startPocketIsSacrosanct() {
            assertTrue(ReefGrid.inStartPocket(8, 6, 8, 6));
            assertTrue(ReefGrid.inStartPocket(6, 4, 8, 6)); // exactly on the radius
            assertFalse(ReefGrid.inStartPocket(5, 6, 8, 6)); // outside the pocket
        }

        @Test
        @DisplayName("Generated maps honor the world size, seed and open start")
        void generateIsSizedAndSeeded() {
            ReefGrid g1 = ReefGrid.generate(1600, 1200, new Random(7));
            assertEquals(ReefGrid.colsFor(1600), g1.getCols());
            assertEquals(ReefGrid.rowsFor(1200), g1.getRows());
            assertFalse(g1.blocked(800, 600)); // the world-center start is sea

            int centerC = (int) (1600 / 2.0 / ReefGrid.WALL_CELL);
            int centerR = (int) (1200 / 2.0 / ReefGrid.WALL_CELL);
            for (int dr = -ReefGrid.START_CLEAR_CELLS; dr <= ReefGrid.START_CLEAR_CELLS; dr++) {
                for (int dc = -ReefGrid.START_CLEAR_CELLS; dc <= ReefGrid.START_CLEAR_CELLS; dc++) {
                    assertFalse(g1.solidCell(centerR + dr, centerC + dc),
                            "pocket cell (" + dc + "," + dr + ") must stay open");
                }
            }

            // The same seed always grows the same sea
            ReefGrid g2 = ReefGrid.generate(1600, 1200, new Random(7));
            assertEquals(g1.solidCells().size(), g2.solidCells().size());

            // Every seed keeps the whole ocean sailable from the start
            for (long seed = 0; seed < 15; seed++) {
                ReefGrid g = ReefGrid.generate(1600, 1200, new Random(seed));
                assertTrue(ReefGrid.openWaterConnected(gridOf(g), centerC, centerR),
                        "seed " + seed + " sealed off a patch of sea");
            }
        }

        private boolean[][] gridOf(ReefGrid g) {
            boolean[][] copy = new boolean[g.getRows()][g.getCols()];
            for (int r = 0; r < g.getRows(); r++) {
                for (int c = 0; c < g.getCols(); c++) {
                    copy[r][c] = g.solidCell(r, c);
                }
            }
            return copy;
        }

        @Test
        @DisplayName("Open spots are picked clear of the stone")
        void openSpotAvoidsStone() {
            for (long seed = 0; seed < 20; seed++) {
                Random rng = new Random(seed);
                for (int i = 0; i < 50; i++) {
                    double[] spot = reef.openSpot(10, 350, 10, 350, rng);
                    assertFalse(reef.blocked(spot[0], spot[1]));
                }
            }
        }

        @Test
        @DisplayName("Waypoints steer raiders around reef stone")
        void waypointRoutesAround() {
            double[] a = {ReefGrid.cellCenterX(0), ReefGrid.cellCenterY(1)};
            double[] b = {ReefGrid.cellCenterX(3), ReefGrid.cellCenterY(1)};
            // Clear lane: steer straight at the hull
            ReefGrid open = new ReefGrid(new boolean[4][4]);
            assertNull(open.waypointToward(a[0], a[1], b[0], b[1]));
            // Stone on the lane: hop to an adjacent open cell instead
            double[] wp = reef.waypointToward(a[0], a[1], b[0], b[1]);
            assertNotNull(wp);
            assertFalse(reef.blocked(wp[0], wp[1]), "waypoint must be open water");
            int wCol = ReefGrid.cellCol(wp[0]);
            int wRow = ReefGrid.cellRow(wp[1]);
            assertTrue(Math.abs(wCol - ReefGrid.cellCol(a[0])) <= 1
                            && Math.abs(wRow - ReefGrid.cellRow(a[1])) <= 1,
                    "waypoint is one BFS hop from the raider");
            // A raider sitting on an unreachable island gets no waypoint
            boolean[][] ring = new boolean[5][5];
            for (int i = 0; i < 5; i++) {
                ring[0][i] = true;
                ring[4][i] = true;
            }
            for (int r = 1; r < 4; r++) {
                ring[r][0] = true;
                ring[r][4] = true;
            }
            ReefGrid trapped = new ReefGrid(ring);
            // raider sealed inside the stone ring aiming off past the wall:
            // the line crosses rock and no route exists, so no waypoint
            assertNull(trapped.waypointToward(ReefGrid.cellCenterX(2),
                    ReefGrid.cellCenterY(2), ReefGrid.cellCenterX(6),
                    ReefGrid.cellCenterY(2)));
        }
    }

    // ---- GamePanel integration spot checks -------------------------------------------

    @Nested
    @DisplayName("Shared constants")
    class SharedConstants {

        @Test
        @DisplayName("The panel's world is four times the view")
        void worldMultiplier() {
            assertEquals(4, GameLogic.WORLD_MULT);
            assertSame(logic.getClass(), GameLogic.class); // sanity: same engine
        }

        @Test
        @DisplayName("Voyage starts with 3 lives on level 1 playing")
        void freshVoyageDefaults() {
            GameLogic g = new GameLogic();
            assertEquals(GameLogic.PLAYING, g.getState());
            assertEquals(GameLogic.START_LIVES, g.getLives());
            assertEquals(0, g.getScore());
            assertEquals(1, g.getLevel());
            assertEquals(GameLogic.UNLIMITED_SHOTS, g.getShotsLeft());
            assertEquals(0, g.getElapsedTicks());
        }

        @Test
        @DisplayName("The playing tick keeps the voyage clock and effects counting")
        void playingTickAdvancesClock() {
            logic.tickClock();
            logic.tickClock();
            assertEquals(2, logic.getElapsedTicks());
            logic.setBannerTicks(3);
            logic.tickCountdowns();
            assertEquals(2, logic.getBannerTicks());
            // countdowns never go negative
            logic.tickCountdowns();
            logic.tickCountdowns();
            logic.tickCountdowns();
            assertEquals(0, logic.getBannerTicks());
        }
    }
}
