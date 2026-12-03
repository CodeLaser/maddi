namespace A;
internal sealed class DollarLabel {
    internal static int First(int[][] rows) {
        int found = -1;
        foreach (int[] row in rows) {
            foreach (int v in row) {
                if (v < 0) { goto loop_1_continue; }
                if (v > 0) {
                    found = v;
                    goto loop_1_break;
                }
            }
            loop_1_continue: ;
        }
        loop_1_break: ;
        return found;
    }
}
