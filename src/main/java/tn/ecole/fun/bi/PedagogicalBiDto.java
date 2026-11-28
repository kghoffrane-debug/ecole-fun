package tn.ecole.fun.bi;

import java.util.List;

public record PedagogicalBiDto(
        List<GroupAverage> byClass,
        List<GroupAverage> byLevel,
        List<GroupAverage> bySubject,
        double passRate,
        double failureRate,
        List<StudentPerformance> studentsInDifficulty,
        List<TrimesterAverage> trimesterEvolution) {

    public record GroupAverage(
            Long groupId,
            String label,
            double average,
            long studentCount) {}

    public record StudentPerformance(
            Long studentId,
            String studentName,
            String classLabel,
            double average) {}

    public record TrimesterAverage(int trimester, double average, Double changeFromPrevious) {}
}
