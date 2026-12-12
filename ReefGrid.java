import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

/**
 * ReefGrid class
 * The coarse solid-cell grid behind the reef walls of "Pirate Plunder Chest
 * Hunter", kept free of Swing/AWT so the collision and routing rules can be
 * unit-tested on their own: random wall-run layout that keeps a pocket of
 * open water around the start, flood-fill rejection of any layout that
 * would bury the treasure in an airtight ring of stone, point and box
 * blocking for hulls and cannonballs, line-of-sight sampling, and the
 * breadth-first "next hop" the enemy ships ride to sail around the stone
 * (diagonals only when they do not pinch between two corners of wall).
 * GamePanel owns only the wallSprite/ drawing; every wall rule lives here.
 *
 * @author Purdue CS
 * @version December 12, 2026
 */
public final class ReefGrid implements GameLogic.Blocker {

    // ---- Tuning constants ----------------------------------------------------
    public static final int WALL_SCALE = 3;               // 32px art * 3 = 96px block
    public static final int WALL_CELL = 32 * WALL_SCALE;  // collision grid cell (px)
    public static final int START_CLEAR_CELLS = 2;        // open pocket radius at the start

    // The eight cells a ship can step to; diagonals are refused when they
    // would pinch between two corners of stone
    private static final int[][] NEIGHBORS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1},
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    // Layout attempts before giving up and keeping the sea entirely open
    private static final int LAYOUT_ATTEMPTS = 12;
    // Random tries before openSpot accepts a (possibly cramped) fallback
    private static final int SPOT_TRIES = 40;

    // Solid stone cells (true = impassable), row-major
    private final boolean[][] grid;
    private final int cols;
    private final int rows;

    /*
     * ReefGrid constructor
     * Wraps an existing solid-cell layout (row-major [rows][cols]).
     */
    public ReefGrid(boolean[][] grid) {
        this.grid = grid;
        this.rows = grid.length;
        this.cols = rows == 0 ? 0 : grid[0].length;
    }

    // ---- World geometry -------------------------------------------------------

    // Grid cell bounds of a world of the given pixel size
    public static int colsFor(int worldW) {
        return Math.max(1, (int) Math.ceil(worldW / (double) WALL_CELL));
    }

    public static int rowsFor(int worldH) {
        return Math.max(1, (int) Math.ceil(worldH / (double) WALL_CELL));
    }

    public int getCols() {
        return cols;
    }

    public int getRows() {
        return rows;
    }

    // Grid cell index of a world coordinate
    public static int cellCol(double x) {
        return (int) Math.floor(x / WALL_CELL);
    }

    public static int cellRow(double y) {
        return (int) Math.floor(y / WALL_CELL);
    }

    // Center of a grid cell in world coordinates
    public static double cellCenterX(int col) {
        return (col + 0.5) * WALL_CELL;
    }

    public static double cellCenterY(int row) {
        return (row + 0.5) * WALL_CELL;
    }

    // ---- Blocking ---------------------------------------------------------------

    // Raw grid lookup for drawing (row-major), false off the grid
    public boolean solidCell(int r, int c) {
        if (r < 0 || c < 0 || r >= rows || c >= cols) {
            return false;
        }
        return grid[r][c];
    }

    // True when (x, y) sits inside a solid wall cell
    public boolean blocked(double x, double y) {
        int c = cellCol(x);
        int r = cellRow(y);
        if (c < 0 || r < 0 || c >= cols || r >= rows) {
            return false; // past the map edge: the world clamps handle it
        }
        return grid[r][c];
    }

    // True when any corner of the box centered on (cx, cy) overlaps stone
    @Override
    public boolean rectBlocked(double cx, double cy, double w, double h) {
        double dx = w / 2;
        double dy = h / 2;
        return blocked(cx - dx, cy - dy) || blocked(cx + dx, cy - dy)
                || blocked(cx - dx, cy + dy) || blocked(cx + dx, cy + dy);
    }

    /*
     * lineOpen()
     * True when nothing but open water lies between two world points: the
     * segment is sampled finer than a cell so no shot or raider can cheat
     * through a corner of stone.
     */
    public boolean lineOpen(double x0, double y0, double x1, double y1) {
        double dist = Math.hypot(x1 - x0, y1 - y0);
        if (dist < 1) {
            return true;
        }
        double samples = Math.ceil(dist / (WALL_CELL / 3.0));
        for (int i = 1; i < samples; i++) {
            double t = i / samples;
            if (blocked(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)) {
                return false;
            }
        }
        return true;
    }

    // ---- Routing ------------------------------------------------------------------

    /*
     * nextStepToward()
     * One breadth-first hop over the grid from (c0, r0) toward (c1, r1):
     * returns the next open cell on the shortest reef-free route (diagonals
     * only when they do not squeeze between two corners of stone), or null
     * when already there, off the map, on stone, or with no route existing.
     */
    public int[] nextStepToward(int c0, int r0, int c1, int r1) {
        if (c0 < 0 || r0 < 0 || c0 >= cols || r0 >= rows
                || c1 < 0 || r1 < 0 || c1 >= cols || r1 >= rows
                || grid[r0][c0] || grid[r1][c1]
                || (c0 == c1 && r0 == r1)) {
            return null;
        }
        int start = r0 * cols + c0;
        int goal = r1 * cols + c1;
        int[] parent = new int[rows * cols];
        Arrays.fill(parent, -2); // -2 unvisited, -1 the start cell
        parent[start] = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            if (idx == goal) {
                break;
            }
            int c = idx % cols;
            int r = idx / cols;
            for (int[] d : NEIGHBORS) {
                int nc = c + d[0];
                int nr = r + d[1];
                if (nc < 0 || nr < 0 || nc >= cols || nr >= rows
                        || grid[nr][nc]) {
                    continue;
                }
                // never cut diagonally between two solid corners
                if (d[0] != 0 && d[1] != 0
                        && (grid[r][nc] || grid[nr][c])) {
                    continue;
                }
                int next = nr * cols + nc;
                if (parent[next] != -2) {
                    continue;
                }
                parent[next] = idx;
                queue.add(next);
            }
        }
        if (parent[goal] == -2) {
            return null;
        }
        int cur = goal;
        while (parent[cur] != start) {
            cur = parent[cur];
        }
        return new int[]{cur % cols, cur / cols};
    }

    /*
     * routeBlocked()
     * Convenience for the panel: the next waypoint (cell center) a raider
     * should steer toward to close in on the ship, or null when the direct
     * line is already open or no route exists.
     */
    public double[] waypointToward(double fromX, double fromY,
                                   double toX, double toY) {
        if (lineOpen(fromX, fromY, toX, toY)) {
            return null;
        }
        int[] step = nextStepToward(cellCol(fromX), cellRow(fromY),
                cellCol(toX), cellRow(toY));
        if (step == null) {
            return null;
        }
        return new double[]{cellCenterX(step[0]), cellCenterY(step[1])};
    }

    // ---- Layout generation -----------------------------------------------------------

    /*
     * inStartPocket()
     * True for cells inside the guaranteed-open pocket around the start so
     * the ship is never spawned entombed in reef stone.
     */
    public static boolean inStartPocket(int c, int r, int centerC, int centerR) {
        return Math.abs(c - centerC) <= START_CLEAR_CELLS
                && Math.abs(r - centerR) <= START_CLEAR_CELLS;
    }

    /*
     * openWaterConnected()
     * Flood-fills the open cells (four-way) from the start: the layout only
     * survives when every patch of sea can still be sailed to, so the
     * treasure can never be buried inside an airtight ring of stone.
     */
    public static boolean openWaterConnected(boolean[][] g, int startC, int startR) {
        int rws = g.length;
        if (rws == 0) {
            return true;
        }
        int cls = g[0].length;
        startC = (int) GameLogic.clampTo(startC, 0, cls - 1);
        startR = (int) GameLogic.clampTo(startR, 0, rws - 1);
        if (g[startR][startC]) {
            return false;
        }
        boolean[] seen = new boolean[rws * cls];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        seen[startR * cls + startC] = true;
        queue.add(startR * cls + startC);
        int visited = 1;
        final int[][] orthogonal = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!queue.isEmpty()) {
            int idx = queue.poll();
            int c = idx % cls;
            int r = idx / cls;
            for (int[] d : orthogonal) {
                int nc = c + d[0];
                int nr = r + d[1];
                if (nc < 0 || nr < 0 || nc >= cls || nr >= rws
                        || g[nr][nc] || seen[nr * cls + nc]) {
                    continue;
                }
                seen[nr * cls + nc] = true;
                visited++;
                queue.add(nr * cls + nc);
            }
        }
        int open = 0;
        for (int r = 0; r < rws; r++) {
            for (int c = 0; c < cls; c++) {
                if (!g[r][c]) {
                    open++;
                }
            }
        }
        return visited == open;
    }

    /*
     * generate()
     * Raises a few reef walls as straight runs of stone across a world of
     * the given pixel size. Runs never touch the pocket of open water
     * around the world-center start, and layouts that would seal off sea
     * are rejected; a cramped map that never yields a connected layout
     * keeps all-water. The result is a grid of [rowsFor(wh)][colsFor(ww)].
     */
    public static ReefGrid generate(int ww, int wh, Random rng) {
        int wallCols = colsFor(ww);
        int wallRows = rowsFor(wh);
        int centerC = (int) (ww / 2.0 / WALL_CELL);
        int centerR = (int) (wh / 2.0 / WALL_CELL);

        boolean[][] grid = null;
        for (int attempt = 0; attempt < LAYOUT_ATTEMPTS && grid == null; attempt++) {
            boolean[][] grown = new boolean[wallRows][wallCols];
            int runs = 4 + rng.nextInt(3);
            for (int i = 0; i < runs; i++) {
                boolean horizontal = rng.nextBoolean();
                int len = 3 + rng.nextInt(4);
                if (horizontal) {
                    int r = 1 + rng.nextInt(Math.max(1, wallRows - 2));
                    int c0 = 1 + rng.nextInt(Math.max(1, wallCols - len - 1));
                    for (int c = c0; c < c0 + len && c < wallCols - 1; c++) {
                        if (!inStartPocket(c, r, centerC, centerR)) {
                            grown[r][c] = true;
                        }
                    }
                } else {
                    int c = 1 + rng.nextInt(Math.max(1, wallCols - 2));
                    int r0 = 1 + rng.nextInt(Math.max(1, wallRows - len - 1));
                    for (int r = r0; r < r0 + len && r < wallRows - 1; r++) {
                        if (!inStartPocket(c, r, centerC, centerR)) {
                            grown[r][c] = true;
                        }
                    }
                }
            }
            if (openWaterConnected(grown, centerC, centerR)) {
                grid = grown;
            }
        }
        if (grid == null) {
            grid = new boolean[wallRows][wallCols]; // cramped map: keep it all sea
        }
        return new ReefGrid(grid);
    }

    // World pixel size this grid was generated for (used for sprite placement)
    public int worldW() {
        return cols * WALL_CELL;
    }

    public int worldH() {
        return rows * WALL_CELL;
    }

    // Row-major indexes of all solid cells (used by the panel to place blocks)
    public ArrayList<int[]> solidCells() {
        ArrayList<int[]> out = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                if (grid[r][c]) {
                    out.add(new int[]{r, c});
                }
            }
        }
        return out;
    }

    // ---- Spot picking -----------------------------------------------------------------

    /*
     * openSpot()
     * Random open-water spot inside the given bounds (falls back to the
     * last try on absurdly cramped maps; the wall runs leave plenty of sea).
     */
    public double[] openSpot(double x0, double x1, double y0, double y1, Random rng) {
        double x = 0;
        double y = 0;
        for (int i = 0; i < SPOT_TRIES; i++) {
            x = x0 + rng.nextDouble() * (x1 - x0);
            y = y0 + rng.nextDouble() * (y1 - y0);
            if (!blocked(x, y)) {
                break;
            }
        }
        return new double[]{x, y};
    }
}
