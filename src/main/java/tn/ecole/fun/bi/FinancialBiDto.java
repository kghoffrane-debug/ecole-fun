package tn.ecole.fun.bi;

import java.math.BigDecimal;
import java.util.List;

public record FinancialBiDto(
        BigDecimal expected,
        BigDecimal collected,
        BigDecimal outstanding,
        double recoveryRate,
        long overdueFamilyCount,
        List<ClassFinance> byClass,
        List<MonthlyRevenue> monthlyRevenue,
        List<StudentDebt> overdueStudents) {

    public record ClassFinance(
            Long classId,
            String label,
            BigDecimal expected,
            BigDecimal collected,
            BigDecimal outstanding) {}

    public record MonthlyRevenue(int year, int month, BigDecimal amount) {}

    public record StudentDebt(
            Long studentId,
            String studentName,
            BigDecimal tuitionDue,
            BigDecimal amountPaid,
            BigDecimal outstanding) {}
}
