package tn.ecole.fun.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import tn.ecole.fun.model.*;
import tn.ecole.fun.repo.*;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-seed-enabled;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "app.seed-demo=true",
        "app.superadmin-password=test-superadmin-password",
        "app.demo-password=Demo2026!"
})
@Transactional
class DemoSeedEnabledTest {
    @Autowired private SchoolRepository schools;
    @Autowired private AppUserRepository users;
    @Autowired private SchoolClassRepository classes;
    @Autowired private StudentRepository students;
    @Autowired private SubjectRepository subjects;
    @Autowired private GradeRepository grades;
    @Autowired private PaymentRepository payments;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void demoCreatesTwoRichlySeededSchoolsWithFamilySpecificParentAccounts() {
        List<School> seededSchools = schools.findByDeletedFalseOrderByNameAsc();
        assertThat(seededSchools).hasSize(2);
        assertSchoolData(seededSchools, DataLoader.SCHOOL_A, "palmiers");
        assertSchoolData(seededSchools, DataLoader.SCHOOL_B, "oliviers");

        AppUser superAdmin = users.findByUsernameAndDeletedFalse("superadmin").orElseThrow();
        assertThat(superAdmin.getRole()).isEqualTo(Role.SUPER_ADMIN);
        assertThat(superAdmin.getSchool()).isNull();
        assertThat(passwordEncoder.matches("test-superadmin-password", superAdmin.getPassword())).isTrue();
    }

    private void assertSchoolData(List<School> seededSchools, String schoolName, String prefix) {
        School school = seededSchools.stream()
                .filter(item -> schoolName.equals(item.getName()))
                .findFirst().orElseThrow();

        List<AppUser> schoolUsers = users.findBySchoolAndDeletedFalseOrderByFullNameAsc(school);
        assertThat(schoolUsers).hasSize(prefix.equals("palmiers") ? 21 : 22);
        assertThat(schoolUsers).extracting(AppUser::getUsername).contains(
                prefix + "-directeur", prefix + "-prof", prefix + "-compta",
                prefix + "-parent", prefix + "-eleve");
        assertThat(schoolUsers.stream().filter(user -> user.getRole() == Role.ADMIN)).hasSize(1);
        assertThat(schoolUsers.stream().filter(user -> user.getRole() == Role.PARENT))
                .hasSize(prefix.equals("palmiers") ? 17 : 18);
        assertThat(schoolUsers.stream()
                .filter(user -> (prefix + "-directeur").equals(user.getUsername()))
                .findFirst().orElseThrow().getFullName())
                .isEqualTo("Directeur - " + schoolName);
        assertThat(schoolUsers).allSatisfy(user ->
                assertThat(passwordEncoder.matches("Demo2026!", user.getPassword())).isTrue());

        List<SchoolClass> schoolClasses =
                classes.findBySchoolAndDeletedFalseOrderByLevelAscSectionAsc(school);
        assertThat(schoolClasses).hasSizeBetween(3, 4);
        List<Student> schoolStudents =
                students.findBySchoolAndDeletedFalseOrderByLastNameAscFirstNameAsc(school);
        assertThat(schoolStudents).hasSizeBetween(15, 20).hasSize(18);
        assertParentLinksStayWithinSchoolAndFamily(school, prefix, schoolStudents);
        assertThat(subjects.findBySchoolAndDeletedFalseOrderByNameAsc(school)).hasSize(5);

        List<Grade> schoolGrades = grades.findBySchoolAndDeletedFalseOrderByIdDesc(school);
        assertThat(schoolGrades).hasSize(18 * 5 * 3);
        assertThat(schoolGrades).extracting(Grade::getTrimester).contains(1, 2, 3);
        Map<Long, Double> averageByStudent = schoolGrades.stream()
                .collect(Collectors.groupingBy(
                        grade -> grade.getStudent().getId(),
                        Collectors.averagingDouble(Grade::getScore)));
        assertThat(averageByStudent.values()).filteredOn(average -> average < 10).hasSizeGreaterThanOrEqualTo(2);

        List<Payment> schoolPayments =
                payments.findBySchoolAndDeletedFalseOrderByPaidAtDescIdDesc(school);
        assertThat(schoolPayments).isNotEmpty();
        assertThat(schoolPayments.stream()
                .map(payment -> YearMonth.from(payment.getPaidAt()))
                .distinct()).hasSize(6);

        SchoolClass nearlyFull = schoolClasses.stream()
                .filter(schoolClass -> "CE1".equals(schoolClass.getLevel()))
                .findFirst().orElseThrow();
        SchoolClass underfilled = schoolClasses.stream()
                .filter(schoolClass -> "CP".equals(schoolClass.getLevel()))
                .findFirst().orElseThrow();
        assertThat(students.countBySchoolClassAndDeletedFalse(nearlyFull)).isEqualTo(5);
        assertThat(nearlyFull.getCapacity()).isEqualTo(6);
        assertThat(students.countBySchoolClassAndDeletedFalse(underfilled)).isEqualTo(3);
        assertThat(underfilled.getCapacity()).isEqualTo(20);

        assertThat(schoolStudents).extracting(Student::getAnneeScolaire)
                .contains("2025-2026", "2026-2027");
    }

    private void assertParentLinksStayWithinSchoolAndFamily(School school, String prefix,
                                                             List<Student> schoolStudents) {
        String primaryParentUsername = prefix + "-parent";
        List<String> primaryChildren = schoolStudents.stream()
                .filter(student -> student.getParent() != null
                        && primaryParentUsername.equals(student.getParent().getUsername()))
                .map(Student::getFullName)
                .toList();
        if ("palmiers".equals(prefix)) {
            assertThat(primaryChildren).containsExactlyInAnyOrder("Yassine Gharbi", "Lina Gharbi");
        } else {
            assertThat(primaryChildren).containsExactly("Sarra Bouzid");
        }

        for (Student student : schoolStudents) {
            AppUser parent = student.getParent();
            assertThat(parent).isNotNull();
            assertThat(parent.getRole()).isEqualTo(Role.PARENT);
            assertThat(parent.getSchool().getId()).isEqualTo(school.getId());
            if (!primaryParentUsername.equals(parent.getUsername())) {
                assertThat(parent.getFullName()).isEqualTo("Parent de " + student.getFullName());
                assertThat(schoolStudents.stream()
                        .filter(child -> child.getParent() != null
                                && parent.getId().equals(child.getParent().getId()))
                        .count()).isEqualTo(1);
            }
        }
    }
}
