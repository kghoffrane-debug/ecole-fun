package tn.ecole.fun.bi;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.ecole.fun.model.Role;
import tn.ecole.fun.model.School;
import tn.ecole.fun.repo.BiRepository;
import tn.ecole.fun.service.CurrentUserService;
import tn.ecole.fun.bi.PedagogicalBiDto.GroupAverage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class BiService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Pattern SCHOOL_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");
    private static final String INSUFFICIENT_REVENUE =
            "Prévision indisponible : au moins 3 mois historiques distincts sont nécessaires.";
    private static final String INSUFFICIENT_SCHOOL_YEARS =
            "Projection indisponible : au moins 2 années scolaires au format AAAA-AAAA sont nécessaires.";
    private final BiRepository biRepository;
    private final CurrentUserService currentUser;

    public BiService(BiRepository biRepository, CurrentUserService currentUser) {
        this.biRepository = biRepository;
        this.currentUser = currentUser;
    }

    public GeneralBiDto general() {
        School school = currentUser.school();
        List<GeneralBiDto.LevelCount> levels = biRepository.countStudentsByLevel(school).stream()
                .map(row -> new GeneralBiDto.LevelCount(row.getLevel(), value(row.getStudentCount())))
                .toList();
        List<GeneralBiDto.ClassOccupancy> classes = biRepository.classPopulations(school).stream()
                .map(row -> {
                    long students = value(row.getStudentCount());
                    int capacity = row.getCapacity() == null ? 0 : row.getCapacity();
                    double percentage = capacity <= 0
                            ? (students == 0 ? 0 : 100)
                            : students * 100.0 / capacity;
                    String alert = students > capacity
                            ? "surchargée"
                            : capacity > 0 && percentage < 50 ? "sous-remplie" : null;
                    return new GeneralBiDto.ClassOccupancy(
                            row.getClassId(), row.getLabel(), students, capacity, percentage, alert);
                })
                .toList();
        return new GeneralBiDto(
                biRepository.countStudents(school),
                biRepository.countUsersByRole(school, Role.TEACHER),
                biRepository.countClasses(school),
                levels,
                classes);
    }

    public FinancialBiDto financial() {
        School school = currentUser.school();
        BigDecimal expected = money(biRepository.totalTuitionDue(school));
        BigDecimal collected = money(biRepository.totalPayments(school));
        BigDecimal outstanding = expected.subtract(collected).max(ZERO);
        double recoveryRate = expected.signum() == 0
                ? 0
                : collected.multiply(BigDecimal.valueOf(100))
                        .divide(expected, 4, RoundingMode.HALF_UP).doubleValue();

        List<BiRepository.StudentFinanceRow> studentRows = biRepository.studentFinances(school);
        Map<Long, ClassFinanceAccumulator> classTotals = new LinkedHashMap<>();
        for (BiRepository.StudentFinanceRow row : studentRows) {
            Long classId = row.getClassId();
            classTotals.computeIfAbsent(classId, ignored ->
                            new ClassFinanceAccumulator(
                                    classId, row.getClassLabel() == null ? "Non affecté" : row.getClassLabel()))
                    .add(money(row.getTuitionDue()), money(row.getAmountPaid()));
        }
        Set<Long> overdueParents = new HashSet<>();
        long overdueStudentsWithoutParent = 0;
        for (BiRepository.StudentFinanceRow row : studentRows) {
            if (money(row.getTuitionDue()).subtract(money(row.getAmountPaid())).signum() <= 0) continue;
            if (row.getParentId() == null) overdueStudentsWithoutParent++;
            else overdueParents.add(row.getParentId());
        }
        long overdueFamilyCount = overdueParents.size() + overdueStudentsWithoutParent;
        List<FinancialBiDto.ClassFinance> byClass = classTotals.values().stream()
                .map(ClassFinanceAccumulator::toDto)
                .sorted(Comparator.comparing(FinancialBiDto.ClassFinance::label))
                .toList();
        List<FinancialBiDto.MonthlyRevenue> monthly = biRepository.revenueByMonth(school).stream()
                .map(row -> new FinancialBiDto.MonthlyRevenue(
                        row.getYear(), row.getMonth(), money(row.getAmount())))
                .toList();
        List<FinancialBiDto.StudentDebt> debts = studentRows.stream()
                .map(row -> {
                    BigDecimal due = money(row.getTuitionDue());
                    BigDecimal paid = money(row.getAmountPaid());
                    BigDecimal remaining = due.subtract(paid).max(ZERO);
                    return new FinancialBiDto.StudentDebt(
                            row.getStudentId(), fullName(row.getFirstName(), row.getLastName()),
                            due, paid, remaining);
                })
                .filter(debt -> debt.outstanding().signum() > 0)
                .sorted(Comparator.comparing(FinancialBiDto.StudentDebt::outstanding).reversed()
                        .thenComparing(FinancialBiDto.StudentDebt::studentName))
                .toList();
        return new FinancialBiDto(
                expected, collected, outstanding, recoveryRate, overdueFamilyCount, byClass, monthly, debts);
    }

    public PedagogicalBiDto pedagogical() {
        School school = currentUser.school();
        Map<Long, StudentAverage> studentAverages = studentAverages(
                biRepository.studentSubjectAverages(school));
        List<StudentAverage> withAverage = studentAverages.values().stream()
                .filter(student -> student.average() != null)
                .toList();

        Map<Long, GroupAverage> byClass = new LinkedHashMap<>();
        Map<String, GroupAverage> byLevel = new LinkedHashMap<>();
        Map<Long, GroupAccumulator> classGroups = new LinkedHashMap<>();
        Map<String, GroupAccumulator> levelGroups = new LinkedHashMap<>();
        for (StudentAverage student : withAverage) {
            if (student.classId != null) {
                classGroups.computeIfAbsent(student.classId,
                                ignored -> new GroupAccumulator(student.classLabel))
                        .add(student.average());
            }
            if (student.level != null) {
                levelGroups.computeIfAbsent(student.level,
                                ignored -> new GroupAccumulator(student.level))
                        .add(student.average());
            }
        }
        classGroups.forEach((id, group) -> byClass.put(id,
                new GroupAverage(id, group.label, group.average(), group.count)));
        levelGroups.forEach((level, group) -> byLevel.put(level,
                new GroupAverage(null, level, group.average(), group.count)));

        long passed = withAverage.stream().filter(student -> student.average() >= 10).count();
        long failed = withAverage.size() - passed;
        double passRate = percentage(passed, withAverage.size());
        double failureRate = percentage(failed, withAverage.size());
        List<PedagogicalBiDto.StudentPerformance> difficulties = withAverage.stream()
                .filter(student -> student.average() < 10)
                .map(student -> new PedagogicalBiDto.StudentPerformance(
                        student.id, student.name,
                        student.classLabel == null ? "Non affecté" : student.classLabel,
                        student.average()))
                .sorted(Comparator.comparingDouble(PedagogicalBiDto.StudentPerformance::average)
                        .thenComparing(PedagogicalBiDto.StudentPerformance::studentName))
                .toList();

        List<GroupAverage> subjects = biRepository.subjectAverages(school).stream()
                .map(row -> new GroupAverage(
                        row.getSubjectId(), row.getSubjectName(), number(row.getAverageScore()),
                        value(row.getStudentCount())))
                .toList();
        List<PedagogicalBiDto.TrimesterAverage> trimesterEvolution =
                trimesterEvolution(biRepository.studentSubjectTrimesterAverages(school));

        return new PedagogicalBiDto(
                byClass.values().stream().sorted(Comparator.comparing(GroupAverage::label)).toList(),
                byLevel.values().stream().sorted(Comparator.comparing(GroupAverage::label)).toList(),
                subjects,
                passRate,
                failureRate,
                difficulties,
                trimesterEvolution);
    }

    public RiskBiDto risks() {
        School school = currentUser.school();
        Map<Long, StudentAverage> averages = studentAverages(
                biRepository.studentSubjectAverages(school));
        Map<Long, Map<Integer, Double>> trimesterAverages = studentTrimesterAverages(
                biRepository.studentSubjectTrimesterAverages(school));

        List<RiskBiDto.StudentRisk> risks = new ArrayList<>();
        for (BiRepository.StudentFinanceRow student : biRepository.studentFinances(school)) {
            StudentAverage annual = averages.get(student.getStudentId());
            Double average = annual == null ? null : annual.average();
            BigDecimal due = money(student.getTuitionDue());
            BigDecimal outstanding = due.subtract(money(student.getAmountPaid())).max(ZERO);
            List<String> reasons = new ArrayList<>();
            int score = 0;
            if (average != null && average < 10) {
                score += 40;
                reasons.add("Moyenne générale inférieure à 10/20.");
            }
            if (hasTrimesterDecline(trimesterAverages.get(student.getStudentId()))) {
                score += 30;
                reasons.add("Baisse de la moyenne entre les deux derniers trimestres évalués.");
            }
            if (due.signum() > 0
                    && outstanding.compareTo(due.multiply(BigDecimal.valueOf(0.5))) > 0) {
                score += 30;
                reasons.add("Plus de 50 % des frais de scolarité restent impayés.");
            }
            String level = score >= 70 ? "ÉLEVÉ" : score >= 30 ? "MOYEN" : "FAIBLE";
            risks.add(new RiskBiDto.StudentRisk(
                    student.getStudentId(),
                    fullName(student.getFirstName(), student.getLastName()),
                    annual == null || annual.classLabel == null ? "Non affecté" : annual.classLabel,
                    score,
                    level,
                    average,
                    outstanding,
                    List.copyOf(reasons)));
        }
        risks.sort(Comparator.comparingInt(RiskBiDto.StudentRisk::score).reversed()
                .thenComparing(RiskBiDto.StudentRisk::studentName));
        return new RiskBiDto(List.copyOf(risks));
    }

    public StrategyBiDto strategy() {
        School school = currentUser.school();
        GeneralBiDto general = general();
        FinancialBiDto financial = financial();
        YearMonth currentMonth = YearMonth.now();
        YearMonth lastCompletedMonth = currentMonth.minusMonths(1);
        LocalDate throughDate = lastCompletedMonth.atEndOfMonth();
        List<BiRepository.MonthlyRevenueRow> historicalRevenue =
                biRepository.historicalRevenueByMonth(school, throughDate);

        String revenueStatus = INSUFFICIENT_REVENUE;
        List<StrategyBiDto.RevenueForecast> revenueForecast = List.of();
        BigDecimal revenueTotal = null;
        if (historicalRevenue.size() >= 3) {
            BiRepository.MonthlyRevenueRow latestRow =
                    historicalRevenue.get(historicalRevenue.size() - 1);
            YearMonth latestMonth = YearMonth.of(latestRow.getYear(), latestRow.getMonth());
            if (latestMonth.isBefore(lastCompletedMonth.minusMonths(2))) {
                revenueStatus =
                        "Prévision indisponible : les dernières recettes enregistrées datent de plus de 3 mois.";
            } else {
                revenueStatus = "Prévision fondée sur une régression linéaire des recettes mensuelles.";
                List<Double> x = historicalRevenue.stream()
                        .map(row -> (double) monthIndex(row.getYear(), row.getMonth()))
                        .toList();
                List<Double> y = historicalRevenue.stream()
                        .map(row -> money(row.getAmount()).doubleValue())
                        .toList();
                List<StrategyBiDto.RevenueForecast> forecast = new ArrayList<>();
                BigDecimal total = ZERO;
                for (int monthsAhead = 1; monthsAhead <= 3; monthsAhead++) {
                    YearMonth month = currentMonth.plusMonths(monthsAhead);
                    double estimate = linearForecast(
                            x, y, monthIndex(month.getYear(), month.getMonthValue()));
                    BigDecimal amount = BigDecimal.valueOf(Math.max(0, estimate))
                            .setScale(2, RoundingMode.HALF_UP);
                    forecast.add(new StrategyBiDto.RevenueForecast(
                            month.getYear(), month.getMonthValue(), amount));
                    total = total.add(amount);
                }
                revenueForecast = List.copyOf(forecast);
                revenueTotal = total;
            }
        }

        List<BiRepository.SchoolYearCountRow> schoolYearRows =
                biRepository.studentsBySchoolYear(school);
        Map<Integer, Long> studentCountsByYear = new TreeMap<>();
        boolean invalidSchoolYear = false;
        for (BiRepository.SchoolYearCountRow row : schoolYearRows) {
            Matcher matcher = SCHOOL_YEAR.matcher(row.getSchoolYear());
            if (!matcher.matches()) continue;
            int startYear = Integer.parseInt(matcher.group(1));
            int endYear = Integer.parseInt(matcher.group(2));
            if (endYear != startYear + 1
                    || studentCountsByYear.putIfAbsent(startYear, value(row.getStudentCount())) != null) {
                invalidSchoolYear = true;
            }
        }
        String enrolmentStatus = INSUFFICIENT_SCHOOL_YEARS;
        StrategyBiDto.EnrolmentProjection enrolmentProjection = null;
        if (invalidSchoolYear) {
            enrolmentStatus =
                    "Projection indisponible : les années scolaires enregistrées sont incohérentes.";
        } else if (studentCountsByYear.size() >= 2) {
            List<Double> years = studentCountsByYear.entrySet().stream()
                    .map(entry -> (double) entry.getKey())
                    .toList();
            List<Double> counts = studentCountsByYear.values().stream()
                    .map(Long::doubleValue)
                    .toList();
            int latestYear = studentCountsByYear.keySet().stream().mapToInt(Integer::intValue).max()
                    .orElseThrow();
            long projectedStudents = Math.max(0, Math.round(
                    linearForecast(years, counts, latestYear + 1)));
            enrolmentProjection = new StrategyBiDto.EnrolmentProjection(
                    (latestYear + 1) + "-" + (latestYear + 2), projectedStudents);
            enrolmentStatus = "Projection fondée sur les effectifs observés par année scolaire.";
        }

        List<String> recommendations = recommendations(general, financial);
        return new StrategyBiDto(
                revenueStatus, historicalRevenue.size(), revenueForecast, revenueTotal,
                enrolmentStatus, studentCountsByYear.size(), enrolmentProjection, recommendations);
    }

    private List<String> recommendations(GeneralBiDto general, FinancialBiDto financial) {
        List<String> recommendations = new ArrayList<>();
        general.classes().stream()
                .filter(schoolClass -> "surchargée".equals(schoolClass.alert()))
                .forEach(schoolClass -> recommendations.add(
                        "La classe " + schoolClass.label()
                                + " dépasse sa capacité : ouvrir une section."));
        if (financial.overdueFamilyCount() > 0) {
            String familyNoun = financial.overdueFamilyCount() == 1
                    ? "famille en retard." : "familles en retard.";
            recommendations.add(String.format(Locale.FRANCE,
                    "Le taux de recouvrement est de %.1f %% : relancer les %d %s",
                    financial.recoveryRate(), financial.overdueFamilyCount(), familyNoun));
        }
        if (recommendations.isEmpty()) {
            if (general.studentCount() == 0 && financial.expected().signum() == 0) {
                recommendations.add(
                        "Pas encore de données suffisantes pour établir une recommandation fiable.");
            } else {
                recommendations.add("Aucune recommandation prioritaire à partir des données disponibles.");
            }
        }
        return List.copyOf(recommendations);
    }

    private static long monthIndex(int year, int month) {
        return year * 12L + month - 1;
    }

    private static double linearForecast(List<Double> x, List<Double> y, double target) {
        double meanX = x.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double meanY = y.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double covariance = 0;
        double variance = 0;
        for (int i = 0; i < x.size(); i++) {
            double xDifference = x.get(i) - meanX;
            covariance += xDifference * (y.get(i) - meanY);
            variance += xDifference * xDifference;
        }
        if (variance == 0) return meanY;
        double slope = covariance / variance;
        return meanY + slope * (target - meanX);
    }

    private Map<Long, StudentAverage> studentAverages(
            List<BiRepository.StudentSubjectAverageRow> rows) {
        Map<Long, StudentAverage> averages = new LinkedHashMap<>();
        for (BiRepository.StudentSubjectAverageRow row : rows) {
            StudentAverage student = averages.computeIfAbsent(row.getStudentId(),
                    ignored -> new StudentAverage(
                            row.getStudentId(), row.getStudentName(), row.getClassId(),
                            row.getClassLabel(), row.getLevel()));
            student.add(number(row.getAverageScore()), number(row.getCoefficient()));
        }
        return averages;
    }

    private List<PedagogicalBiDto.TrimesterAverage> trimesterEvolution(
            List<BiRepository.StudentSubjectTrimesterAverageRow> rows) {
        Map<Integer, GroupAccumulator> averagesByTrimester = new TreeMap<>();
        Map<Long, Map<Integer, WeightedAverage>> studentTerms = new HashMap<>();
        for (BiRepository.StudentSubjectTrimesterAverageRow row : rows) {
            studentTerms.computeIfAbsent(row.getStudentId(), ignored -> new HashMap<>())
                    .computeIfAbsent(row.getTrimester(), ignored -> new WeightedAverage())
                    .add(number(row.getAverageScore()), number(row.getCoefficient()));
        }
        for (Map<Integer, WeightedAverage> terms : studentTerms.values()) {
            terms.forEach((trimester, weighted) -> {
                Double average = weighted.average();
                if (average != null) {
                    averagesByTrimester.computeIfAbsent(trimester,
                            ignored -> new GroupAccumulator(null)).add(average);
                }
            });
        }
        List<PedagogicalBiDto.TrimesterAverage> result = new ArrayList<>();
        Double previous = null;
        for (Map.Entry<Integer, GroupAccumulator> entry : averagesByTrimester.entrySet()) {
            double average = entry.getValue().average();
            result.add(new PedagogicalBiDto.TrimesterAverage(
                    entry.getKey(), average, previous == null ? null : average - previous));
            previous = average;
        }
        return List.copyOf(result);
    }

    private Map<Long, Map<Integer, Double>> studentTrimesterAverages(
            List<BiRepository.StudentSubjectTrimesterAverageRow> rows) {
        Map<Long, Map<Integer, WeightedAverage>> weighted = new HashMap<>();
        for (BiRepository.StudentSubjectTrimesterAverageRow row : rows) {
            weighted.computeIfAbsent(row.getStudentId(), ignored -> new HashMap<>())
                    .computeIfAbsent(row.getTrimester(), ignored -> new WeightedAverage())
                    .add(number(row.getAverageScore()), number(row.getCoefficient()));
        }
        Map<Long, Map<Integer, Double>> result = new HashMap<>();
        weighted.forEach((studentId, terms) -> {
            Map<Integer, Double> validTerms = new TreeMap<>();
            terms.forEach((term, average) -> {
                if (average.average() != null) validTerms.put(term, average.average());
            });
            result.put(studentId, validTerms);
        });
        return result;
    }

    private boolean hasTrimesterDecline(Map<Integer, Double> averages) {
        if (averages == null || averages.size() < 2) return false;
        List<Double> latest = averages.values().stream().skip(averages.size() - 2L).toList();
        return latest.get(1) < latest.get(0);
    }

    private static double percentage(long value, long total) {
        return total == 0 ? 0 : value * 100.0 / total;
    }

    private static String fullName(String firstName, String lastName) {
        return ((firstName == null ? "" : firstName) + " "
                + (lastName == null ? "" : lastName)).trim();
    }

    private static long value(Long value) {
        return value == null ? 0 : value;
    }

    private static double number(Double value) {
        return value == null ? 0 : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    private static final class ClassFinanceAccumulator {
        private final Long classId;
        private final String label;
        private BigDecimal expected = ZERO;
        private BigDecimal collected = ZERO;

        private ClassFinanceAccumulator(Long classId, String label) {
            this.classId = classId;
            this.label = label;
        }

        private void add(BigDecimal due, BigDecimal paid) {
            expected = expected.add(due);
            collected = collected.add(paid);
        }

        private FinancialBiDto.ClassFinance toDto() {
            return new FinancialBiDto.ClassFinance(
                    classId, label, expected, collected, expected.subtract(collected).max(ZERO));
        }
    }

    private static final class StudentAverage extends WeightedAverage {
        private final Long id;
        private final String name;
        private final Long classId;
        private final String classLabel;
        private final String level;

        private StudentAverage(Long id, String name, Long classId, String classLabel, String level) {
            this.id = id;
            this.name = name;
            this.classId = classId;
            this.classLabel = classLabel;
            this.level = level;
        }
    }

    private static class WeightedAverage {
        private double weightedScore;
        private double coefficientTotal;

        final void add(double score, double coefficient) {
            weightedScore += score * coefficient;
            coefficientTotal += coefficient;
        }

        final Double average() {
            return coefficientTotal == 0 ? null : weightedScore / coefficientTotal;
        }
    }

    private static final class GroupAccumulator {
        private final String label;
        private double total;
        private long count;

        private GroupAccumulator(String label) {
            this.label = label;
        }

        private void add(double value) {
            total += value;
            count++;
        }

        private double average() {
            return count == 0 ? 0 : total / count;
        }
    }
}
