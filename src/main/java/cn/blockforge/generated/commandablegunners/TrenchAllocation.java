package cn.blockforge.generated.commandablegunners;

import java.util.Arrays;

/** 行是士兵，列是按壕线排序的格子；无穷大表示超出该士兵的施工范围。 */
final class TrenchAllocation {
    private TrenchAllocation() {}

    static int[] owners(double[][] distance) {
        int n = distance.length, count = distance[0].length;
        if (count < n) return null;
        double[][] cost = new double[n][n];
        for (int i = 0; i < n; i++) for (int section = 0; section < n; section++) {
            int begin = section * count / n, end = (section + 1) * count / n;
            for (int j = begin; j < end; j++) cost[i][section] += distance[i][j] / (end - begin);
        }
        int[] sections = match(cost);
        int[] owners = new int[count];
        if (sections != null) {
            for (int i = 0; i < n; i++) Arrays.fill(owners, sections[i] * count / n, (sections[i] + 1) * count / n, i);
            return owners;
        }

        // 等分边界恰好切过施工半径时，先匹配每人独占的起点，再把余格补给能到达的邻队。
        int[] seeds = match(distance);
        if (seeds == null) return null;
        Arrays.fill(owners, -1);
        int[] loads = new int[n];
        for (int i = 0; i < n; i++) owners[seeds[i]] = i;
        for (int j = 0; j < count; j++) {
            if (owners[j] >= 0) continue;
            double best = Double.POSITIVE_INFINITY;
            for (int i = 0; i < n; i++) {
                double score = distance[i][j] + 4.0 * Math.abs(j - seeds[i]) + 8.0 * loads[i];
                if (score < best) { owners[j] = i; best = score; }
            }
            if (owners[j] < 0) return null;
            loads[owners[j]]++;
        }
        return owners;
    }

    // 先按壕线长度等距布岗，再按完工时的路程配人。施工时的分段和临时帮工不占用防守位。
    static int[] posts(double length, double[] along, double[] penalty, double[][] travel) {
        int n = travel.length, m = along.length;
        if (n == 0 || m < n) return null;
        double[][] spacing = new double[n][m];
        for (int i = 0; i < n; i++) {
            double center = length * (i + .5) / n;
            for (int j = 0; j < m; j++) spacing[i][j] = Math.abs(along[j] - center) + penalty[j];
        }
        int[] sites = match(spacing);
        if (sites == null) return null;
        double[][] cost = new double[n][n];
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) cost[i][j] = travel[i][sites[j]];
        int[] assigned = match(cost);
        if (assigned == null) {
            // 施工后壕底被截断：保留能走通的原岗，其余人就近补位，不跨墙分配。
            boolean[] preferred = new boolean[m];
            for (int j : sites) preferred[j] = true;
            for (int i = 0; i < n; i++) for (int j = 0; j < m; j++)
                spacing[i][j] = travel[i][j] + (preferred[j] ? 0 : length + penalty[j]);
            return match(spacing);
        }
        for (int i = 0; i < n; i++) assigned[i] = sites[assigned[i]];
        return assigned;
    }

    // 最小总代价匹配。允许重新分配先前的选择，保留只有一人够得着的远段。
    private static int[] match(double[][] cost) {
        int n = cost.length, m = cost[0].length;
        double[] row = new double[n + 1], col = new double[m + 1];
        int[] worker = new int[m + 1], prev = new int[m + 1];
        for (int i = 1; i <= n; i++) {
            worker[0] = i;
            int j = 0;
            double[] slack = new double[m + 1];
            boolean[] seen = new boolean[m + 1];
            Arrays.fill(slack, Double.POSITIVE_INFINITY);
            do {
                seen[j] = true;
                int k = worker[j], next = 0;
                double delta = Double.POSITIVE_INFINITY;
                for (int b = 1; b <= m; b++) if (!seen[b]) {
                    double d = cost[k - 1][b - 1] - row[k] - col[b];
                    if (d < slack[b]) { slack[b] = d; prev[b] = j; }
                    if (slack[b] < delta) { delta = slack[b]; next = b; }
                }
                if (next == 0) return null;
                for (int b = 0; b <= m; b++) {
                    if (seen[b]) { row[worker[b]] += delta; col[b] -= delta; }
                    else slack[b] -= delta;
                }
                j = next;
            } while (worker[j] != 0);
            do {
                worker[j] = worker[prev[j]];
                j = prev[j];
            } while (j != 0);
        }
        int[] assignment = new int[n];
        for (int j = 1; j <= m; j++) if (worker[j] != 0) assignment[worker[j] - 1] = j - 1;
        return assignment;
    }
}
