package gg.vape.module.render.basefinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ranks nearby loaded block entities; a score is a heuristic, not a probability. */
public final class BaseEvidenceScorer {
    public static final int STORAGE_CAP = 8, SPAWNER_CAP = 5, UTILITY_CAP = 4;
    public enum Kind { STORAGE, SPAWNER, UTILITY }

    public static final class Evidence {
        public final int x, y, z;
        public final Kind kind;
        public Evidence(int x, int y, int z, Kind kind) {
            this.x = x; this.y = y; this.z = z; this.kind = kind;
        }
    }

    public static final class Potential {
        public final int x, y, z, score, storage, spawners, utility;
        private Potential(Evidence anchor, int storage, int spawners, int utility) {
            this.x = anchor.x; this.y = anchor.y; this.z = anchor.z;
            this.storage = storage; this.spawners = spawners; this.utility = utility;
            this.score = score(storage, spawners, utility);
        }
    }

    private BaseEvidenceScorer() {}

    /** Storage and spawners carry most of the evidence. A typical small dungeon
     * (one spawner and up to two chests) is discounted, not asserted to be a base. */
    public static int score(int storage, int spawners, int utility) {
        storage = Math.max(0, Math.min(STORAGE_CAP, storage));
        spawners = Math.max(0, Math.min(SPAWNER_CAP, spawners));
        utility = Math.max(0, Math.min(UTILITY_CAP, utility));
        int score = 2 * storage + 4 * spawners + utility;
        if (spawners == 1 && storage <= 2) score -= 3;
        if (spawners > 0 && storage >= 3) ++score;
        return Math.max(0, score);
    }

    /**
     * Examine evidence-centered 3D neighborhoods, then suppress nearby lower
     * ranked anchors. Negative coordinates and cross-chunk groups work alike.
     * Duplicate block positions and per-category counts are capped.
     */
    public static List<Potential> rank(List<Evidence> input, int radius, int minimumScore, int maximumResults) {
        if (input == null || input.isEmpty() || maximumResults <= 0) return Collections.emptyList();
        radius = Math.max(1, Math.min(32, radius));
        long radiusSquared = (long)radius * radius;
        Map<Cell, Evidence> unique = new LinkedHashMap<Cell, Evidence>();
        for (Evidence evidence : input) {
            if (evidence == null || evidence.kind == null) continue;
            Cell position = new Cell(evidence.x, evidence.y, evidence.z);
            // A block has one actual type. Never let duplicate handles inflate
            // the score; prefer the more distinctive type on conflict.
            Evidence previous = unique.get(position);
            if (previous == null || priority(evidence.kind) > priority(previous.kind)) unique.put(position, evidence);
        }
        Map<Cell, Bucket> buckets = new HashMap<Cell, Bucket>();
        for (Evidence evidence : unique.values()) {
            Cell key = cell(evidence, radius);
            Bucket bucket = buckets.get(key);
            if (bucket == null) { bucket = new Bucket(); buckets.put(key, bucket); }
            bucket.add(evidence);
        }
        List<Potential> candidates = new ArrayList<Potential>();
        for (Evidence anchor : unique.values()) {
            if (anchor.kind == Kind.UTILITY) continue;
            Cell home = cell(anchor, radius);
            int storage = 0, spawners = 0, utility = 0;
            for (int dx = -1; dx <= 1; ++dx) {
                for (int dy = -1; dy <= 1; ++dy) {
                    for (int dz = -1; dz <= 1; ++dz) {
                        Bucket bucket = buckets.get(new Cell(home.x + dx, home.y + dy, home.z + dz));
                        if (bucket == null) continue;
                        storage += count(bucket.storage, anchor, radiusSquared, STORAGE_CAP - storage);
                        spawners += count(bucket.spawners, anchor, radiusSquared, SPAWNER_CAP - spawners);
                        utility += count(bucket.utility, anchor, radiusSquared, UTILITY_CAP - utility);
                    }
                }
            }
            Potential candidate = new Potential(anchor, storage, spawners, utility);
            if (candidate.score >= Math.max(1, minimumScore)) candidates.add(candidate);
        }
        candidates.sort(Comparator.comparingInt((Potential p) -> p.score).reversed()
                .thenComparingInt(p -> p.x).thenComparingInt(p -> p.y).thenComparingInt(p -> p.z));
        List<Potential> result = new ArrayList<Potential>();
        for (Potential candidate : candidates) {
            boolean duplicate = false;
            for (Potential selected : result) {
                if (distanceSquared(candidate.x, candidate.y, candidate.z, selected.x, selected.y, selected.z) <= radiusSquared) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                result.add(candidate);
                if (result.size() >= maximumResults) break;
            }
        }
        return result;
    }

    private static int priority(Kind kind) {
        return kind == Kind.SPAWNER ? 3 : kind == Kind.STORAGE ? 2 : 1;
    }

    private static Cell cell(Evidence evidence, int size) {
        return new Cell(Math.floorDiv(evidence.x, size), Math.floorDiv(evidence.y, size), Math.floorDiv(evidence.z, size));
    }

    private static int count(List<Evidence> points, Evidence anchor, long radiusSquared, int remaining) {
        if (remaining <= 0) return 0;
        int count = 0;
        for (Evidence point : points) {
            if (distanceSquared(point.x, point.y, point.z, anchor.x, anchor.y, anchor.z) <= radiusSquared
                    && ++count >= remaining) break;
        }
        return count;
    }

    private static double distanceSquared(int x, int y, int z, int x2, int y2, int z2) {
        long dx = (long)x - x2, dy = (long)y - y2, dz = (long)z - z2;
        return (double)dx * dx + (double)dy * dy + (double)dz * dz;
    }

    private static final class Bucket {
        private final List<Evidence> storage = new ArrayList<Evidence>();
        private final List<Evidence> spawners = new ArrayList<Evidence>();
        private final List<Evidence> utility = new ArrayList<Evidence>();
        private void add(Evidence evidence) {
            if (evidence.kind == Kind.STORAGE) storage.add(evidence);
            else if (evidence.kind == Kind.SPAWNER) spawners.add(evidence);
            else utility.add(evidence);
        }
    }

    private static final class Cell {
        private final int x, y, z;
        private Cell(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        @Override public int hashCode() { return (this.x * 31 + this.y) * 31 + this.z; }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Cell)) return false;
            Cell cell = (Cell)other;
            return this.x == cell.x && this.y == cell.y && this.z == cell.z;
        }
    }
}
