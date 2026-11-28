package tn.ecole.fun.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.ecole.fun.model.Grade;
import tn.ecole.fun.model.Student;
import tn.ecole.fun.model.Subject;
import tn.ecole.fun.repo.GradeRepository;
import tn.ecole.fun.repo.StudentRepository;
import tn.ecole.fun.repo.SubjectRepository;

import java.time.LocalDate;

@Service
public class GradeWriteService {
    private final GradeRepository grades;
    private final StudentRepository students;
    private final SubjectRepository subjects;
    private final SchoolWorkAccessService access;
    private final AuditService audit;

    @Value("${app.annee-scolaire}")
    private String schoolYear;

    public GradeWriteService(GradeRepository grades, StudentRepository students, SubjectRepository subjects,
                             SchoolWorkAccessService access, AuditService audit) {
        this.grades = grades;
        this.students = students;
        this.subjects = subjects;
        this.access = access;
        this.audit = audit;
    }

    public Grade findForEdit(Long id) {
        SchoolWorkAccessService.AccessContext context = access.writeContext();
        Grade grade = grades.findByIdAndSchoolAndDeletedFalse(id, context.school()).orElseThrow(this::notFound);
        access.requireTeacherOwnsSubject(context, grade.getSubject());
        return grade;
    }

    @Transactional
    public Grade save(Long id, Long studentId, Long subjectId, String title, double score, int trimester) {
        SchoolWorkAccessService.AccessContext context = access.writeContext();
        if (score < 0 || score > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La note doit être comprise entre 0 et 20.");
        }

        Student student = students.findByIdAndSchoolAndDeletedFalse(studentId, context.school())
                .orElseThrow(this::notFound);
        Subject subject = subjects.findByIdAndSchoolAndDeletedFalse(subjectId, context.school())
                .orElseThrow(this::notFound);
        access.requireTeacherOwnsSubject(context, subject);

        Grade grade;
        if (id == null) {
            grade = new Grade();
            grade.setSchool(context.school());
        } else {
            grade = grades.findByIdAndSchoolAndDeletedFalse(id, context.school()).orElseThrow(this::notFound);
            access.requireTeacherOwnsSubject(context, grade.getSubject());
        }

        String before = id == null ? null : grade.getScore() + "/20";
        grade.setStudent(student);
        grade.setSubject(subject);
        grade.setTitle(title.trim());
        grade.setScore(score);
        grade.setTrimester(trimester);
        if (grade.getAnneeScolaire() == null) grade.setAnneeScolaire(schoolYear);
        if (grade.getGradedOn() == null) grade.setGradedOn(LocalDate.now());
        grade = grades.save(grade);
        audit.log(id == null ? "CREATE" : "UPDATE", "Grade", grade.getId(),
                (before == null ? "" : "ancienne valeur " + before + " → ")
                        + score + "/20 - " + student.getFullName());
        return grade;
    }

    @Transactional
    public void delete(Long id) {
        SchoolWorkAccessService.AccessContext context = access.writeContext();
        Grade grade = grades.findByIdAndSchoolAndDeletedFalse(id, context.school()).orElseThrow(this::notFound);
        access.requireTeacherOwnsSubject(context, grade.getSubject());
        grade.setDeleted(true);
        grades.save(grade);
        audit.log("DELETE", "Grade", grade.getId(), grade.getScore() + "/20 - " + grade.getStudent().getFullName());
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Introuvable");
    }
}
