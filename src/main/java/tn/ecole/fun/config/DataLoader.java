package tn.ecole.fun.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tn.ecole.fun.model.*;
import tn.ecole.fun.repo.*;
import tn.ecole.fun.service.PaymentService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Crée le compte propriétaire du SaaS et, en mode démo, DEUX écoles fictives (A et B)
 * avec des noms reconnaissables, pour pouvoir vérifier l'isolation à la main et par les tests.
 */
@Component
public class DataLoader implements CommandLineRunner {
    public static final String SCHOOL_A = "École Les Palmiers";
    public static final String SCHOOL_B = "École Les Oliviers";

    private final SchoolRepository schools;
    private final AppUserRepository users;
    private final SchoolClassRepository classes;
    private final SubjectRepository subjects;
    private final StudentRepository students;
    private final GradeRepository grades;
    private final HomeworkRepository homeworks;
    private final AssessmentRepository assessments;
    private final PaymentService payments;
    private final PasswordEncoder encoder;

    @Value("${app.seed-demo:true}")
    private boolean seedDemo;
    @Value("${app.superadmin-password}")
    private String superAdminPassword;
    @Value("${app.demo-password:Demo2026!}")
    private String demoPassword;
    @Value("${app.annee-scolaire}")
    private String annee;

    public DataLoader(SchoolRepository schools, AppUserRepository users, SchoolClassRepository classes,
                      SubjectRepository subjects, StudentRepository students, GradeRepository grades,
                      HomeworkRepository homeworks, AssessmentRepository assessments,
                      PaymentService payments, PasswordEncoder encoder) {
        this.schools = schools;
        this.users = users;
        this.classes = classes;
        this.subjects = subjects;
        this.students = students;
        this.grades = grades;
        this.homeworks = homeworks;
        this.assessments = assessments;
        this.payments = payments;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (users.count() > 0) return;

        // Le propriétaire du SaaS n'est rattaché à aucune école.
        user(null, "superadmin", superAdminPassword, "Propriétaire du SaaS", Role.SUPER_ADMIN);
        if (!seedDemo) return;

        seedSchoolA(school(SCHOOL_A, School.ACTIVE, "premium"));
        seedSchoolB(school(SCHOOL_B, School.TRIAL, "basic"));
    }

    // ---------------------------------------------------------------- École A
    private void seedSchoolA(School school) {
        seedSchoolData(school, "palmiers", "A", 0,
                "M. Karim Trabelsi", "Mme Leila Gharbi", "M. Sami Jlassi",
                "Yassine", "Gharbi", "A-Devoir 1", "A-Contrôle 1");
    }

    // ---------------------------------------------------------------- École B
    private void seedSchoolB(School school) {
        seedSchoolData(school, "oliviers", "B", 1,
                "Mme Rim Dridi", "M. Walid Bouzid", "Mme Hela Sassi",
                "Sarra", "Bouzid", "B-Devoir 1", "B-Contrôle 1");
    }

    private void seedSchoolData(School school, String prefix, String section, int scoreOffset,
                                String teacherName, String parentName, String accountantName,
                                String firstStudentName, String firstStudentLastName,
                                String homeworkTitle, String assessmentTitle) {
        user(school, prefix + "-directeur", demoPassword, "Directeur - " + school.getName(), Role.ADMIN);
        AppUser teacher = user(school, prefix + "-prof", demoPassword, teacherName, Role.TEACHER);
        AppUser accountant = user(school, prefix + "-compta", demoPassword, accountantName, Role.ACCOUNTANT);
        AppUser parent = user(school, prefix + "-parent", demoPassword, parentName, Role.PARENT);
        AppUser pupil = user(school, prefix + "-eleve", demoPassword,
                firstStudentName + " " + firstStudentLastName, Role.STUDENT);

        List<SchoolClass> schoolClasses = List.of(
                schoolClass(school, "CE1", section, teacher, 6),
                schoolClass(school, "CP", section, teacher, 20),
                schoolClass(school, "CE2", section, teacher, 20),
                schoolClass(school, "CM1", section, teacher, 20));
        List<Subject> schoolSubjects = List.of(
                subject(school, "Mathématiques", 3, teacher),
                subject(school, "Français", 3, teacher),
                subject(school, "Arabe", 3, teacher),
                subject(school, "Éveil scientifique", 2, teacher),
                subject(school, "Anglais", 1, teacher));

        String[] firstNames = {
                firstStudentName, "Lina", "Adam", "Mariem", "Sami", "Nour",
                "Karim", "Ines", "Omar", "Salma", "Walid", "Aya",
                "Nabil", "Rania", "Mehdi", "Yasmine", "Houssem", "Farah"
        };
        String[] lastNames = {
                firstStudentLastName, "Gharbi", "Mansour", "Ben Salem", "Trabelsi", "Jlassi",
                "Khelifi", "Dridi", "Chaabane", "Ouali", "Bouzid", "Haddad",
                "Karray", "Saidi", "Bennour", "Mabrouk", "Hammami", "Jebali"
        };
        String[] avatars = {"🦊", "🐼", "🐯", "🐰", "🐙", "🦁"};
        List<Student> schoolStudents = new ArrayList<>();
        int extraParentNumber = 2;
        for (int i = 0; i < firstNames.length; i++) {
            SchoolClass assignedClass = classForStudent(schoolClasses, i);
            String firstName = firstNames[i];
            String lastName = lastNames[i];
            if (i == 0) lastName = firstStudentLastName;
            AppUser studentParent;
            if (belongsToPrimaryFamily(prefix, firstName, lastName)) {
                studentParent = parent;
            } else {
                studentParent = user(school, prefix + "-parent" + extraParentNumber++, demoPassword,
                        "Parent de " + firstName + " " + lastName, Role.PARENT);
            }
            Student seededStudent = student(
                    school, firstName, lastName, avatars[i % avatars.length],
                    LocalDate.of(2017 + i % 5, 1 + i % 12, 1 + i % 27),
                    studentParent, i == 0 ? pupil : null, assignedClass);
            if (i < 6) seededStudent.setAnneeScolaire(previousSchoolYear());
            schoolStudents.add(students.save(seededStudent));
        }

        for (int i = 0; i < schoolStudents.size(); i++) {
            Student student = schoolStudents.get(i);
            for (int trimester = 1; trimester <= 3; trimester++) {
                for (int subjectIndex = 0; subjectIndex < schoolSubjects.size(); subjectIndex++) {
                    Subject subject = schoolSubjects.get(subjectIndex);
                    grade(school, student, subject,
                            "Trimestre " + trimester + " - " + subject.getName(),
                            demoScore(i, subjectIndex, trimester, scoreOffset),
                            trimester,
                            LocalDate.now().minusMonths(11 - trimester * 3L));
                }
            }
        }

        SchoolClass ce1 = schoolClasses.get(0);
        homework(school, ce1, schoolSubjects.get(0), teacher, homeworkTitle,
                "Réviser les notions du trimestre.", LocalDate.now().plusDays(2));
        assessment(school, ce1, schoolSubjects.get(0), teacher, assessmentTitle,
                AssessmentType.CONTROLE, LocalDate.now().plusDays(3));
        seedPayments(schoolStudents, accountant);
    }

    private boolean belongsToPrimaryFamily(String prefix, String firstName, String lastName) {
        return ("palmiers".equals(prefix) && "Gharbi".equals(lastName)
                && ("Yassine".equals(firstName) || "Lina".equals(firstName)))
                || ("oliviers".equals(prefix) && "Sarra".equals(firstName) && "Bouzid".equals(lastName));
    }

    private SchoolClass classForStudent(List<SchoolClass> classes, int index) {
        if (index < 5) return classes.get(0);
        if (index < 8) return classes.get(1);
        if (index < 13) return classes.get(2);
        return classes.get(3);
    }

    private double demoScore(int studentIndex, int subjectIndex, int trimester, int scoreOffset) {
        if (studentIndex == 4 || studentIndex == 13) {
            return 4 + (studentIndex + subjectIndex + trimester + scoreOffset) % 5;
        }
        if (studentIndex == 7) {
            int trend = switch (trimester) {
                case 1 -> 4;
                case 2 -> 1;
                default -> -4;
            };
            return Math.max(0, Math.min(20,
                    12 + (studentIndex + subjectIndex + scoreOffset) % 5 + trend));
        }
        int trimesterAdjustment = trimester == 1 ? 1 : trimester == 3 ? -1 : 0;
        return 11 + (studentIndex * 2 + subjectIndex * 3 + scoreOffset) % 8 + trimesterAdjustment;
    }

    private void seedPayments(List<Student> schoolStudents, AppUser accountant) {
        for (int monthsAgo = 1; monthsAgo <= 6; monthsAgo++) {
            pay(schoolStudents.get(0), "200", accountant, LocalDate.now().minusMonths(monthsAgo));
            if (monthsAgo % 2 == 1) {
                pay(schoolStudents.get(1), "100", accountant, LocalDate.now().minusMonths(monthsAgo));
            }
        }
    }

    private String previousSchoolYear() {
        String[] years = annee.split("-");
        if (years.length != 2) return annee;
        try {
            return (Integer.parseInt(years[0]) - 1) + "-" + (Integer.parseInt(years[1]) - 1);
        } catch (NumberFormatException ignored) {
            return annee;
        }
    }

    // ---------------------------------------------------------------- aides
    private School school(String name, String status, String plan) {
        School s = new School();
        s.setName(name);
        s.setStatus(status);
        s.setPlan(plan);
        return schools.save(s);
    }

    private AppUser user(School school, String username, String pwd, String fullName, Role role) {
        AppUser u = new AppUser();
        u.setSchool(school);
        u.setUsername(username);
        u.setPassword(encoder.encode(pwd));
        u.setFullName(fullName);
        u.setRole(role);
        return users.save(u);
    }

    private SchoolClass schoolClass(School school, String level, String section, AppUser teacher, int capacity) {
        SchoolClass c = new SchoolClass();
        c.setSchool(school);
        c.setLevel(level);
        c.setSection(section);
        c.setCapacity(capacity);
        c.setAnneeScolaire(annee);
        c.setTeacher(teacher);
        return classes.save(c);
    }

    private Subject subject(School school, String name, double coef, AppUser teacher) {
        Subject s = new Subject();
        s.setSchool(school);
        s.setName(name);
        s.setCoefficient(coef);
        s.setLevel("Tous");
        s.setTeacher(teacher);
        return subjects.save(s);
    }

    private Student student(School school, String first, String last, String avatar, LocalDate birth,
                            AppUser parent, AppUser login, SchoolClass c) {
        Student s = new Student();
        s.setSchool(school);
        s.setFirstName(first);
        s.setLastName(last);
        s.setAvatar(avatar);
        s.setBirthDate(birth);
        s.setParent(parent);
        s.setUser(login);
        s.setSchoolClass(c);
        s.setAnneeScolaire(annee);
        s.setTuitionDue(new BigDecimal("1200"));
        return students.save(s);
    }

    private void grade(School school, Student st, Subject sub, String title, double score,
                       int trimester, LocalDate gradedOn) {
        Grade g = new Grade();
        g.setSchool(school);
        g.setStudent(st);
        g.setSubject(sub);
        g.setTitle(title);
        g.setScore(score);
        g.setTrimester(trimester);
        g.setAnneeScolaire(annee);
        g.setGradedOn(gradedOn);
        grades.save(g);
    }

    private void homework(School school, SchoolClass schoolClass, Subject subject, AppUser teacher,
                          String title, String instructions, LocalDate dueDate) {
        Homework homework = new Homework();
        homework.setSchool(school);
        homework.setSchoolClass(schoolClass);
        homework.setSubject(subject);
        homework.setTeacher(teacher);
        homework.setTitle(title);
        homework.setInstructions(instructions);
        homework.setDueDate(dueDate);
        homework.setCreatedAt(java.time.LocalDateTime.now());
        homeworks.save(homework);
    }

    private void assessment(School school, SchoolClass schoolClass, Subject subject, AppUser teacher,
                           String title, AssessmentType type, LocalDate date) {
        Assessment assessment = new Assessment();
        assessment.setSchool(school);
        assessment.setSchoolClass(schoolClass);
        assessment.setSubject(subject);
        assessment.setTeacher(teacher);
        assessment.setType(type);
        assessment.setDate(date);
        assessment.setStartTime(java.time.LocalTime.of(9, 0));
        assessment.setRoom("Salle 1");
        assessment.setNotes(title);
        assessments.save(assessment);
    }

    private void pay(Student st, String amount, AppUser accountant, LocalDate paidAt) {
        Payment p = new Payment();
        p.setStudent(st);
        p.setAmount(new BigDecimal(amount));
        p.setMethod(PayMethod.CASH);
        p.setPaidAt(paidAt);
        payments.register(p, accountant);
    }
}
