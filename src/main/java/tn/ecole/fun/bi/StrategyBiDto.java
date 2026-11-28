package tn.ecole.fun.bi;

import java.math.BigDecimal;
import java.util.List;

public record StrategyBiDto(
        String revenueForecastStatus,
        int historicalRevenueMonths,
        List<RevenueForecast> revenueForecast,
        BigDecimal nextThreeMonthsRevenueTotal,
        String enrolmentProjectionStatus,
        int historicalSchoolYears,
        EnrolmentProjection enrolmentProjection,
        List<String> recommendations) {

    public record RevenueForecast(int year, int month, BigDecimal amount) {}

    public record EnrolmentProjection(String schoolYear, long projectedStudents) {}
}
