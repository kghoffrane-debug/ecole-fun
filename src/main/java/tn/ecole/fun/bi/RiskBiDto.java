package tn.ecole.fun.bi;

import java.math.BigDecimal;
import java.util.List;

public record RiskBiDto(List<StudentRisk> students) {

    public record StudentRisk(
            Long studentId,
            String studentName,
            String classLabel,
            int score,
            String level,
            Double average,
            BigDecimal outstanding,
            List<String> reasons) {}
}
