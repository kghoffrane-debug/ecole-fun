package tn.ecole.fun.bi;

import java.util.List;

public record GeneralBiDto(
        long studentCount,
        long teacherCount,
        long classCount,
        List<LevelCount> studentsByLevel,
        List<ClassOccupancy> classes) {

    public record LevelCount(String level, long studentCount) {}

    public record ClassOccupancy(
            Long classId,
            String label,
            long studentCount,
            int capacity,
            double occupancyPercentage,
            String alert) {}
}
