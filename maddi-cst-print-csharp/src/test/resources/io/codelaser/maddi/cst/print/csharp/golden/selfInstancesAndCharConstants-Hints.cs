namespace Org.Example.Hintses;
public sealed class Hints {
    public static readonly Hints ERROR_CORRECTION = new Hints();
    public static readonly Hints CHARACTER_SET = new Hints();
    public const char START_A = (char) 103;
    public const char START_B = (char) 104;
    private Hints() { }
    public static int Code(char c) {
        switch (c) {
            case START_A: return 1;
            case START_B: return 2;
            default: return 0;
        }
    }
}
