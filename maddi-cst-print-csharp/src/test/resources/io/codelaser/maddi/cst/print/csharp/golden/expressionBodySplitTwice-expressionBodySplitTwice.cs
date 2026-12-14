using Maddi.JavaCompat;
using System;
namespace Org.Example.Split;
public sealed class Validation {
    public static void Main(string[] args) {
        var d = new QualificationValidationData();
        Console.Out.WriteLine(JavaString.ValueOf(d.GetQualificationConclusion() == QualificationConclusion.NotApplicable));
        d.qualificationConclusion = QualificationConclusion.EsigWithQcAndQscd;
        Console.Out.WriteLine(JavaString.ValueOf(d.GetQualificationConclusion()
            == QualificationConclusion.EsigWithQcAndQscd));
    }
    internal enum QualificationConclusion { NotCatching, Incoherent, NotApplicable, EsigWithQcAndQscd }
    internal sealed class QualificationValidationData {
        internal QualificationConclusion? qualificationConclusion;
        public QualificationConclusion? GetQualificationConclusion() =>
            qualificationConclusion == null ||
            qualificationConclusion == QualificationConclusion.NotCatching ||
            qualificationConclusion == QualificationConclusion.Incoherent ? QualificationConclusion.NotApplicable :
            qualificationConclusion;
    }
}
