package tn.ecole.fun.bi;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.ecole.fun.model.*;
import tn.ecole.fun.repo.*;
import tn.ecole.fun.service.PaymentService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi-service;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "app.seed-demo=false",
        "app.superadmin-password=test-superadmin-password"
})
@AutoConfigureMockMvc
@Transactional
class BiServiceTest {
    @Autowired private BiService biService;
    @Autowired private MockMvc mockMvc;
    @Autowired private SchoolRepository schools;
    @Autowired private AppUserRepository users;
    @Autowired private SchoolClassRepository classes;
    @Autowired private StudentRepository students;
    @Autowired private SubjectRepository subjects;
    @Autowired private GradeRepository grades;
    @Autowired private PaymentRepository payments;
    @Autowired private PaymentService paymentService;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void aggregatesAreSchoolScopedAndUseWeightedStudentAverages() throws Exception {
        School school = school("BI School");
        School otherSchool = school("Other School");
        AppUser admin = createUser(school, "bi-admin", Role.ADMIN);
        createUser(school, "bi-teacher", Role.TEACHER);
        AppUser parent = createUser(school, "bi-parent", Role.PARENT);
        SchoolClass schoolClass = schoolClass(school, "CE1", 5);
        Student alice = student(school, schoolClass, "Alice", "Martin", "100");
        Student benoit = student(school, schoolClass, "Benoît", "Durand", "50");
        alice.setParent(parent);
        alice.setAnneeScolaire("2024-2025");
        benoit.setParent(parent);
        benoit.setAnneeScolaire("2025-2026");
        students.saveAll(List.of(alice, benoit));

        SchoolClass otherClass = schoolClass(otherSchool, "CE1", 5);
        Student foreignStudent = student(otherSchool, otherClass, "Foreign", "Student", "900");
        Student deletedStudent = student(school, schoolClass, "Deleted", "Student", "500");
        deletedStudent.setDeleted(true);
        students.save(deletedStudent);

        Subject mathematics = subject(school, "Mathématiques", 2);
        Subject french = subject(school, "Français", 1);
        grade(school, alice, mathematics, 8, 1);
        grade(school, alice, mathematics, 6, 2);
        grade(school, alice, french, 12, 1);
        grade(school, alice, french, 10, 2);
        Grade deletedGrade = new Grade();
        deletedGrade.setSchool(school);
        deletedGrade.setStudent(alice);
        deletedGrade.setSubject(mathematics);
        deletedGrade.setScore(20);
        deletedGrade.setTrimester(2);
        deletedGrade.setDeleted(true);
        grades.save(deletedGrade);
        grade(otherSchool, foreignStudent, subject(otherSchool, "Autre", 1), 20, 1);

        Payment payment = new Payment();
        payment.setSchool(school);
        payment.setStudent(alice);
        payment.setAmount(new BigDecimal("40"));
        payment.setPaidAt(LocalDate.now());
        payments.save(payment);
        Payment deletedPayment = new Payment();
        deletedPayment.setSchool(school);
        deletedPayment.setStudent(alice);
        deletedPayment.setAmount(new BigDecimal("1000"));
        deletedPayment.setPaidAt(LocalDate.now());
        deletedPayment.setDeleted(true);
        payments.save(deletedPayment);
        Payment foreignPayment = new Payment();
        foreignPayment.setSchool(otherSchool);
        foreignPayment.setStudent(foreignStudent);
        foreignPayment.setAmount(new BigDecimal("900"));
        foreignPayment.setPaidAt(LocalDate.now());
        payments.save(foreignPayment);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        admin.getUsername(), "password",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

        GeneralBiDto general = biService.general();
        assertThat(general.studentCount()).isEqualTo(2);
        assertThat(general.teacherCount()).isEqualTo(1);
        assertThat(general.classCount()).isEqualTo(1);
        assertThat(general.classes().get(0).studentCount()).isEqualTo(2);
        assertThat(general.classes().get(0).alert()).isEqualTo("sous-remplie");

        FinancialBiDto financial = biService.financial();
        assertThat(financial.expected()).isEqualByComparingTo("150");
        assertThat(financial.collected()).isEqualByComparingTo("40");
        assertThat(financial.outstanding()).isEqualByComparingTo("110");
        assertThat(financial.overdueFamilyCount()).isEqualTo(1);
        assertThat(financial.overdueStudents()).hasSize(2);
        assertThat(financial.monthlyRevenue()).hasSize(1);
        assertThat(financial.monthlyRevenue().get(0).amount()).isEqualByComparingTo("40");

        PedagogicalBiDto pedagogical = biService.pedagogical();
        assertThat(pedagogical.byClass()).hasSize(1);
        assertThat(pedagogical.byClass().get(0).average()).isEqualTo(25.0 / 3.0);
        assertThat(pedagogical.passRate()).isZero();
        assertThat(pedagogical.failureRate()).isEqualTo(100);
        assertThat(pedagogical.studentsInDifficulty()).hasSize(1);
        assertThat(pedagogical.trimesterEvolution()).hasSize(2);
        assertThat(pedagogical.trimesterEvolution().get(1).changeFromPrevious())
                .isCloseTo(-2.0, org.assertj.core.data.Offset.offset(0.000001));

        RiskBiDto risks = biService.risks();
        assertThat(risks.students()).hasSize(2);
        assertThat(risks.students().get(0).studentId()).isEqualTo(alice.getId());
        assertThat(risks.students().get(0).score()).isEqualTo(100);
        assertThat(risks.students().get(0).level()).isEqualTo("ÉLEVÉ");
        assertThat(risks.students().get(0).reasons()).hasSize(3);

        for (int monthsAgo = 1; monthsAgo <= 3; monthsAgo++) {
            payment(school, alice, "1", LocalDate.now().minusMonths(monthsAgo));
        }
        schoolClass.setCapacity(1);
        classes.save(schoolClass);
        StrategyBiDto strategy = biService.strategy();
        assertThat(strategy.revenueForecast()).hasSize(3);
        assertThat(strategy.enrolmentProjection()).isNotNull();
        assertThat(strategy.enrolmentProjection().schoolYear()).isEqualTo("2026-2027");
        assertThat(strategy.recommendations())
                .anySatisfy(text -> assertThat(text).contains("CE1").contains("ouvrir une section"))
                .anySatisfy(text -> assertThat(text).contains("relancer les 1 famille en retard"));

        mockMvc.perform(get("/bi").with(user("bi-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("bi/index"))
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("href=\"/bi/general\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/finance\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/pedagogie\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/risques\""))));
        List<String> protectedPaths = List.of(
                "/bi", "/bi/general", "/bi/finance", "/bi/pedagogie", "/bi/risques", "/bi/strategie");
        List<String> views = List.of(
                "bi/general", "bi/finance", "bi/pedagogie", "bi/risques", "bi/strategie");
        for (int i = 1; i < protectedPaths.size(); i++) {
            mockMvc.perform(get(protectedPaths.get(i)).with(user("bi-admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(view().name(views.get(i - 1)))
                    .andExpect(content().string(org.hamcrest.Matchers.allOf(
                            org.hamcrest.Matchers.containsString("href=\"/bi/general\""),
                            org.hamcrest.Matchers.containsString("href=\"/bi/finance\""),
                            org.hamcrest.Matchers.containsString("href=\"/bi/pedagogie\""),
                            org.hamcrest.Matchers.containsString("href=\"/bi/risques\""),
                            org.hamcrest.Matchers.containsString("aria-current=\"page\""))));
        }
        mockMvc.perform(get("/bi/risques").with(user("bi-admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Foreign Student"))));
        for (String role : List.of("TEACHER", "ACCOUNTANT", "PARENT", "STUDENT", "SUPER_ADMIN")) {
            for (String path : protectedPaths) {
                mockMvc.perform(get(path).with(user("unauthorized").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void allDetailPagesRenderWhenNoBiDataExists() throws Exception {
        School school = school("Empty BI School");
        createUser(school, "empty-bi-admin", Role.ADMIN);

        for (String path : List.of(
                "/bi/general", "/bi/finance", "/bi/pedagogie", "/bi/risques", "/bi/strategie")) {
            mockMvc.perform(get(path).with(user("empty-bi-admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(
                            org.hamcrest.Matchers.containsString("Pas encore de données")));
        }
    }

    @Test
    void schoolAAdminSeesOnlySchoolAFiguresAcrossBiRoutes() throws Exception {
        School schoolA = school("Isolation School A");
        School schoolB = school("Isolation School B");
        AppUser adminA = createUser(schoolA, "isolation-a-admin", Role.ADMIN);
        createUser(schoolB, "isolation-b-admin", Role.ADMIN);
        createUser(schoolA, "isolation-a-teacher", Role.TEACHER);
        createUser(schoolB, "isolation-b-teacher", Role.TEACHER);
        createUser(schoolB, "isolation-b-teacher-2", Role.TEACHER);

        SchoolClass classA = schoolClass(schoolA, "CE1", "A", 1);
        SchoolClass classB = schoolClass(schoolB, "CE1", "B", 1);
        Student studentA = student(schoolA, classA, "Alice", "A", "100");
        Student secondStudentA = student(schoolA, classA, "Ari", "A", "50");
        studentA.setAnneeScolaire("2025-2026");
        secondStudentA.setAnneeScolaire("2026-2027");
        students.saveAll(List.of(studentA, secondStudentA));
        Student studentB = student(schoolB, classB, "Foreign", "Student", "900");
        Student secondStudentB = student(schoolB, classB, "Other", "Foreign", "700");
        students.saveAll(List.of(studentB, secondStudentB));

        Subject subjectA = subject(schoolA, "Mathématiques A", 1);
        grade(schoolA, studentA, subjectA, 12, 1);
        grade(schoolA, studentA, subjectA, 14, 2);
        Subject subjectB = subject(schoolB, "Mathématiques B", 1);
        grade(schoolB, studentB, subjectB, 2, 1);
        payment(schoolA, studentA, "10", LocalDate.now());
        payment(schoolB, studentB, "500", LocalDate.now());

        SecurityContextHolder.getContext().setAuthentication(authentication(adminA));
        List<String> paths = List.of(
                "/bi/general", "/bi/finance", "/bi/pedagogie",
                "/bi/risques", "/bi/strategie");
        for (String path : paths) {
            MvcResult result = mockMvc.perform(get(path)
                            .with(user(adminA.getUsername()).roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andReturn();
            assertSchoolAScopedModel(result, path, studentA.getId(), studentB.getId());
        }
    }

    @Test
    void teacherStudentAndParentReceiveForbiddenOnBiDashboard() throws Exception {
        School school = school("BI Access School");
        for (Role role : List.of(Role.TEACHER, Role.STUDENT, Role.PARENT)) {
            AppUser account = createUser(school, "bi-access-" + role.name().toLowerCase(), role);
            mockMvc.perform(get("/bi").with(user(account.getUsername()).roles(role.name())))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void decisionnelMenuLinkIsVisibleOnlyToAdminsAndOpensFourBiPages() throws Exception {
        School school = school("BI Menu School");
        AppUser admin = createUser(school, "bi-menu-admin", Role.ADMIN);
        AppUser teacher = createUser(school, "bi-menu-teacher", Role.TEACHER);

        mockMvc.perform(get("/").with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("href=\"/bi\""),
                        org.hamcrest.Matchers.containsString("📊 Décisionnel"))));

        mockMvc.perform(get("/").with(user(teacher.getUsername()).roles("TEACHER")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("📊 Décisionnel"))));

        mockMvc.perform(get("/bi").with(user(admin.getUsername()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("href=\"/bi/general\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/finance\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/pedagogie\""),
                        org.hamcrest.Matchers.containsString("href=\"/bi/risques\""))));
    }

    @Test
    void schoolBPaymentDoesNotChangeSchoolAFinancialTotals() {
        School schoolA = school("Finance Isolation A");
        School schoolB = school("Finance Isolation B");
        AppUser adminA = createUser(schoolA, "finance-isolation-a-admin", Role.ADMIN);
        AppUser adminB = createUser(schoolB, "finance-isolation-b-admin", Role.ADMIN);
        SchoolClass classA = schoolClass(schoolA, "CE1", 10);
        SchoolClass classB = schoolClass(schoolB, "CE1", 10);
        Student studentA = student(schoolA, classA, "Local", "Student", "100");
        Student studentB = student(schoolB, classB, "Foreign", "Student", "900");
        payment(schoolA, studentA, "10", LocalDate.now());

        SecurityContextHolder.getContext().setAuthentication(authentication(adminA));
        FinancialBiDto before = biService.financial();

        SecurityContextHolder.getContext().setAuthentication(authentication(adminB));
        Payment schoolBPayment = new Payment();
        schoolBPayment.setStudent(studentB);
        schoolBPayment.setAmount(new BigDecimal("75"));
        schoolBPayment.setMethod(PayMethod.CASH);
        schoolBPayment.setPaidAt(LocalDate.now());
        paymentService.register(schoolBPayment, adminB);

        SecurityContextHolder.getContext().setAuthentication(authentication(adminA));
        FinancialBiDto after = biService.financial();
        assertThat(after.expected()).isEqualByComparingTo(before.expected());
        assertThat(after.collected()).isEqualByComparingTo(before.collected());
        assertThat(after.outstanding()).isEqualByComparingTo(before.outstanding());
        assertThat(after.expected()).isEqualByComparingTo("100");
        assertThat(after.collected()).isEqualByComparingTo("10");
    }

    private void assertSchoolAScopedModel(
            MvcResult result, String path, Long studentAId, Long studentBId) throws Exception {
        assertThat(result.getModelAndView()).isNotNull();
        var model = result.getModelAndView().getModel();
        List<String> expectedAttributes = switch (path) {
            case "/bi/general", "/bi/finance" -> List.of("general", "finance");
            case "/bi/pedagogie" -> List.of("pedagogie", "finance");
            case "/bi/risques" -> List.of("risques", "finance");
            case "/bi/strategie" -> List.of("strategie");
            default -> throw new IllegalArgumentException("Unexpected BI path: " + path);
        };
        assertThat(model.keySet()).containsAll(expectedAttributes);

        if (model.get("general") instanceof GeneralBiDto general) {
            assertThat(general.studentCount()).isEqualTo(2);
            assertThat(general.teacherCount()).isEqualTo(1);
            assertThat(general.classCount()).isEqualTo(1);
            assertThat(general.classes()).extracting(GeneralBiDto.ClassOccupancy::label)
                    .containsExactly("CE1 A");
        }
        if (model.get("finance") instanceof FinancialBiDto finance) {
            assertThat(finance.expected()).isEqualByComparingTo("150");
            assertThat(finance.collected()).isEqualByComparingTo("10");
            assertThat(finance.outstanding()).isEqualByComparingTo("140");
            assertThat(finance.overdueStudents())
                    .extracting(FinancialBiDto.StudentDebt::studentId)
                    .contains(studentAId)
                    .doesNotContain(studentBId);
        }
        if (model.get("pedagogie") instanceof PedagogicalBiDto pedagogy) {
            assertThat(pedagogy.byClass()).hasSize(1);
            assertThat(pedagogy.byClass().get(0).label()).isEqualTo("CE1 A");
            assertThat(pedagogy.byClass().get(0).average()).isEqualTo(13);
            assertThat(pedagogy.bySubject()).extracting(PedagogicalBiDto.GroupAverage::label)
                    .containsExactly("Mathématiques A");
        }
        if (model.get("risques") instanceof RiskBiDto risks) {
            assertThat(risks.students()).extracting(RiskBiDto.StudentRisk::studentId)
                    .contains(studentAId)
                    .doesNotContain(studentBId);
        } else if (model.get("risques") instanceof List<?> risks) {
            assertThat(risks).extracting(item -> ((RiskBiDto.StudentRisk) item).studentId())
                    .contains(studentAId)
                    .doesNotContain(studentBId);
        }
        if (model.get("strategie") instanceof StrategyBiDto strategy) {
            assertThat(strategy.recommendations())
                    .anySatisfy(text -> assertThat(text).contains("CE1 A"))
                    .noneSatisfy(text -> assertThat(text).contains("CE1 B"));
        }
    }

    private School school(String name) {
        School school = new School();
        school.setName(name);
        return schools.save(school);
    }

    private UsernamePasswordAuthenticationToken authentication(AppUser user) {
        return new UsernamePasswordAuthenticationToken(
                user.getUsername(), "password",
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
    }

    private AppUser createUser(School school, String username, Role role) {
        AppUser user = new AppUser();
        user.setSchool(school);
        user.setUsername(username);
        user.setPassword("password");
        user.setRole(role);
        return users.save(user);
    }

    private SchoolClass schoolClass(School school, String level, int capacity) {
        SchoolClass schoolClass = new SchoolClass();
        schoolClass.setSchool(school);
        schoolClass.setLevel(level);
        schoolClass.setCapacity(capacity);
        return classes.save(schoolClass);
    }

    private SchoolClass schoolClass(School school, String level, String section, int capacity) {
        SchoolClass schoolClass = new SchoolClass();
        schoolClass.setSchool(school);
        schoolClass.setLevel(level);
        schoolClass.setSection(section);
        schoolClass.setCapacity(capacity);
        return classes.save(schoolClass);
    }

    private Student student(School school, SchoolClass schoolClass, String firstName,
                            String lastName, String tuitionDue) {
        Student student = new Student();
        student.setSchool(school);
        student.setSchoolClass(schoolClass);
        student.setFirstName(firstName);
        student.setLastName(lastName);
        student.setTuitionDue(new BigDecimal(tuitionDue));
        return students.save(student);
    }

    private Subject subject(School school, String name, double coefficient) {
        Subject subject = new Subject();
        subject.setSchool(school);
        subject.setName(name);
        subject.setCoefficient(coefficient);
        return subjects.save(subject);
    }

    private void grade(School school, Student student, Subject subject, double score, int trimester) {
        Grade grade = new Grade();
        grade.setSchool(school);
        grade.setStudent(student);
        grade.setSubject(subject);
        grade.setScore(score);
        grade.setTrimester(trimester);
        grades.save(grade);
    }

    private void payment(School school, Student student, String amount, LocalDate paidAt) {
        Payment payment = new Payment();
        payment.setSchool(school);
        payment.setStudent(student);
        payment.setAmount(new BigDecimal(amount));
        payment.setPaidAt(paidAt);
        payments.save(payment);
    }
}
