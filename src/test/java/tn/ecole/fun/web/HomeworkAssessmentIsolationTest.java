package tn.ecole.fun.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tn.ecole.fun.config.DataLoader;
import tn.ecole.fun.model.*;
import tn.ecole.fun.repo.*;
import tn.ecole.fun.service.AssessmentService;
import tn.ecole.fun.service.GradeWriteService;
import tn.ecole.fun.service.HomeworkService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:homework-assessment-isolation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "app.seed-demo=true",
        "app.superadmin-password=test-superadmin-password"
})
@AutoConfigureMockMvc
@Transactional
class HomeworkAssessmentIsolationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private SchoolRepository schools;
    @Autowired private SchoolClassRepository classes;
    @Autowired private SubjectRepository subjects;
    @Autowired private AppUserRepository users;
    @Autowired private StudentRepository students;
    @Autowired private HomeworkRepository homeworks;
    @Autowired private AssessmentRepository assessments;
    @Autowired private PaymentRepository payments;
    @Autowired private MessageRepository messages;
    @Autowired private GradeRepository grades;
    @Autowired private HomeworkService homeworkService;
    @Autowired private AssessmentService assessmentService;
    @Autowired private GradeWriteService gradeWriteService;

    private School schoolA;
    private School schoolB;
    private SchoolClass classA;
    private SchoolClass classB;
    private SchoolClass classAWithoutParent;
    private SchoolClass classBWithoutParent;
    private Subject subjectA;
    private Subject subjectB;
    private Subject subjectNotTaughtByTeacherA;
    private Subject subjectNotTaughtByTeacherB;
    private AppUser teacherA;
    private AppUser teacherB;
    private Homework homeworkA;
    private Homework homeworkB;
    private Assessment assessmentA;
    private Assessment assessmentB;

    @BeforeEach
    void setUp() {
        schoolA = schools.findFirstByName(DataLoader.SCHOOL_A).orElseThrow();
        schoolB = schools.findFirstByName(DataLoader.SCHOOL_B).orElseThrow();
        teacherA = users.findByUsernameAndDeletedFalse("palmiers-prof").orElseThrow();
        teacherB = users.findByUsernameAndDeletedFalse("oliviers-prof").orElseThrow();
        classA = findClass(schoolA, "CE1");
        classB = findClass(schoolB, "CE1");
        classAWithoutParent = findClass(schoolA, "CE2");
        classBWithoutParent = findClass(schoolB, "CP");
        subjectA = findSubject(schoolA, "Mathématiques");
        subjectB = findSubject(schoolB, "Mathématiques");
        homeworkA = findHomework(schoolA, "A-Devoir 1");
        homeworkB = findHomework(schoolB, "B-Devoir 1");
        assessmentA = findAssessment(schoolA, "A-Contrôle 1");
        assessmentB = findAssessment(schoolB, "B-Contrôle 1");

        subjectNotTaughtByTeacherA = createSubject(schoolA, createTeacher(schoolA, "autre-enseignant-a"),
                "A-Matière autre enseignant");
        subjectNotTaughtByTeacherB = createSubject(schoolB, createTeacher(schoolB, "autre-enseignant-b"),
                "B-Matière autre enseignant");

        createHomework(schoolA, classAWithoutParent, subjectA, teacherA, "A-Devoir classe non enfant");
        createHomework(schoolB, classBWithoutParent, subjectB, teacherB, "B-Devoir classe non enfant");
        createAssessment(schoolA, classAWithoutParent, subjectA, teacherA, "A-Contrôle classe non enfant");
        createAssessment(schoolB, classBWithoutParent, subjectB, teacherB, "B-Contrôle classe non enfant");
    }

    @Test
    void studentsSeeOnlyTheirOwnSchoolInBothDirections() throws Exception {
        String homeworkAHtml = mockMvc.perform(get("/homework").with(user("palmiers-eleve").roles("STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String assessmentsAHtml = mockMvc.perform(get("/assessments").with(user("palmiers-eleve").roles("STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(homeworkAHtml).contains("A-Devoir 1").doesNotContain("B-Devoir 1");
        assertThat(assessmentsAHtml).contains("A-Contrôle 1").doesNotContain("B-Contrôle 1");

        String homeworkBHtml = mockMvc.perform(get("/homework").with(user("oliviers-eleve").roles("STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String assessmentsBHtml = mockMvc.perform(get("/assessments").with(user("oliviers-eleve").roles("STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(homeworkBHtml).contains("B-Devoir 1").doesNotContain("A-Devoir 1");
        assertThat(assessmentsBHtml).contains("B-Contrôle 1").doesNotContain("A-Contrôle 1");
    }

    @Test
    void connectedAdminIsExcludedFromUserListAndCannotEditOrDeleteOwnAccount() throws Exception {
        AppUser director = users.findByUsernameAndDeletedFalse("palmiers-directeur").orElseThrow();

        String accountsPage = mockMvc.perform(get("/users").with(user(director.getUsername()).roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(accountsPage).doesNotContain(director.getUsername());
        assertThat(accountsPage).contains("palmiers-prof");

        mockMvc.perform(get("/users/{id}/edit", director.getId())
                        .with(user(director.getUsername()).roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/users/save")
                        .with(user(director.getUsername()).roles("ADMIN"))
                        .with(csrf())
                        .param("id", director.getId().toString())
                        .param("username", director.getUsername())
                        .param("fullName", "Nom modifié")
                        .param("role", "ADMIN"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/users/{id}/delete", director.getId())
                        .with(user(director.getUsername()).roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isNotFound());

        AppUser unchangedDirector = users.findByUsernameAndDeletedFalse(director.getUsername()).orElseThrow();
        assertThat(unchangedDirector.getFullName()).isEqualTo("Directeur - " + DataLoader.SCHOOL_A);
        assertThat(unchangedDirector.isDeleted()).isFalse();
    }

    @Test
    void teachersCannotPublishForAnotherTeachersSubjectInEitherSchool() throws Exception {
        assertTeacherCannotUseSubject("palmiers-prof", classA, subjectNotTaughtByTeacherA);
        assertTeacherCannotUseSubject("oliviers-prof", classB, subjectNotTaughtByTeacherB);
    }

    @Test
    void openingAnotherSchoolsHomeworkReturnsNotFoundInBothDirections() throws Exception {
        mockMvc.perform(get("/homework/{id}", homeworkB.getId()).with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/homework/{id}", homeworkA.getId()).with(user("oliviers-directeur").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void teacherCannotOpenReceiptForStudentInOwnSchool() throws Exception {
        Payment payment = payments.findBySchoolAndDeletedFalseOrderByPaidAtDescIdDesc(schoolA).stream()
                .findFirst().orElseThrow();

        mockMvc.perform(get("/payments/{id}/receipt", payment.getId())
                        .with(user("palmiers-prof").roles("TEACHER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void parentAndStudentDoNotSeeForeignSchoolStudentsThroughInconsistentLinks() throws Exception {
        AppUser parentA = users.findByUsernameAndDeletedFalse("palmiers-parent").orElseThrow();
        AppUser studentA = users.findByUsernameAndDeletedFalse("palmiers-eleve").orElseThrow();
        students.save(createStudent(schoolB, "ParentLinkIsolationMarker", parentA, null));
        students.save(createStudent(schoolB, "StudentLinkIsolationMarker", null, studentA));

        String parentDashboard = mockMvc.perform(get("/").with(user(parentA.getUsername()).roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String studentDashboard = mockMvc.perform(get("/").with(user(studentA.getUsername()).roles("STUDENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(parentDashboard).doesNotContain("ParentLinkIsolationMarker");
        assertThat(studentDashboard).doesNotContain("StudentLinkIsolationMarker");
    }

    @Test
    void inboxSentAndDraftListsExcludeMessagesWithInconsistentSchoolRelations() throws Exception {
        AppUser parentA = users.findByUsernameAndDeletedFalse("palmiers-parent").orElseThrow();
        AppUser teacherB = users.findByUsernameAndDeletedFalse("oliviers-prof").orElseThrow();

        messages.save(createMessage(schoolA, teacherB, parentA, false, "InboxSchoolIsolationMarker"));
        messages.save(createMessage(schoolA, parentA, teacherB, false, "SentSchoolIsolationMarker"));
        messages.save(createMessage(schoolB, parentA, teacherA, true, "DraftSchoolIsolationMarker"));

        String inbox = mockMvc.perform(get("/messages").with(user(parentA.getUsername()).roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String sent = mockMvc.perform(get("/messages/sent").with(user(parentA.getUsername()).roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String drafts = mockMvc.perform(get("/messages/drafts").with(user(parentA.getUsername()).roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(inbox).doesNotContain("InboxSchoolIsolationMarker");
        assertThat(sent).doesNotContain("SentSchoolIsolationMarker");
        assertThat(drafts).doesNotContain("DraftSchoolIsolationMarker");
    }

    @Test
    void schoolAAdminCannotLinkParentFromSchoolBToStudent() throws Exception {
        AppUser parentB = users.findByUsernameAndDeletedFalse("oliviers-parent").orElseThrow();
        String studentForm = mockMvc.perform(get("/students/new")
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(studentForm).doesNotContain(parentB.getFullName());

        mockMvc.perform(post("/students/save")
                        .with(user("palmiers-directeur").roles("ADMIN"))
                        .with(csrf())
                        .param("firstName", "CrossSchoolParentLink")
                        .param("lastName", "Isolation Test")
                        .param("parentId", parentB.getId().toString())
                        .param("tuitionDue", "0"))
                .andExpect(status().isNotFound());

        assertThat(students.findBySchoolAndDeletedFalseOrderByLastNameAscFirstNameAsc(schoolA))
                .noneMatch(student -> "CrossSchoolParentLink".equals(student.getFirstName()));
    }

    @Test
    void studentAccountAlreadyLinkedToAnotherFichaIsHiddenAndRejectedOnSave() throws Exception {
        AppUser pupilAccount = new AppUser();
        pupilAccount.setSchool(schoolA);
        pupilAccount.setUsername("palmiers-linked-student-test");
        pupilAccount.setPassword("test-password");
        pupilAccount.setFullName("Compte élève déjà lié");
        pupilAccount.setRole(Role.STUDENT);
        pupilAccount = users.save(pupilAccount);

        Student existingStudent = new Student();
        existingStudent.setSchool(schoolA);
        existingStudent.setFirstName("Fiche déjà liée");
        existingStudent.setLastName("Isolation Test");
        existingStudent.setUser(pupilAccount);
        students.save(existingStudent);

        String studentForm = mockMvc.perform(get("/students/new")
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(studentForm).doesNotContain(pupilAccount.getFullName());

        MvcResult result = mockMvc.perform(post("/students/save")
                        .with(user("palmiers-directeur").roles("ADMIN"))
                        .with(csrf())
                        .param("firstName", "DuplicateStudentLink")
                        .param("lastName", "Isolation Test")
                        .param("userId", pupilAccount.getId().toString())
                        .param("tuitionDue", "0"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/students/new"))
                .andReturn();

        assertThat(result.getFlashMap().get("err").toString()).contains("déjà lié");
        assertThat(students.findBySchoolAndDeletedFalseOrderByLastNameAscFirstNameAsc(schoolA))
                .noneMatch(student -> "DuplicateStudentLink".equals(student.getFirstName()));
    }

    @Test
    void foreignSchoolIdInPostDoesNotChangeTheOwningSchoolInEitherDirection() throws Exception {
        createWithForeignSchoolId("palmiers-prof", schoolA, schoolB, classA, subjectA, teacherA, "A-POST-school-spoof");
        createWithForeignSchoolId("oliviers-prof", schoolB, schoolA, classB, subjectB, teacherB, "B-POST-school-spoof");
    }

    @Test
    void adminsCanReadSchoolWorkButCannotWriteThroughRoutesOrServices() throws Exception {
        Grade grade = grades.findBySchoolAndDeletedFalseOrderByIdDesc(schoolA).get(0);

        mockMvc.perform(get("/homework").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/homework/{id}", homeworkA.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/assessments").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/grades").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/homework/new").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/homework/{id}/edit", homeworkA.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/homework/save")
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf())
                        .param("schoolClassId", classA.getId().toString())
                        .param("subjectId", subjectA.getId().toString())
                        .param("title", "Admin homework attempt")
                        .param("dueDate", LocalDate.now().plusDays(4).toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/homework/{id}/delete", homeworkA.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/assessments/new").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/assessments/{id}/edit", assessmentA.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/assessments/save")
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf())
                        .param("schoolClassId", classA.getId().toString())
                        .param("subjectId", subjectA.getId().toString())
                        .param("type", AssessmentType.CONTROLE.name())
                        .param("date", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/assessments/{id}/delete", assessmentA.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/grades/new").with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/grades/{id}/edit", grade.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/grades/save")
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf())
                        .param("studentId", grade.getStudent().getId().toString())
                        .param("subjectId", grade.getSubject().getId().toString())
                        .param("title", "Admin grade attempt")
                        .param("score", "15"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/grades/{id}/delete", grade.getId())
                        .with(user("palmiers-directeur").roles("ADMIN")).with(csrf()))
                .andExpect(status().isForbidden());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "palmiers-directeur", "password",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        try {
            assertAccessDeniedByService(() ->
                    homeworkService.create(classA.getId(), subjectA.getId(), "Service admin attempt", null,
                            LocalDate.now().plusDays(6)));
            assertAccessDeniedByService(() ->
                    homeworkService.update(homeworkA.getId(), classA.getId(), subjectA.getId(),
                            "Service admin update attempt", null, LocalDate.now().plusDays(6)));
            assertAccessDeniedByService(() -> homeworkService.delete(homeworkA.getId()));
            assertAccessDeniedByService(() ->
                    assessmentService.create(classA.getId(), subjectA.getId(), AssessmentType.EXAMEN,
                            LocalDate.now().plusDays(7), null, null, null));
            assertAccessDeniedByService(() ->
                    assessmentService.update(assessmentA.getId(), classA.getId(), subjectA.getId(),
                            assessmentA.getType(), LocalDate.now().plusDays(7), null, null, null));
            assertAccessDeniedByService(() -> assessmentService.delete(assessmentA.getId()));
            assertAccessDeniedByService(() ->
                    gradeWriteService.save(null, grade.getStudent().getId(), grade.getSubject().getId(),
                            "Service admin attempt", 15, 1));
            assertAccessDeniedByService(() ->
                    gradeWriteService.save(grade.getId(), grade.getStudent().getId(), grade.getSubject().getId(),
                            "Service admin update attempt", 15, 1));
            assertAccessDeniedByService(() -> gradeWriteService.delete(grade.getId()));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void teachersCanCreateUpdateAndDeleteTheirOwnGradesHomeworkAndAssessments() throws Exception {
        Grade sourceGrade = grades.findBySchoolAndDeletedFalseOrderByIdDesc(schoolA).get(0);
        String teacher = "palmiers-prof";

        mockMvc.perform(post("/grades/save")
                        .with(user(teacher).roles("TEACHER")).with(csrf())
                        .param("studentId", sourceGrade.getStudent().getId().toString())
                        .param("subjectId", sourceGrade.getSubject().getId().toString())
                        .param("title", "Teacher grade create")
                        .param("score", "16")
                        .param("trimester", "1"))
                .andExpect(status().is3xxRedirection());
        Grade createdGrade = grades.findBySchoolAndDeletedFalseOrderByIdDesc(schoolA).stream()
                .filter(item -> "Teacher grade create".equals(item.getTitle()))
                .findFirst().orElseThrow();
        mockMvc.perform(post("/grades/save")
                        .with(user(teacher).roles("TEACHER")).with(csrf())
                        .param("id", createdGrade.getId().toString())
                        .param("studentId", createdGrade.getStudent().getId().toString())
                        .param("subjectId", createdGrade.getSubject().getId().toString())
                        .param("title", "Teacher grade update")
                        .param("score", "17")
                        .param("trimester", "1"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/homework/save")
                        .with(user(teacher).roles("TEACHER")).with(csrf())
                        .param("id", homeworkA.getId().toString())
                        .param("schoolClassId", classA.getId().toString())
                        .param("subjectId", subjectA.getId().toString())
                        .param("title", "Teacher homework update")
                        .param("dueDate", LocalDate.now().plusDays(8).toString()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/homework/{id}/delete", homeworkA.getId())
                        .with(user(teacher).roles("TEACHER")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/assessments/save")
                        .with(user(teacher).roles("TEACHER")).with(csrf())
                        .param("id", assessmentA.getId().toString())
                        .param("schoolClassId", classA.getId().toString())
                        .param("subjectId", subjectA.getId().toString())
                        .param("type", assessmentA.getType().name())
                        .param("date", LocalDate.now().plusDays(9).toString()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(post("/assessments/{id}/delete", assessmentA.getId())
                        .with(user(teacher).roles("TEACHER")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/grades/{id}/delete", createdGrade.getId())
                        .with(user(teacher).roles("TEACHER")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(grades.findBySchoolAndDeletedFalseOrderByIdDesc(schoolA))
                .noneMatch(item -> item.getId().equals(createdGrade.getId()));
    }

    @Test
    void teacherCannotOpenOrChangeAnotherTeachersGrade() throws Exception {
        Grade sourceGrade = grades.findBySchoolAndDeletedFalseOrderByIdDesc(schoolA).get(0);
        Grade otherTeacherGrade = new Grade();
        otherTeacherGrade.setSchool(schoolA);
        otherTeacherGrade.setStudent(sourceGrade.getStudent());
        otherTeacherGrade.setSubject(subjectNotTaughtByTeacherA);
        otherTeacherGrade.setTitle("Other teacher grade");
        otherTeacherGrade.setScore(12);
        otherTeacherGrade = grades.save(otherTeacherGrade);

        mockMvc.perform(get("/grades/{id}/edit", otherTeacherGrade.getId())
                        .with(user("palmiers-prof").roles("TEACHER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/grades/save")
                        .with(user("palmiers-prof").roles("TEACHER")).with(csrf())
                        .param("id", otherTeacherGrade.getId().toString())
                        .param("studentId", sourceGrade.getStudent().getId().toString())
                        .param("subjectId", subjectA.getId().toString())
                        .param("title", "Unauthorized grade change")
                        .param("score", "18"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/grades/{id}/delete", otherTeacherGrade.getId())
                        .with(user("palmiers-prof").roles("TEACHER")).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void parentsSeeOnlyHomeworkAndAssessmentsForTheirChildrenClassesInBothDirections() throws Exception {
        String homeworkAHtml = mockMvc.perform(get("/homework").with(user("palmiers-parent").roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String assessmentsAHtml = mockMvc.perform(get("/assessments").with(user("palmiers-parent").roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(homeworkAHtml).contains("A-Devoir 1").doesNotContain("A-Devoir classe non enfant", "B-Devoir 1");
        assertThat(assessmentsAHtml).contains("A-Contrôle 1")
                .doesNotContain("A-Contrôle classe non enfant", "B-Contrôle 1");

        String homeworkBHtml = mockMvc.perform(get("/homework").with(user("oliviers-parent").roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String assessmentsBHtml = mockMvc.perform(get("/assessments").with(user("oliviers-parent").roles("PARENT")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(homeworkBHtml).contains("B-Devoir 1").doesNotContain("B-Devoir classe non enfant", "A-Devoir 1");
        assertThat(assessmentsBHtml).contains("B-Contrôle 1")
                .doesNotContain("B-Contrôle classe non enfant", "A-Contrôle 1");
    }

    private void assertTeacherCannotUseSubject(String username, SchoolClass schoolClass, Subject otherSubject)
            throws Exception {
        mockMvc.perform(post("/homework/save")
                        .with(user(username).roles("TEACHER"))
                        .with(csrf())
                        .param("schoolClassId", schoolClass.getId().toString())
                        .param("subjectId", otherSubject.getId().toString())
                        .param("title", "Unauthorized homework")
                        .param("dueDate", LocalDate.now().plusDays(4).toString()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/assessments/save")
                        .with(user(username).roles("TEACHER"))
                        .with(csrf())
                        .param("schoolClassId", schoolClass.getId().toString())
                        .param("subjectId", otherSubject.getId().toString())
                        .param("type", AssessmentType.CONTROLE.name())
                        .param("date", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().isNotFound());
    }

    private void createWithForeignSchoolId(String username, School ownSchool, School foreignSchool,
                                          SchoolClass schoolClass, Subject subject, AppUser expectedTeacher,
                                          String marker) throws Exception {
        mockMvc.perform(post("/homework/save")
                        .with(user(username).roles("TEACHER"))
                        .with(csrf())
                        .param("schoolClassId", schoolClass.getId().toString())
                        .param("subjectId", subject.getId().toString())
                        .param("title", marker + " homework")
                        .param("dueDate", LocalDate.now().plusDays(6).toString())
                        .param("school_id", foreignSchool.getId().toString())
                        .param("teacher_id", "999999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/homework"));

        Homework savedHomework = findHomework(ownSchool, marker + " homework");
        assertThat(savedHomework.getSchool().getId()).isEqualTo(ownSchool.getId());
        assertThat(savedHomework.getTeacher().getId()).isEqualTo(expectedTeacher.getId());

        mockMvc.perform(post("/assessments/save")
                        .with(user(username).roles("TEACHER"))
                        .with(csrf())
                        .param("schoolClassId", schoolClass.getId().toString())
                        .param("subjectId", subject.getId().toString())
                        .param("type", AssessmentType.EXAMEN.name())
                        .param("date", LocalDate.now().plusDays(7).toString())
                        .param("notes", marker + " assessment")
                        .param("school_id", foreignSchool.getId().toString())
                        .param("teacher_id", "999999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/assessments"));

        Assessment savedAssessment = assessments.findBySchoolAndDeletedFalseOrderByDateAscStartTimeAsc(ownSchool)
                .stream().filter(item -> (marker + " assessment").equals(item.getNotes())).findFirst().orElseThrow();
        assertThat(savedAssessment.getSchool().getId()).isEqualTo(ownSchool.getId());
        assertThat(savedAssessment.getTeacher().getId()).isEqualTo(expectedTeacher.getId());
    }

    private void assertAccessDeniedByService(Runnable operation) {
        assertThatThrownBy(operation::run)
                .isInstanceOfSatisfying(org.springframework.web.server.ResponseStatusException.class,
                        exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    private SchoolClass findClass(School school, String level) {
        return classes.findBySchoolAndDeletedFalseOrderByLevelAscSectionAsc(school).stream()
                .filter(schoolClass -> level.equals(schoolClass.getLevel()))
                .findFirst().orElseThrow();
    }

    private Subject findSubject(School school, String name) {
        return subjects.findBySchoolAndDeletedFalseOrderByNameAsc(school).stream()
                .filter(subject -> name.equals(subject.getName()))
                .findFirst().orElseThrow();
    }

    private Homework findHomework(School school, String title) {
        return homeworks.findBySchoolAndDeletedFalseOrderByDueDateAsc(school).stream()
                .filter(homework -> title.equals(homework.getTitle()))
                .findFirst().orElseThrow();
    }

    private Assessment findAssessment(School school, String notes) {
        return assessments.findBySchoolAndDeletedFalseOrderByDateAscStartTimeAsc(school).stream()
                .filter(assessment -> notes.equals(assessment.getNotes()))
                .findFirst().orElseThrow();
    }

    private AppUser createTeacher(School school, String username) {
        AppUser teacher = new AppUser();
        teacher.setSchool(school);
        teacher.setUsername(username);
        teacher.setPassword("test-password");
        teacher.setFullName(username);
        teacher.setRole(Role.TEACHER);
        return users.save(teacher);
    }

    private Student createStudent(School school, String firstName, AppUser parent, AppUser user) {
        Student student = new Student();
        student.setSchool(school);
        student.setFirstName(firstName);
        student.setLastName("Isolation Test");
        student.setParent(parent);
        student.setUser(user);
        return student;
    }

    private Message createMessage(School school, AppUser sender, AppUser recipient,
                                  boolean draft, String subject) {
        Message message = new Message();
        message.setSchool(school);
        message.setSender(sender);
        message.setRecipient(recipient);
        message.setSubject(subject);
        message.setBody(subject);
        message.setDraft(draft);
        message.setSentAt(draft ? null : LocalDateTime.now());
        return message;
    }

    private Subject createSubject(School school, AppUser teacher, String name) {
        Subject subject = new Subject();
        subject.setSchool(school);
        subject.setTeacher(teacher);
        subject.setName(name);
        subject.setCoefficient(1);
        subject.setLevel("Tous");
        return subjects.save(subject);
    }

    private Homework createHomework(School school, SchoolClass schoolClass, Subject subject,
                                    AppUser teacher, String title) {
        Homework homework = new Homework();
        homework.setSchool(school);
        homework.setSchoolClass(schoolClass);
        homework.setSubject(subject);
        homework.setTeacher(teacher);
        homework.setTitle(title);
        homework.setInstructions(title);
        homework.setDueDate(LocalDate.now().plusDays(8));
        homework.setCreatedAt(LocalDateTime.now());
        return homeworks.save(homework);
    }

    private Assessment createAssessment(School school, SchoolClass schoolClass, Subject subject,
                                        AppUser teacher, String notes) {
        Assessment assessment = new Assessment();
        assessment.setSchool(school);
        assessment.setSchoolClass(schoolClass);
        assessment.setSubject(subject);
        assessment.setTeacher(teacher);
        assessment.setType(AssessmentType.CONTROLE);
        assessment.setDate(LocalDate.now().plusDays(9));
        assessment.setStartTime(LocalTime.of(10, 0));
        assessment.setNotes(notes);
        return assessments.save(assessment);
    }
}